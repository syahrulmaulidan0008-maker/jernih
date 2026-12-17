package wa

import (
	"context"
	"database/sql"
	"errors"
	"fmt"
	"os"
	"sync"
	"time"

	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/appstate"
	"go.mau.fi/whatsmeow/proto/waE2E"
	"go.mau.fi/whatsmeow/store/sqlstore"
	"go.mau.fi/whatsmeow/types"
	"go.mau.fi/whatsmeow/types/events"
	"google.golang.org/protobuf/proto"
	_ "modernc.org/sqlite"
)

type Events interface {
	Code(qr string)
	Ready()
	Note(msg string)
	LoggedOut()
}

var (
	cli *whatsmeow.Client
	ev  Events
	mu  sync.Mutex
	bg  = context.Background()
)

// Start aman dipanggil berulang: bila klien sudah ada, ia tidak dibuat ulang dan sambungan tidak diputus.
func Start(dir string, e Events) error {
	mu.Lock()
	defer mu.Unlock()
	ev = e
	if cli != nil {
		if cli.Store.ID != nil {
			if !cli.IsConnected() {
				if err := cli.Connect(); err != nil {
					return err
				}
			}
			if cli.IsLoggedIn() {
				e.Ready()
			}
			return nil
		}
		e.Code("belum-tertaut")
		return nil
	}
	db, err := sql.Open("sqlite", "file:"+dir+"/wa.db?_pragma=foreign_keys(1)&_pragma=busy_timeout(10000)")
	if err != nil {
		return err
	}
	c := sqlstore.NewWithDB(db, "sqlite3", nil)
	if err = c.Upgrade(bg); err != nil {
		return err
	}
	dev, err := c.GetFirstDevice(bg)
	if err != nil {
		return err
	}
	cli = whatsmeow.NewClient(dev, nil)
	cli.AddEventHandler(func(v any) {
		if r, ok := v.(*events.Receipt); ok {
			catat(r)
			return
		}
		mu.Lock()
		cur := ev
		mu.Unlock()
		if cur == nil {
			return
		}
		switch v.(type) {
		case *events.Connected:
			cur.Ready()
		case *events.LoggedOut:
			go func() {
				mu.Lock()
				cli = nil
				mu.Unlock()
				cur.LoggedOut()
			}()
		}
	})
	if cli.Store.ID == nil {
		ch, err := cli.GetQRChannel(bg)
		if err != nil {
			return err
		}
		go func() {
			for i := range ch {
				if i.Event == "code" {
					mu.Lock()
					cur := ev
					mu.Unlock()
					if cur != nil {
						cur.Code(i.Code)
					}
				}
			}
		}()
	}
	return cli.Connect()
}

// Pastikan menyambungkan kembali klien yang sudah tertaut bila sambungannya terputus.
func Pastikan() {
	mu.Lock()
	defer mu.Unlock()
	if cli != nil && cli.Store.ID != nil && !cli.IsConnected() {
		_ = cli.Connect()
	}
}

func segarkan(c *whatsmeow.Client) error {
	c.Disconnect()
	ch, err := c.GetQRChannel(bg)
	if err != nil {
		return err
	}
	go func() {
		for range ch {
		}
	}()
	if err := c.Connect(); err != nil {
		return err
	}
	time.Sleep(1500 * time.Millisecond)
	return nil
}

func Pair(phone string) (string, error) {
	mu.Lock()
	c := cli
	mu.Unlock()
	if c == nil {
		return "", errors.New("klien belum siap")
	}
	if !c.IsConnected() {
		if err := segarkan(c); err != nil {
			return "", err
		}
	}
	return c.PairPhone(bg, phone, true, whatsmeow.PairClientChrome, "Chrome (Linux)")
}

// Progres menerima laporan tahap pengiriman (0 sampai 100) untuk ditampilkan di aplikasi.
type Progres interface {
	Tahap(persen int32, teks string)
}

