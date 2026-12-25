package wa

import (
	"context"
	"database/sql"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"sync"
	"time"

	"go.mau.fi/whatsmeow"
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
	// dirData adalah folder data aplikasi; riwayat status disimpan di sini supaya tetap ada setelah aplikasi ditutup.
	dirData string
)

// Start aman dipanggil berulang: bila klien sudah ada, ia tidak dibuat ulang dan sambungan tidak diputus.
func Start(dir string, e Events) error {
	mu.Lock()
	defer mu.Unlock()
	ev = e
	dirData = dir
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
	penerima, err := siapkanPenerima(c)
	if err != nil {
		return 0, err
	}
	jumlah := int32(len(penerima))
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
	// Kirim daftar audiens yang sudah dinormalisasi secara eksplisit. Ini mencegah
	// whatsmeow membangun ulang audiens dengan membandingkan JID PN/LID mentah.
	if _, err = c.SendMessage(ctx, types.StatusBroadcastJID, m, whatsmeow.SendRequestExtra{
		ID: id, StatusJidList: penerima,
	}); err != nil {
		return 0, err
	}
	catatKirim(id, video, penerima)
	lapor(95, "Diterima server WhatsApp...")
	return jumlah, nil
}

// statusPN mengubah identitas kontak ke PN. LID tidak boleh dibandingkan
// langsung dengan PN karena keduanya dapat menunjuk orang yang sama.
func statusPN(ctx context.Context, c *whatsmeow.Client, jid types.JID) (types.JID, error) {
	jid = jid.ToNonAD()
	if jid.Server == types.HiddenUserServer {
		if c.Store.LIDs == nil {
			return types.JID{}, errors.New("database pemetaan LID tidak tersedia")
		}
		pn, err := c.Store.LIDs.GetPNForLID(ctx, jid)
		if err != nil || pn.IsEmpty() {
			return types.JID{}, fmt.Errorf("identitas LID %s tidak memiliki pemetaan nomor telepon", jid)
		}
		jid = pn.ToNonAD()
	}
	if jid.Server != types.DefaultUserServer || jid.User == "" {
		return types.JID{}, fmt.Errorf("identitas penerima Status tidak valid: %s", jid)
	}
	return jid, nil
}

