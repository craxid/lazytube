<p align="center">
  <img src="icon.png" width="160" alt="Ikon LazyTube">
</p>

<h1 align="center">LazyTube</h1>

<p align="center">
  <b>Nonton YouTube versi web tanpa iklan, intro dilewati otomatis.<br>
  Kamu rebahan aja, aplikasinya yang bekerja.</b>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/versi-1.0.4-D8262C" alt="Versi 1.0.4">
  <img src="https://img.shields.io/badge/Android-5.0%2B-3DDC84" alt="Android 5.0+">
  <img src="https://img.shields.io/badge/Kotlin-2.0-7F52FF" alt="Kotlin">
  <img src="https://img.shields.io/badge/paket-id.my.hxa.video-555555" alt="Paket id.my.hxa.video">
</p>

---

## Kenapa Namanya LazyTube?

**Lazy** itu malas gerak, **Tube**-nya dari YouTube.

Malas pencet tombol lewati intro, malas nonton iklan, malas bangun dari rebahan. Semua kemalasan itu diselesaikan aplikasi ini. Kamu cukup rebahan: iklan dihadang di luar, intro dan outro dilewati, video tetap jalan walau layar mati.

Dulu aplikasi ini bernama Magerin sampai versi 1.0.3, diganti nama jadi LazyTube mulai 1.0.4. Isi dan paketnya sama, tidak perlu hapus pasang ulang.

## Tentang

LazyTube adalah aplikasi Android native Kotlin yang membuka YouTube versi web (`m.youtube.com`) di dalam WebView yang sudah dirapikan: bebas iklan, ada tombol lewati intro dan outro, bisa putar latar belakang dan Picture-in-Picture, plus layar awal native untuk mengatur semuanya. Ringan, tanpa dependensi eksternal, dan tidak mengumpulkan data apa pun.

## Fitur

### Anti Iklan 3 Lapis

- **Blokir di jaringan:** permintaan ke domain dan jalur iklan (antara lain `doubleclick.net`, `googlesyndication.com`, `googleadservices.com`, jalur `/pagead/` dan `/get_midroll_`) dipotong sebelum sempat dimuat.
- **Bersihkan tampilan:** slot iklan di halaman seperti *ad slot*, video promosi, dan *display ad* disembunyikan berkala dari DOM.
- **Lewati iklan video:** saat iklan video terdeteksi sedang tayang, iklan dilompati ke akhir dan tombol lewati diklik otomatis.

Bisa dimatikan kapan saja dari layar awal kalau kamu mau mendukung kreator dengan cara biasa.

### Lewati Intro & Outro

- Memakai data komunitas **SponsorBlock** untuk segmen intro dan outro.
- Tombol **Lewati Intro** atau **Lewati Outro** muncul tepat saat video memasuki segmen, sekali ketuk langsung lompat ke akhir segmen.
- Jalan di mode potret maupun layar penuh, tombolnya dipasang di lapisan paling atas pemutar supaya tidak tertutup kontrol video.
- Catatan: cakupannya mengikuti data SponsorBlock, video yang belum ditandai komunitas tidak memunculkan tombol.

### Putar Latar Belakang

- Audio tetap berjalan saat layar mati atau pindah aplikasi, ditopang layanan latar (foreground service) dengan notifikasi pemutar.
- Halaman dijaga tetap dianggap terlihat oleh pemutar web supaya video tidak dijeda sistem.

### Picture-in-Picture

- Menekan tombol Home saat video tayang di Android 8.0 ke atas otomatis mengubah video jadi jendela melayang PiP.

### Layar Awal Native

- Semua setelan ada di layar awal bergaya launcher, tidak perlu utak-atik halaman web: **Anti Iklan**, **Putar Latar Belakang**, dan **Lewati Intro & Outro**, masing-masing dengan saklar pill yang rapi.
- Tombol **Buka YouTube** dan **Buka di Peramban**, plus **Hapus Data Login** untuk membersihkan cookie dan data web.
- Tombol Kembali dari halaman video kembali ke layar awal ini.

### Login Google Persisten

- Masuk ke akun Google seperti biasa, sesi login tersimpan di cookie WebView dan tetap awet antar sesi.
- Alur login yang membuka jendela baru ditangani di WebView yang sama, dan ada tombol kembali khusus saat kamu terlempar ke halaman login Google.

### Layar Penuh Bersih

- Video layar penuh memenuhi layar sampai ke area kamera punch hole, tanpa bilah hitam miring di satu sisi.

### Lainnya

- Tautan di luar YouTube, termasuk YouTube Music, dibuka di peramban eksternal. Musik tetap urusan [Mousike](https://github.com/craxid/mousike).
- Izin kamera dan mikrofon didukung untuk kebutuhan halaman web seperti unggah dan pencarian suara.
- Ukuran aplikasi kecil karena murni memakai framework Android, tanpa satu pun dependensi pihak ketiga.

## Instalasi

1. Unduh APK terbaru dari halaman **Releases** repo ini.
2. Pasang di perangkat Android 5.0 (Lollipop) atau yang lebih baru.
3. Saat pertama dibuka, ketuk **Buka YouTube**, lalu masuk ke akun Google kamu bila mau.
4. Atur saklar di layar awal sesuai selera. Semua setelan bawaan sudah aktif.

## Build dari Sumber

Kebutuhan:

- JDK 17
- Android SDK dengan platform 35 dan build-tools 35.0.1
- Gradle 8.9

Langkah:

```bash
./build.sh clean assembleRelease
```

Hasilnya ada di `app/build/outputs/apk/release/`. Untuk rilis yang bisa dipasang, siapkan keystore kamu sendiri dan arahkan konfigurasinya di `app/build.gradle.kts`, karena keystore pengembang tidak ikut disimpan di repo ini.

## Teknologi

| Bagian | Isi |
| --- | --- |
| Bahasa | Kotlin |
| Tampilan | View XML native, tanpa Compose |
| Mesin halaman | Android WebView |
| Min SDK | 21 (Android 5.0) |
| Target SDK | 35 (Android 15) |
| Dependensi eksternal | Tidak ada |
| Data segmen | SponsorBlock API |

## Privasi

LazyTube tidak punya server sendiri dan tidak mengirim data ke mana pun. Satu-satunya koneksi keluar adalah ke YouTube yang kamu buka dan ke API SponsorBlock saat mengambil data segmen. Login dan cookie tersimpan lokal di penyimpanan WebView perangkat kamu dan bisa dihapus kapan saja lewat tombol **Hapus Data Login**.

## Disclaimer

LazyTube adalah aplikasi penggemar yang tidak resmi. YouTube adalah merek dagang Google LLC. Aplikasi ini tidak berafiliasi, tidak didukung, dan tidak disponsori oleh Google LLC.

## Pengembang

**CraXID**

- GitHub: [github.com/craxid](https://github.com/craxid)
- Email: dev@hxa.my.id

---

<p align="center">Dibuat untuk kaum rebahan.</p>