// Send mengembalikan jumlah kontak yang dituju.
func Send(path string, thumb []byte, caption string, video bool, w, h, secs int32, p Progres) (int32, error) {
	lapor := func(n int32, t string) {
		if p != nil {
			p.Tahap(n, t)
		}
	}
	mu.Lock()
	c := cli
	mu.Unlock()
	if c == nil || c.Store.ID == nil {
		return 0, errors.New("WhatsApp belum tersambung")
	}
	lapor(2, "Menyambungkan ke WhatsApp...")
	if !c.IsConnected() {
		if err := c.Connect(); err != nil && !errors.Is(err, whatsmeow.ErrAlreadyConnected) {
			return 0, err
		}
	}
	for i := 0; i < 24 && !c.IsLoggedIn(); i++ {
		time.Sleep(500 * time.Millisecond)
	}
	if !c.IsLoggedIn() {
		return 0, errors.New("WhatsApp belum tersambung")
	}
	lapor(3, "Memeriksa daftar penerima...")
	jumlah, err := siapkanPenerima(c)
	if err != nil {
		return 0, err
	}
	data, err := os.ReadFile(path)
	if err != nil {
		return 0, err
	}
	if len(data) == 0 {
		return 0, errors.New("file media kosong")
	}
	if w <= 0 || h <= 0 {
		return 0, fmt.Errorf("dimensi media tidak valid: %dx%d", w, h)
	}
	kind := whatsmeow.MediaImage
	if video {
		kind = whatsmeow.MediaVideo
	}
	m := &waE2E.Message{}
	var verr error
	for try := 0; try < 3; try++ {
		lapor(5, "Mengunggah ke WhatsApp...")
		ctx, cancel := context.WithTimeout(bg, 4*time.Minute)
		u, err := c.Upload(ctx, data, kind)
		cancel()
		if err != nil {
			verr = err
			time.Sleep(time.Duration(try+1) * 2 * time.Second)
			if !c.IsConnected() {
				_ = c.Connect()
			}
			continue
		}
		lapor(75, "Memeriksa unggahan...")
		// Pastikan metadata yang dikembalikan server lengkap sebelum membuat pesan.
		// Upload() menghitung hash dan menggunakannya dalam proses unggah;
		// URL media tidak perlu diuji dengan GET terpisah karena URL itu bukan endpoint
		// publik yang bisa dipakai sebagai bukti bahwa status akan tampil.
		if u.URL == "" || u.DirectPath == "" {
			verr = errors.New("server unggahan tidak mengembalikan URL atau direct path media")
			time.Sleep(time.Duration(try+1) * 2 * time.Second)
			continue
		}
		if len(u.MediaKey) != 32 || len(u.FileSHA256) != 32 || len(u.FileEncSHA256) != 32 || u.FileLength != uint64(len(data)) {
			verr = errors.New("metadata kriptografi atau ukuran file dari server unggahan tidak valid")
			time.Sleep(time.Duration(try+1) * 2 * time.Second)
			continue
		}
		if video {
			// whatsmeow membuat StreamingSidecar saat mengunggah MediaVideo.
			// Field ini wajib ikut dikirim agar WhatsApp dapat memproses video.
			if len(u.StreamingSidecar) == 0 {
				return 0, errors.New("metadata streaming video kosong; status tidak dikirim")
			}
			if secs <= 0 {
				return 0, fmt.Errorf("durasi video tidak valid: %d detik", secs)
			}
			m.VideoMessage = &waE2E.VideoMessage{URL: &u.URL, DirectPath: &u.DirectPath, MediaKey: u.MediaKey, FileEncSHA256: u.FileEncSHA256, FileSHA256: u.FileSHA256, FileLength: &u.FileLength, Mimetype: proto.String("video/mp4"), MediaKeyTimestamp: proto.Int64(time.Now().Unix()), Caption: &caption, JPEGThumbnail: thumb, Seconds: proto.Uint32(uint32(secs)), Width: proto.Uint32(uint32(w)), Height: proto.Uint32(uint32(h)), StreamingSidecar: u.StreamingSidecar}
		} else {
			m.ImageMessage = &waE2E.ImageMessage{URL: &u.URL, DirectPath: &u.DirectPath, MediaKey: u.MediaKey, FileEncSHA256: u.FileEncSHA256, FileSHA256: u.FileSHA256, FileLength: &u.FileLength, Mimetype: proto.String("image/jpeg"), MediaKeyTimestamp: proto.Int64(time.Now().Unix()), Caption: &caption, JPEGThumbnail: thumb, Width: proto.Uint32(uint32(w)), Height: proto.Uint32(uint32(h))}
		}
		verr = nil
		break
	}
	if verr != nil {
		return 0, verr
	}
	data = nil
	lapor(92, "Mengirim ke Status...")
	ctx, cancel := context.WithTimeout(bg, 90*time.Second)
	defer cancel()
	id := c.GenerateMessageID()
	mulaiCatat(c, id)
	if _, err = c.SendMessage(ctx, types.StatusBroadcastJID, m, whatsmeow.SendRequestExtra{ID: id}); err != nil {
		return 0, err
	}
	lapor(95, "Diterima server WhatsApp...")
	return jumlah, nil
}