// siapkanPenerima membentuk satu daftar audiens final. Daftar ini dipakai
// untuk hitungan UI sekaligus dikirim sebagai StatusJidList ke whatsmeow.
// Pengecualian yang tidak dapat dipetakan menyebabkan pengiriman dihentikan
// (fail closed), bukan diam-diam memasukkan kontak yang seharusnya dikecualikan.
func siapkanPenerima(c *whatsmeow.Client) ([]types.JID, error) {
	ctx, cancel := context.WithTimeout(bg, 90*time.Second)
	defer cancel()
	priv, err := c.GetStatusPrivacy(ctx)
	if err != nil {
		return nil, fmt.Errorf("tidak bisa membaca privasi Status: %w", err)
	}
	if len(priv) == 0 {
		return nil, errors.New("pengaturan privasi Status kosong; buka WhatsApp dan periksa privasi Status")
	}
	policy := priv[0]
	seen := make(map[types.JID]struct{})
	var penerima []types.JID
	add := func(raw types.JID) error {
		pn, err := statusPN(ctx, c, raw)
		if err != nil {
			return err
		}
		if _, ok := seen[pn]; !ok {
			seen[pn] = struct{}{}
			penerima = append(penerima, pn)
		}
		return nil
	}

	switch policy.Type {
	case types.StatusPrivacyTypeWhitelist:
		// "Kontak saya kecuali" tidak berlaku di mode ini. Hanya daftar terpilih
		// yang menjadi audiens; validasi privasi juga diulang oleh whatsmeow.
		for _, jid := range policy.List {
			if err := add(jid); err != nil {
				return nil, fmt.Errorf("gagal membaca daftar 'Hanya bagikan kepada': %w", err)
			}
		}
	case types.StatusPrivacyTypeContacts, types.StatusPrivacyTypeBlacklist:
		// Untuk "Kontak saya" dan "Kontak saya kecuali", mulai dari semua
		// kontak tersimpan, lalu normalisasi sebelum menerapkan pengecualian.
		blacklist := make(map[types.JID]struct{}, len(policy.List))
		if policy.Type == types.StatusPrivacyTypeBlacklist {
			for _, jid := range policy.List {
				pn, err := statusPN(ctx, c, jid)
				if err != nil {
					return nil, fmt.Errorf("daftar kontak yang dikecualikan tidak bisa dipastikan: %w", err)
				}
				blacklist[pn] = struct{}{}
			}
		}
		semua, err := c.Store.Contacts.GetAllContacts(ctx)
		if err != nil {
			return nil, fmt.Errorf("gagal membaca kontak WhatsApp: %w", err)
		}
		for jid, kontak := range semua {
			if kontak.FullName == "" {
				continue
			}
			pn, err := statusPN(ctx, c, jid)
			if err != nil {
				// Grup, atau kontak LID tanpa nomor: dilewati. Audiens hanya bisa berkurang, tidak bertambah.
				continue
			}
			if _, dikecualikan := blacklist[pn]; dikecualikan {
				continue
			}
			if err := add(pn); err != nil {
				return nil, err
			}
		}
	default:
		return nil, fmt.Errorf("mode privasi Status %q belum didukung; pengiriman dihentikan agar audiens tidak salah", policy.Type)
	}
	if len(penerima) == 0 {
		return nil, errors.New("tidak ada penerima Status setelah pengaturan privasi diterapkan")
	}
	return penerima, nil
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

// ---------------------------------------------------------------------------
// Riwayat status terkirim dan penarikan (hapus).
//
// Menghapus status berarti mengirim pesan REVOKE ke status@broadcast dengan daftar penerima yang
// SAMA seperti saat mengirim. Karena itu daftar penerima disimpan bersama ID pesan. Status WhatsApp
// hanya hidup 24 jam, jadi catatan yang lebih tua dibuang.

type catatanStatus struct {
	ID       string   `json:"id"`
	Waktu    int64    `json:"waktu"`
	Video    bool     `json:"video"`
	Penerima []string `json:"penerima"`
}

var smu sync.Mutex

const umurStatus = 25 * 3600

func berkasRiwayat() string { return dirData + "/status_terkirim.json" }

// muatRiwayat harus dipanggil dengan smu terkunci.
func muatRiwayat() []catatanStatus {
	if dirData == "" {
		return nil
	}
	b, err := os.ReadFile(berkasRiwayat())
	if err != nil {
		return nil
	}
	var semua []catatanStatus
	if json.Unmarshal(b, &semua) != nil {
		return nil
	}
	sekarang := time.Now().Unix()
	hasil := make([]catatanStatus, 0, len(semua))
	for _, c := range semua {
		if sekarang-c.Waktu < umurStatus {
			hasil = append(hasil, c)
		}
	}
	return hasil
}

// simpanRiwayat harus dipanggil dengan smu terkunci. Ditulis ke berkas sementara lalu diganti
// agar riwayat tidak rusak bila aplikasi dimatikan di tengah penulisan.
func simpanRiwayat(r []catatanStatus) {
	if dirData == "" {
		return
	}
	b, err := json.Marshal(r)
	if err != nil {
		return
	}
	tmp := berkasRiwayat() + ".tmp"
	if os.WriteFile(tmp, b, 0o600) == nil {
		_ = os.Rename(tmp, berkasRiwayat())
	}
}

func catatKirim(id types.MessageID, video bool, penerima []types.JID) {
	smu.Lock()
	defer smu.Unlock()
	ps := make([]string, 0, len(penerima))
	for _, p := range penerima {
		ps = append(ps, p.String())
	}
	r := append(muatRiwayat(), catatanStatus{ID: string(id), Waktu: time.Now().Unix(), Video: video, Penerima: ps})
	if len(r) > 30 {
		r = r[len(r)-30:]
	}
	simpanRiwayat(r)
}

// Riwayat mengembalikan JSON daftar status yang masih bisa dihapus: [{"id","waktu","video","n"}].
func Riwayat() string {
	smu.Lock()
	defer smu.Unlock()
	type ringkas struct {
		ID    string `json:"id"`
		Waktu int64  `json:"waktu"`
		Video bool   `json:"video"`
		N     int    `json:"n"`
	}
	r := muatRiwayat()
	out := make([]ringkas, 0, len(r))
	for i := len(r) - 1; i >= 0; i-- {
		out = append(out, ringkas{ID: r[i].ID, Waktu: r[i].Waktu, Video: r[i].Video, N: len(r[i].Penerima)})
	}
	b, err := json.Marshal(out)
	if err != nil {
		return "[]"
	}
	return string(b)
}

// Hapus menarik status dari semua penerima. Mengembalikan jumlah penerima yang dituju.
// Hasil sukses berarti server WhatsApp menerima perintah hapus; Pixora tidak dapat melihat HP penerima.
func Hapus(id string) (int32, error) {
	mu.Lock()
	c := cli
	mu.Unlock()
	if c == nil || c.Store.ID == nil {
		return 0, errors.New("WhatsApp belum tersambung")
	}
	smu.Lock()
	var cat *catatanStatus
	for _, x := range muatRiwayat() {
		if x.ID == id {
			x := x
			cat = &x
			break
		}
	}
	smu.Unlock()
	if cat == nil {
		return 0, errors.New("status tidak ada di riwayat Pixora atau sudah lewat 24 jam")
	}
	penerima := make([]types.JID, 0, len(cat.Penerima))
	for _, s := range cat.Penerima {
		if j, err := types.ParseJID(s); err == nil {
			penerima = append(penerima, j)
		}
	}
	if len(penerima) == 0 {
		return 0, errors.New("daftar penerima status ini tidak tersimpan")
	}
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
	ctx, cancel := context.WithTimeout(bg, 90*time.Second)
	defer cancel()
	revoke := c.BuildRevoke(types.StatusBroadcastJID, types.EmptyJID, types.MessageID(cat.ID))
	if _, err := c.SendMessage(ctx, types.StatusBroadcastJID, revoke, whatsmeow.SendRequestExtra{StatusJidList: penerima}); err != nil {
		return 0, err
	}
	smu.Lock()
	sisa := make([]catatanStatus, 0)
	for _, x := range muatRiwayat() {
		if x.ID != id {
			sisa = append(sisa, x)
		}
	}
	simpanRiwayat(sisa)
	smu.Unlock()
	return int32(len(penerima)), nil
}