// siapkanPenerima memastikan ada kontak yang akan menerima status. Tanpa daftar
// kontak, status hanya terkirim ke diri sendiri walaupun server menjawab berhasil.
func siapkanPenerima(c *whatsmeow.Client) (int32, error) {
	ctx, cancel := context.WithTimeout(bg, 90*time.Second)
	defer cancel()
	priv, err := c.GetStatusPrivacy(ctx)
	if err != nil {
		return 0, fmt.Errorf("tidak bisa membaca privasi status: %w", err)
	}
	if len(priv) == 0 {
		return 0, errors.New("pengaturan privasi Status kosong; buka WhatsApp dan periksa privasi Status")
	}
	if priv[0].Type == types.StatusPrivacyTypeWhitelist {
		if len(priv[0].List) == 0 {
			return 0, errors.New("tidak ada penerima: privasi status WhatsApp diatur ke daftar yang kosong")
		}
		return int32(len(priv[0].List)), nil
	}
	blacklist := make(map[types.JID]struct{}, len(priv[0].List))
	if priv[0].Type == types.StatusPrivacyTypeBlacklist {
		for _, jid := range priv[0].List {
			blacklist[jid] = struct{}{}
		}
	}
	hitung := func() (int32, error) {
		semua, err := c.Store.Contacts.GetAllContacts(ctx)
		if err != nil {
			return 0, err
		}
		var n int32
		for jid, kontak := range semua {
			if kontak.FullName == "" {
				continue
			}
			if _, dikecualikan := blacklist[jid]; dikecualikan {
				continue
			}
			n++
		}
		return n, nil
	}
	n, err := hitung()
	if err != nil {
		return 0, err
	}
	if n == 0 {
		// Kontak mungkin belum tersinkron: minta ulang dari WhatsApp.
		serr := c.FetchAppState(ctx, appstate.WAPatchCriticalUnblockLow, true, false)
		if n, err = hitung(); err != nil {
			return 0, err
		}
		if n == 0 {
			if serr != nil {
				return 0, fmt.Errorf("tidak ada penerima: kontak gagal disinkronkan (%v)", serr)
			}
			return 0, errors.New("tidak ada penerima: daftar kontak WhatsApp kosong atau semua kontak dikecualikan")
		}
	}
	return n, nil
}

var (
	rmu      sync.Mutex
	rid      types.MessageID
	rKontak  = map[types.JID]bool{}
	rSendiri bool
	rUser    = map[types.JID]bool{}
)

func mulaiCatat(c *whatsmeow.Client, id types.MessageID) {
	rmu.Lock()
	defer rmu.Unlock()
	rid, rKontak, rSendiri = id, map[types.JID]bool{}, false
	rUser = map[types.JID]bool{}
	if c.Store.ID != nil {
		rUser[c.Store.ID.ToNonAD()] = true
	}
	if !c.Store.LID.IsEmpty() {
		rUser[c.Store.LID.ToNonAD()] = true
	}
}

// catat menghitung tanda terima untuk ID status yang sedang dikirim.
// Receipt tanpa ID tidak boleh dianggap cocok karena dapat berasal dari status lama.
func catat(r *events.Receipt) {
	if r == nil || r.Chat != types.StatusBroadcastJID || r.Type == types.ReceiptTypeRetry || r.Sender.IsEmpty() {
		return
	}
	rmu.Lock()
	defer rmu.Unlock()
	if rid == "" {
		return
	}
	cocok := false
	for _, id := range r.MessageIDs {
		if id == rid {
			cocok = true
			break
		}
	}
	if !cocok {
		return
	}
	sender := r.Sender.ToNonAD()
	if rUser[sender] {
		rSendiri = true
	} else {
		rKontak[sender] = true
	}
}

// Penerima adalah jumlah kontak yang sudah mengonfirmasi menerima status.
func Penerima() int32 {
	rmu.Lock()
	defer rmu.Unlock()
	return int32(len(rKontak))
}

// DiHPSendiri benar bila HP utama sudah mengonfirmasi menerima status.
func DiHPSendiri() bool {
	rmu.Lock()
	defer rmu.Unlock()
	return rSendiri
}
