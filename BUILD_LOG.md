# LightOS — Log & Langkah Pembuatan

## Fitur (pengaturan disederhanakan + Catatan/Kalkulator/Timer lanjutan)
- **Pengaturan jadi dua mode.** Pertama kali dibuka hanya ada **empat pintu**: `Tampilan`, `Folder & Aplikasi`, `AI & Suara`, `Izin & Sistem` — plus baris `Tampilkan semua pengaturan` di bawah dan kotak cari di atas. Baris terakhir di daftar lengkap berisi `Kembali ke mode sederhana`. Pilihan disimpan di pref `settings_simple` (bawaan: sederhana).
- **Catatan bisa di-pin dan dibagikan.** Bintang `★`/`☆` di tiap baris menaruh catatan di atas daftar (pref `notes_items`, field `pinned`); di editor ada tombol `PIN` dan `BAGIKAN` (bagikan lewat `ACTION_SEND` → aplikasi apa pun, mis. WhatsApp atau Gmail).
- **Timer tahan ditutup.** Sisa waktu disimpan sebagai `timer_end_at`; begitu LightOS dibuka lagi, timer melanjutkan sisa waktunya, dan kalau sudah lewat tampil `SELESAI`. Saat waktu habis getaran diulang **8× (450 ms tiap 2,6 detik)** ditambah satu nada, jadi tidak terlewat kalau HP di saku.
- **Kalkulator sekarang menghormati urutan hitung dan kurung.** `evalSimple` ditulis ulang sebagai parser rekursif (`ExpressionParser`): `+ − × ÷`, tanda minus di depan, dan `( )`. Jadi `2+3×4 = 14`, `(2+3)×4 = 20`. Baris tombol: `( ) % ÷`, `7 8 9 ×`, `4 5 6 −`, `1 2 3 +`, `0 . ⌫ =`. Tekan lama angka hasil untuk **menyalin** ke papan klip.
- **Pratinjau ikut:** mode pengaturan sederhana + tombol keluar, bintang pin di daftar catatan, dan tombol kalkulator dengan kurung.

## Fitur (aplikasi bawaan dirapikan: Catatan, Kalkulator, Timer)
- **Catatan sekarang banyak catatan** (`Notes.kt` + pref `notes_items`): daftar catatan dengan judul (baris pertama), cuplikan isi, dan waktu ("hari ini 14:05", "kemarin 09:12", "3 Des"); ketuk untuk membuka, `×` untuk menghapus, tombol kanan bawah `BARU` untuk catatan baru, `SELESAI` untuk kembali ke daftar. Catatan tunggal versi lama **dimigrasikan otomatis** menjadi satu catatan di daftar (tidak ada isi yang hilang).
- **Catatan ikut tersimpan otomatis** tiap ketukan (tanpa tombol simpan), tersimpan juga di cadangan JSON (`notesItems`), dan pencarian pengaturan mencari **isi semua catatan** (hasilnya langsung membuka catatan yang cocok).
- **AI `catat …`** sekarang membuat catatan baru di daftar, bukan menempel ke satu teks panjang.
- **Kalkulator:** tombol baru `⌫` (hapus satu), `%` (persen), `±` (ubah tanda), `00`, dan **riwayat 3 hitungan terakhir** di atas layar hasil; riwayat tidak direset saat `HAPUS` ditekan.
- **Timer:** preset `5 / 10 / 25 / 45 mnt`, tombol `Reset`, mode `SELESAI` dengan `Ulangi`, dan saat waktu habis **bergetar ±0,6 detik + nada notifikasi** (sebelumnya timer berhenti diam-diam) dan mencatat "Timer selesai" di dock AI.
- **Pratinjau ikut:** daftar catatan + editor, tombol kalkulator baru + riwayat, preset timer + status SELESAI.
- **Status bawaan lain (tanpa perubahan, sudah jalan):** Telepon (papan angka → `ACTION_DIAL`), Pesan (daftar SMS + izin + buka aplikasi pesan), Alarm (layar alarm + tunda), Pengaturan, Kalender (baris agenda di beranda), Jeda Sadar, Fokus.

## Fitur (model lebih pintar + jawaban mengalir + hentikan + ingat konteks)
- **Katalog model jadi 6 pilihan, bertingkat dari ringan ke pintar** (semua Q4_K_M, Hugging Face, tanpa akun):
  | Model | Ukuran | RAM | Catatan |
  |---|---|---|---|
  | SmolLM2 135M | ±100 MB | ±0,2 GB | paling ringan |
  | SmolLM2 360M | ±260 MB | ±0,5 GB | cepat |
  | Qwen2.5 0.5B | ±400 MB | ±0,7 GB | ringan, multibahasa |
  | Llama 3.2 1B | ±810 MB | ±1,3 GB | seimbang |
  | **Qwen2.5 1.5B** | ±990 MB | ±1,9 GB | **DISARANKAN** untuk Infinix GT 30 Pro |
  | **Qwen2.5 3B** | ±1,9 GB | ±3,5 GB | **PALING PINTAR** yang masih nyaman |
  Ukuran mengikuti berkas asli di Hugging Face (mis. Qwen2.5-1.5B Q4_K_M = 986 MB), jadi verifikasi 85% tetap aman.
- **Jawaban mengalir (streaming):** JNI baru `nativeGenerateStream` memanggil `TokenSink.onToken` setiap potongan teks, sehingga balasan muncul kata demi kata di dock AI, bukan menunggu utuh.
- **Tombol `Stop`:** `nativeStop` menyetel flag atomik di mesin; tombol kirim di dock berubah jadi `Stop` selama model menjawab, dan generasi berhenti di potongan berikutnya.
- **Ingat 3 giliran terakhir:** `LocalPrompt.chat(...)` menyusun riwayat (pertanyaan + jawaban, dipotong 400 karakter) sebagai giliran ChatML, jadi model bisa menyambung pertanyaan lanjutan.
- **Jaga ruang penyimpanan:** sebelum mengunduh, layar menolak jika ruang kosong < ukuran model + 64 MB dan menampilkan alasannya.
- **Pratinjau ikut:** daftar 6 model dengan badge + RAM, jawaban bertahap tiruan, dan tombol `Stop`.

## Fitur (mesin AI luring benar-benar berjalan — llama.cpp arm64)
- **Mesin native `liblightosai.so`** dari llama.cpp (tag `b3991`, diambil lewat CMake `FetchContent` saat build, hanya `arm64-v8a`). Berkas: `android/app/src/main/cpp/CMakeLists.txt` + `lightos_ai.cpp` (JNI tipis: `nativeLoad`, `nativeGenerate`, `nativeFree`).
- **Kotlin:** `AiEngine.kt` — `AiEngine.isAvailable()` memuat pustaka dengan try/catch (arsitektur lain → false), `LocalAi` memuat model dari folder model, `LocalPrompt` menyusun format ChatML untuk SmolLM2/Qwen2.5.
- **Dipakai di dock AI:** perintah yang tidak dikenali aturan luring sekarang dijawab model yang terpasang (`…` → jawaban), 160 token, di thread IO. Kalau mesin/model tidak ada, balasannya kembali ke daftar perintah luring — tidak ada yang rusak.
- **Layar `Model AI`:** baris `Mesin AI` menampilkan `Siap · arm64` / `Tidak tersedia di perangkat ini`, dan `Bongkar dari RAM` untuk melepas model tanpa menghapus berkas. Model dilepas otomatis saat layar dibuang (`DisposableEffect`).
- **Versi naik ke `0.3.0`** (`versionName`, tag `v0.3.0-<run>`, aset `LightOS-v0.3.0-release.apk`). Rilis stabil tetap `v0.2.0`.
- **Build:** workflow memasang NDK 26.1.10909125 + CMake 3.22.1 sebelum Gradle; APK tetap arm64 saja agar tidak membengkak.
- **Terbukti masuk APK** (`v0.3.0-78`, dicatat otomatis ke `android/apk-info.log` setiap build):
  `lib/arm64-v8a/liblightosai.so` berukuran 2.630.800 byte dan mengekspor
  `Java_id_lightos_launcher_AiEngine_nativeLoad`, `…nativeGenerate`, `…nativeFree`.
  APK naik 4,39 MB → 6,93 MB karena mesin ini; stub cadangan tetap ada bila sumber gagal diunduh.
- **Batas jawaban 96 token** supaya jawaban pertama tidak terasa lama di HP menengah.
- **Verifikasi lokal:** `lightos_ai.cpp` sudah lolos kompilasi (`g++ -fsyntax-only`) terhadap `llama.h` tag b3991 — nama API yang dipakai: `llama_load_model_from_file`, `llama_new_context_with_model`, `llama_tokenize`, `llama_batch_get_one`, `llama_decode`, `llama_sampler_*`, `llama_token_is_eog`, `llama_free_model`.

## Fitur (model AI bisa diunduh dari Pengaturan → AI)
- **Layar baru `Model AI`** (`Pengaturan → AI, Suara & Bahasa → Model AI`): daftar tiga model GGUF kecil, status per model (`±260 MB · seimbang`, `Mengunduh 43%`, `Terpasang · ketuk untuk memakai`, `Aktif`), plus ruang kosong yang tersisa.
  - `SmolLM2 135M` · ±100 MB · paling ringan
  - `SmolLM2 360M` · ±260 MB · disarankan (270.590.880 byte, nama file & URL dari Hugging Face `bartowski/SmolLM2-360M-Instruct-GGUF`)
  - `Qwen2.5 0.5B` · ±380 MB · paling pintar (`bartowski/Qwen2.5-0.5B-Instruct-GGUF`)
- **Unduhan memakai `DownloadManager` sistem:** jalan terus walau aplikasi ditutup, ada notifikasi progres, tidak butuh izin penyimpanan. File masuk ke folder aplikasi sendiri (`<external files>/Download/models/`), jadi tidak mengotori folder Unduhan dan bisa dihapus lewat baris `Hapus Model Aktif`.
- **Impor dari File:** model `.gguf` yang sudah ada di HP bisa dipilih lewat pemilih file sistem lalu disalin ke folder model.
- **Status tersimpan:** `ai_model` (file aktif) dan `ai_download_id` (unduhan berjalan) di DataStore, jadi progres tetap terlacak setelah HP restart atau aplikasi dibunuh.
- **Izin baru:** `INTERNET` (wajib untuk mengunduh; izin normal, otomatis aktif, tidak bisa dicabut pengguna).
- **Jujur soal mesin:** layar model menuliskan bahwa berkas model disimpan dulu, sedangkan mesin inferensi (llama.cpp) menyusul di pembaruan berikutnya — selama belum ada, semua perintah tetap dijalankan aturan luring yang sudah ada.
- **Pratinjau ikut:** layar `Model AI` dengan unduhan tiruan (progres berjalan), impor file, dan hapus model.

## Fitur (AI luring: kosakata perintah diperluas)
- **Perintah baru di dock AI** (teks maupun suara, `runAiCommand`):
  - `bantuan` / `perintah` — daftar contoh perintah langsung di percakapan.
  - `baterai`, `jam berapa`, `tanggal` — info cepat.
  - `berhenti` / `stop` / `matikan timer` — menghentikan timer.
  - `alarm 6 pagi`, `alarm 18.30` — membuka aplikasi alarm bawaan HP lewat `AlarmClock.ACTION_SET_ALARM` (tanpa izin tambahan; tidak ada alarm yang berjalan di latar).
  - `jeda sadar` — memulai Jeda Sadar sesuai profil malam/siang.
  - `kecerahan 60` — mengatur kecerahan (izin `WRITE_SETTINGS` sudah ada).
  - `semua aplikasi`, `pengaturan` — pindah layar.
- **Tidak paham → tidak lagi membingungkan:** balasan ganti jadi `Belum paham "…"` disertai lima contoh perintah, bukan lagi janji "terhubung ke model AI".
- **Daftar perintah di Pengaturan** (`AI, Suara & Bahasa`) ikut diperbarui, begitu juga dock AI di `preview/index.html`.
- Tetap luring dan berbasis aturan: tidak ada model bahasa, tidak ada permintaan jaringan, APK tidak bertambah.

## Perbaikan (ikon knob kembali, tambah app ke folder, pengaturan disederhanakan)
- **Ikon knob digambar ulang:** empat ikon yang tadi diganti huruf/emoji (`☀` cahaya, `♪` volume, `☾` tidur, `⚙` pengaturan, plus papan ketik) sekarang digambar sendiri dengan `Canvas` lewat `MonoGlyph(...)` — garis monokrom, tajam di semua kerapatan layar, tanpa menambah APK (tidak memakai pustaka ikon). Bentuknya mengikuti ikon garis di `preview/index.html`. Ikon `☀` sebelumnya bisa tampil sebagai emoji berwarna tergantung font HP; itu sebabnya terlihat berubah.
- **`+ TAMBAH` kembali di layar folder:** tombol kanan bawah folder lagi-lagi `+ TAMBAH` (menampilkan daftar semua app, ketuk untuk masuk/keluar folder, `✓`/`+` sebagai penanda). `URUTKAN` pindah ke tombol tengah bar bawah, jadi ketiga aksi tetap terjangkau jempol: `← BERANDA` · `URUTKAN` · `+ TAMBAH`.
- **Pengaturan lebih tenang:** chip `SEMUA / TAMPILAN / FUNGSI` dihapus (sering bikin bingung karena menyembunyikan grup), chip saran pencarian dihapus, dan di atas daftar grup kini ada blok **PALING SERING** berisi empat baris yang langsung membuka pilihannya: Jarak Baris Folder, Urutan Isi Folder, Mode Satu Tangan, Pintasan Kanan. Subjudul tiap grup ditulis lebih jelas (mis. "Isi folder, urutan, sembunyikan").
- **Status AI dijelaskan di dalam app:** grup `AI, Suara & Bahasa` kini membuka dengan daftar perintah yang dikenal (`catat`, `timer 5 menit`, `buka …`, `cari …`, `volume 40`, `senter`, `kunci`, `mode malam`) dan catatan bahwa AI masih luring berbasis aturan, belum ada model bahasa.
- **Pratinjau ikut:** blok Paling Sering, subjudul grup baru, catatan perintah AI, serta bar bawah folder `Urutkan` (tengah) + `+ Tambah` (kanan, dengan daftar centang isi folder).

## Fitur (urutan Semua Aplikasi) + percobaan ukuran APK 0.2.1
- **Mode `URUTKAN` di Semua Aplikasi:** tombol kanan bawah di daftar Semua Aplikasi kini `URUTKAN` / `SELESAI`. Masuk mode ini, kotak cari disembunyikan, tiap baris bisa **ditahan lalu diseret** (garis putih penanda tujuan, getar tiap lewat satu baris) atau digeser dengan `▲ ▼`. Urutan disimpan di pref `all_order` dan dipakai setiap kali daftar dibuka; app yang belum ada di daftar tersimpan diletakkan di akhir, jadi app baru tidak merusak urutan.
- **Versi naik ke `0.2.1`** (`versionName` + `VERSION` di workflow): tag harian `v0.2.1-<nomor run>`, aset `LightOS-v0.2.1-release.apk`. Rilis stabil `v0.2.0` tetap ada sebagai jalan pulang.
- **Percobaan R8/minify:** `isMinifyEnabled = true`, `isShrinkResources = true`, plus `android/app/proguard-rules.pro` baru. Komponen yang dipanggil sistem lewat manifest (MainActivity, keyboard, notif listener, aksesibilitas, admin perangkat) di-`keep`, begitu juga `kotlin.Metadata`, Parcelable, dan runtime Compose; sisanya dipangkas. Tujuannya menurunkan APK 20,3 MB lebih jauh tanpa mengubah perilaku. Kalau ada layar yang aneh setelah update, pasang lagi `v0.2.0`.
- **Hasil percobaan R8:** APK **20,3 MB → 4,0 MB** (`v0.2.1-71`) — jauh di bawah perkiraan ±8–10 MB. Semua kelas `id.lightos.launcher.**` tetap utuh (kodenya kecil), yang dipangkas pustaka Compose/Material yang tak terpakai.
- **Catatan rilis:** build harian memakai `--latest=false` supaya penanda "Latest" tetap di rilis stabil `v0.2.0`; rilis stabil dibuat hanya saat commit memuat `[stable]`.
- **Pratinjau ikut:** tombol `Urutkan/Selesai` di daftar Semua Aplikasi + seret baris dan `▲ ▼`.

## Fase 5 — ukuran APK & rilis stabil
- **APK turun 43,0 MB → 20,3 MB** (build `v0.2.0-68`, tanpa minify — R8 sengaja belum dinyalakan agar tidak ada risiko crash yang tak bisa diuji di perangkat): dependensi `androidx.compose.material:material-icons-extended` dilepas (paket ikon itu sendiri puluhan MB dan tanpa minify ikut terbawa penuh). Enam ikon yang dipakai diganti label teks sesuai arah desain LightOS: `☾` mode tidur, `≡` navigasi, `♪` volume, `☀` cahaya, `⚙` pengaturan, `ABC` tombol ketik.
- **Izin:** `android.permission.FLASHLIGHT` dibuang dari manifest (bukan izin Android yang sah); semua izin lain terpakai oleh fitur yang benar-benar ada (`CAMERA` untuk obor, `READ_SMS`, `READ_CALENDAR`, `ACCESS_FINE_LOCATION` untuk Wi-Fi, `RECORD_AUDIO` untuk suara, `WRITE_SETTINGS` untuk kecerahan, `ACCESS_NOTIFICATION_POLICY` untuk Jangan Ganggu, `PACKAGE_USAGE_STATS` untuk pemakaian, `VIBRATE` untuk getar, `POST_NOTIFICATIONS`).
- **Catatan CI:** langkah rilis stabil menulis catatan ke `/tmp/notes.md` lalu memakai `--notes-file`; blok YAML multiline di dalam `--notes "…"` membuat workflow ditolak GitHub (run gagal 0 detik tanpa job), jadi jangan diulang.
- **Rilis stabil `v0.2.0`:** workflow kini bisa menandai rilis stabil saat pesan commit memuat `[stable]` — tag `v0.2.0` (tanpa nomor run) dibuat ulang berisi APK yang baru dibangun dan ditandai sebagai rilis terbaru, sementara build harian tetap `v0.2.0-<nomor run>`.

## Fitur (seret untuk menggeser app + jalan cepat dari beranda)
- **Tahan & seret** baris app di mode `URUTKAN`: baris terangkat, garis putih menandai posisi tujuan, getar tiap kali melewati satu baris. Lepas jari → app pindah ke posisi itu dan urutan langsung tersimpan. Tombol `▲ ▼` tetap ada untuk geser satu langkah yang presisi.
- **Jalan pintas dari beranda:** tahan (long-press) sebuah folder di beranda → folder itu langsung terbuka dalam mode `URUTKAN`. Ketukan biasa tetap membuka folder seperti biasa.
- `moveFolderAppTo(from, to)` menggantikan logika geser lama; semua perubahan urutan ditulis ke pref `folder_order` dengan kunci stabil (nama paket / nama entri bawaan).
- **Pratinjau ikut:** seret baris (drag & drop) + klik kanan pada folder beranda masuk mode urutkan, plus teks petunjuk di atas daftar.
- **Izin dirapikan:** `android.permission.FLASHLIGHT` dihapus dari manifest — itu bukan izin Android yang sah; obor cukup memakai `CameraManager.setTorchMode` dengan izin `CAMERA`.

## Fitur (geser app satu per satu di dalam folder)
- **Mode `URUTKAN`:** di layar folder, tombol kanan bawah kini `URUTKAN` (dulu `+ TAMBAH`). Menekannya masuk mode geser: setiap baris menampilkan `▲ ▼`, satu ketukan memindahkan app satu langkah, getar halus tiap langkah. Tombol kanan berubah `SELESAI` untuk keluar. Mode ini otomatis menyalakan `Urutan Isi Folder = Urutan Sendiri`.
- **Urutan disimpan per folder** di pref `folder_order` (`folderId=pkg1,pkg2,…`), memakai kunci stabil: nama paket, atau nama entri untuk alat bawaan (`Catatan`, `Kalkulator`, …). App yang belum ada di daftar tersimpan diletakkan di akhir, jadi menambah app baru tidak merusak urutan lama.
- **Long-press tetap berfungsi** untuk menu app di luar mode geser; di dalam mode geser ketukan baris tidak membuka app agar tidak salah.
- **Pratinjau ikut:** tombol `Urutkan/Selesai` dan geser `▲▼` pada isi folder.

## Perbaikan (isi folder menempel bawah + pengaturan urutan isi folder)
- **Isi folder dimulai dari bawah:** `LazyColumn` di layar folder memakai `verticalArrangement = Arrangement.Bottom`, jadi aplikasi pertama menempel di atas bar bawah dan bertambah ke atas — sama seperti daftar folder di beranda.
- **Pengaturan baru `Urutan Isi Folder`** (`Pengaturan → Folder & Aplikasi`): `Urutan Sendiri` (bawaan: alat bawaan LightOS lalu aplikasi terpasang sesuai urutan pemasangan/pilihan), `Abjad A–Z`, `Abjad Z–A`. Pilih lewat panel opsi (bukan ketuk berulang), tersimpan di pref `folder_sort`, dan langsung berlaku saat kembali ke folder. Urutan ini hanya mengatur tampilan — isi folder tidak diubah.
- **Pratinjau ikut:** isi folder rata bawah + baris & opsi `Urutan Isi Folder`.

## Perbaikan (jarak antar folder dikembalikan, daftar tetap menempel bawah)
- **Jarak antar label folder kembali seperti versi awal:** `FolderRow` tidak lagi dipaksa tinggi `maxHeight / jumlah folder` (44–96dp). Tinggi baris sekarang murni dari isi: teks 19sp + `horizontal 10dp / vertical 13dp` (mengikuti `Jarak Baris Folder` 10/13/16dp).
- **Daftar tetap dimulai dari bawah:** `LazyColumn` beranda tetap memakai `verticalArrangement = Arrangement.Bottom`, jadi folder pertama menempel di atas bar bawah dan bertambah ke atas — bukan turun dari atas layar.
- **Baris `Jumlah Folder per Layar` dipensiunkan** dari Pengaturan, panel cepat, indeks pencarian, dan Diagnostik karena satu-satunya efeknya adalah meregangkan jarak baris. Pref `folder_rows` dan nilainya di profil dibiarkan (tidak lagi dipakai render).
- **Pratinjau ikut:** baris folder tanpa tinggi minimum, chip `Folder / layar` dihapus, pratinjau mini memakai jumlah folder sebenarnya.

## Fase 4 — gelombang 3 (penutup fase: ringkasan izin, ukuran APK, README)
- **Ringkasan izin di layar awal:** wizard `SIAPKAN LIGHTOS` kini punya baris `7/8 izin siap` di atas daftar langkah (putih bila lengkap) plus tautan `AUDIT LENGKAP` yang langsung membuka layar Audit Izin.
- **Ukuran APK di Diagnostik:** baris `Ukuran APK` (`12,4 MB`) dihitung dari `PackageManager` + `apkSizeText()`, sebaris dengan `Minggu Ini`, `Satu Tangan`, dan `Cadangan`.
- **README ditulis ulang** menjadi ringkasan produk: beranda, pengaturan, fungsional harian, ketenangan & kendali, struktur kode, dan rencana fase.
- **Penanda versi di CI:** `build-apk.yml` kini memakai satu variabel `VERSION=0.2.0` untuk tag rilis, nama berkas APK (`LightOS-v0.2.0-release.apk`), judul, dan catatan rilis — sebelumnya nama APK masih dipatok `v0.1.0`. Menaikkan versi berikutnya cukup mengubah satu baris itu (bersamaan dengan `versionName` di `build.gradle`).
- **Fase 4 selesai** (gelombang 1–3): laporan 7 hari, audit izin + ukuran, jam tenang per app, batas pemakaian, DND otomatis, tunda 5/10/15. Berikutnya Fase 5: stabilisasi di perangkat sebelum menambah fitur.

## Fase 4 — gelombang 2 (Jam tenang per aplikasi)
- **Layar `Jam Tenang per App`** (`Fokus & Jeda Sadar → Jam Tenang per App`): ketuk app → chip rentang `09:00–17:00`, `17:00–21:00`, `21:00–06:00`, atau `Mati`. Tersimpan di `quiet_hours` (`pkg=mulai-selesai` per baris).
- **Penegakan di pintu masuk:** `openEntry()` dan pintasan bawah bertipe `app` memeriksa `inQuietHours()` lebih dulu. Di dalam rentang → layar blokir dengan alasan `Aplikasi ini masuk jam tenang.` (bukan pesan Jeda Sadar). Rentang yang melewati tengah malam (`21-06`) didukung.
- **Alasan blokir eksplisit:** state `blockedReason` membedakan `Blokir` vs `Jam tenang`, jadi pesan di layar blokir selalu sesuai penyebabnya.
- **Pratinjau ikut:** layar jam tenang dengan chip rentang + data contoh.

## Fase 4 — gelombang 1 (Laporan 7 hari, Audit izin & ukuran APK)
- **Layar `Laporan 7 Hari`** (`Perizinan Sistem → Laporan Mingguan`): satu baris per hari dengan label hari + tanggal, durasi `2j 10m`, dan garis porsi terhadap hari terberat. Kepala layar menampilkan total 7 hari (mis. `13j 8m`) dan rata-rata harian. Data dari `DeviceStats.dailyUsage()` (7 kueri `UsageStatsManager`, satu per hari).
- **Layar `Audit Izin & Ukuran`** (`Perizinan Sistem → Audit Izin & Ukuran`): 13 baris status (`OK`/`Belum`) untuk Launcher Default, Aksesibilitas, Admin, Akses Notifikasi, Izin Notifikasi, Usage Access, Kalender, Mikrofon, SMS, Lokasi (Wi-Fi), Ubah Cahaya, Kebijakan Notifikasi, Baterai XOS; ditambah **Ukuran APK** dari `PackageManager` + `apkSizeText()` dan tombol `Buka Panduan Izin`. Angka `belum` di kepala layar jadi daftar tugas singkat.
- **Pratinjau ikut:** kedua layar dengan data contoh.

## Progres Terbaru (Tunda 5/10/15, batas pemakaian per app, ringkasan mingguan, DND otomatis)
- **Tunda bisa diatur:** tindihan alarm punya tiga tombol `Tunda 5 / 10 / 15 mnt` (yang aktif ditandai putih), dan `Tampilan → Tunda Alarm` menyimpan pilihan bawaannya di pref `snooze_minutes`.
- **Batas pemakaian harian per aplikasi:** layar `Batas Pemakaian` (grup Fokus & Jeda Sadar). Ketuk app → chip `15m / 30m / 60m / 120m / Mati`. Tersimpan di `usage_limits`. Pemeriksa berjalan tiap detik-tick kalender (murah, memakai data UsageStats yang sudah ada): begitu batas lewat → HUD `BATAS 42m`, getar pendek, dan notifikasi; diingatkan **sekali per app per hari**.
- **Ringkasan mingguan:** baris `Minggu Ini` di Diagnostik berisi total 7 hari terakhir + rata-rata harian (`8j 20m · rata 71m/hari`), lewat `DeviceStats.weeklyUsage()`.
- **Jangan Ganggu otomatis 22:00–06:00:** toggle di grup Fokus. Bila izin kebijakan notifikasi ada, ringer dipaksa `HENING` saat masuk jendela dan dikembalikan `AKTIF` di luar jendela; otomatis berhenti saat alarm berbunyi atau sedang ditunda, lalu menyala lagi setelahnya. Tidak menyentuh setelan manualmu di luar jendela.
- **Pratinjau ikut:** tiga tombol tunda, layar Batas Pemakaian dengan chip, dan baris DND + Minggu Ini.

## Progres Terbaru (Tunda 5 menit, sisa waktu alarm, layar Pemakaian)
- **Alarm berbunyi dengan dua pilihan:** begitu waktunya tiba, muncul tindihan layar penuh berisi jam alarm + `Tunda 5 mnt` dan `Matikan`. Tunda menjadwalkan dering ulang tepat 5 menit kemudian (getar pola alarm lagi); Matikan langsung menutup. Berjalan juga saat kamu sedang di layar lain.
- **Sisa waktu alarm:** layar Alarm menampilkan `7 jam 12 mnt lagi · besok` di bawah angka besar, dihitung dari jam sekarang dan ikut ter-reset tiap kali alarm diubah.
- **Layar Pemakaian Hari Ini:** baris `Pemakaian Hari Ini` (grup Perizinan Sistem) membuka daftar 8 aplikasi teratas hari ini — nama, menit, dan garis panjang sesuai porsi. Ketuk satu baris untuk membuka aplikasinya. Butuh Usage Access; tanpa izin muncul penjelasan.
- **Pratinjau ikut:** tindihan alarm dengan tombol tunda/matikan, sisa waktu alarm, dan layar pemakaian dengan data contoh.

## Progres Terbaru (Alarm harian, pemakaian per aplikasi, pengaturan satu tangan, getar berbeda)
- **Alarm sesungguhnya:** layar `Alarm` (dibuka dari `Tampilan → Alarm`, atau dari Layar Tidur → `ATUR ALARM`). Pilih jam dari grid 24 tombol (00–23), menit dari `00/15/30/45`, dan `Ulangi Harian: Ya/Tidak`. Tersimpan di `alarm_hour` / `alarm_minute` / `alarm_daily`. Saat waktunya tiba: HUD `ALARM`, getar pola panjang, notifikasi kanal `lightos_reminder`; sekali pakai langsung mati sendiri. Anti-ulang memakai kunci tanggal-jam-menit.
- **Pemakaian per aplikasi hari ini:** `DeviceStats.topAppsToday()` membaca `UsageStatsManager` (hari ini, >1 menit) dan baris `Terpakai Hari Ini` di Diagnostik menampilkan 3 teratas dengan nama app + menit.
- **Pengaturan ikut mode satu tangan:** daftar grup di layar Pengaturan menempel ke bawah (62% tinggi layar) saat `Mode Satu Tangan` aktif, jadi semua target sentuh tetap di jangkauan jempol.
- **Getar berbeda:** alarm `[0,140,90,140,90,380]` vs pengingat `[0,45]`, masing-masing juga memicu HUD-nya sendiri. Izin `POST_NOTIFICATIONS` sudah ada di manifest untuk notifikasi pengingat/alarm.
- **Pratinjau ikut:** layar Alarm, baris alarm di Layar Tidur, baris `Alarm` di pengaturan, daftar pengaturan rata bawah saat satu tangan, dan getar alarm/pengingat.

## Progres Terbaru (Mode satu tangan, kata cari terakhir, pengingat di Layar Tidur, diagnostik)
- **Mode Satu Tangan** (`Tampilan → Mode Satu Tangan`): blok jam/tanggal/agenda di atas disembunyikan, diganti **jam ringkas 22sp** yang menempel tepat di atas bar bawah; roda knob dipaksa ke posisi bawah; label bar bawah naik 11sp→13sp. Semua yang perlu dijangkau berada di separuh bawah layar.
- **Kata cari terakhir** disimpan di pref `last_search` setiap kali sebuah hasil pencarian diketuk, lalu muncul sebagai chip pertama di baris saran (tidak diduplikasi bila sudah termasuk saran bawaan).
- **Pengingat di Layar Tidur:** chip `5 / 15 / 30 / 60 mnt` di bawah jam. Saat aktif tampil `PENGINGAT 12 MNT · HAPUS` (ketuk untuk membatalkan). Ketika waktunya tiba: HUD `PENGINGAT` + getar + notifikasi kanal `lightos_reminder` (izin `POST_NOTIFICATIONS` ditambahkan; tanpa izin, HUD tetap muncul). Waktu pengingat disimpan di pref `reminder_at`, jadi tetap hidup setelah aplikasi ditutup-buka.
- **Diagnostik bertambah:** `Baterai` (persen), `Pengingat` (sisa menit / Mati), `Cadangan` (tanggal & umur), `Satu Tangan` (Aktif/Mati) — memudahkan cek cepat tanpa masuk pengaturan.
- **Pratinjau ikut:** kelas `one-hand` (jam pindah ke atas bar bawah), chip kata cari terakhir, dan chip pengingat di layar tidur.

## Progres Terbaru (Profil via Wi-Fi, ringkasan notifikasi di beranda)
- **Profil otomatis per Wi-Fi:** baris `Profil via Wi-Fi` (grup Tampilan). Cara pakai: pilih dulu profil yang diinginkan, lalu ketuk baris itu — SSID yang sedang tersambung disimpan sebagai pemicu (`wifi_trigger` = `ssid|profil`). Pemantau berjalan tiap 2 menit: begitu kembali ke jaringan itu, profil diterapkan otomatis. `Hapus Pemicu Wi-Fi` mematikan pemicu.
- **Izin hanya saat dipakai:** SSID butuh `ACCESS_FINE_LOCATION` di Android 10+. Izin diminta **hanya** ketika kamu mengetuk baris `Profil via Wi-Fi` dan izinnya belum ada; tanpa izin, fitur ini diam dan tidak pernah menagih.
- **Ringkasan notifikasi di beranda:** bila ada notifikasi aktif, muncul satu baris redup `3 notifikasi · WhatsApp` di bawah agenda; ketuk untuk masuk layar Notifikasi. Tidak ada notifikasi = tidak ada baris.
- **Perapian izin:** `CALL_PHONE` dihapus dari manifest (panggilan memakai `ACTION_DIAL`), ditambah `ACCESS_WIFI_STATE` + `ACCESS_FINE_LOCATION`.
- **Pratinjau ikut:** baris pemicu Wi-Fi (dengan SSID contoh `Rumah-5G`) dan ringkasan notifikasi di beranda.

## Progres Terbaru (Hapus notifikasi, cadangan otomatis mingguan)
- **Hapus satu notifikasi:** `NotifBus` kini memegang referensi listener (`attach`/`dismiss`) dan menyimpan `sbn.key` di tiap `NotifRow`. Di layar Notifikasi, **tekan lama** satu baris untuk membuang notifikasi itu saja (`cancelNotification`), sementara ketuk biasa tetap membuka app-nya. Petunjuk `TEKAN LAMA = HAPUS` ada di kanan tiap baris.
- **Cadangan otomatis mingguan:** berkas `lightos-cadangan.json` ditulis ke `getExternalFilesDir()` berisi seluruh `backupJson()`. Pemeriksaan berjalan sekali saat aplikasi dibuka: bila belum pernah ada cadangan atau sudah lewat 7 hari, cadangan dibuat dan waktunya disimpan di pref `last_backup`. Baris `Cadangan Otomatis` di `Perizinan Sistem` menampilkan `Mingguan · 27/12 · 1 hari lalu` dan bisa diketuk untuk mencadangkan sekarang.
- **Pratinjau ikut:** tombol `HAPUS` per notifikasi dan baris cadangan otomatis (menulis ke `localStorage`).

## Progres Terbaru (Notifikasi ringkas, saran cari, data notifikasi nyata)
- **`NotifBus` menyimpan isi**, bukan cuma jumlah: `NotifRow(pkg, title, text)` diambil dari `NotificationListenerService.activeNotifications` (judul + teks, maks 12, urut terbaru). Dot folder & titik grill tetap memakai hitungan yang sama.
- **Layar `Notifikasi`** (teks saja, tanpa ikon): satu baris per notifikasi berisi nama app (huruf kecil semua, 9sp), judul, dan potongan teks; ketuk untuk membuka app-nya. Ada juga status `Akses notifikasi belum aktif` bila listener belum tersambung. Dibuka dari `Pengaturan → Perizinan Sistem → Notifikasi Masuk (N aktif)`.
- **Saran cepat di kotak cari:** saat kotak kosong muncul chip `Profil · Pesan · Notifikasi · Catatan · Timer · Tidur`; sekali ketuk langsung menjalankan pencarian universal (dan memunculkan hasilnya).
- **Pratinjau ikut:** layar notifikasi dengan tiga contoh, baris `Notifikasi Masuk`, dan chip saran.

## Progres Terbaru (Layar Tidur, pintasan profil tertentu, cari isi catatan & SMS)
- **Layar Tidur:** layar hitam penuh berisi jam 68sp, tanggal (`SEN 29`), baterai, dan petunjuk `KETUK UNTUK BANGUN` — ketuk di mana saja atau tekan Back untuk kembali. Dibuka dari `Pengaturan → Tampilan → Layar Tidur` atau aksi pintasan `Layar Tidur` (`TIDUR`).
- **Pintasan bisa menyimpan profil tertentu:** pemilih pintasan bawah kini punya bagian `PROFIL TAMPILAN` (Siang, Malam, Fokus, dan profil buatan sendiri). Nilai disimpan sebagai `look|<id>`, label bar bawah mengikuti nama profil, dan sekali ketuk langsung menerapkan profil itu (plus HUD singkat). Aksi `Panel Profil` tetap ada untuk memilih dari panel.
- **Cari universal makin dalam:** kotak cari kini juga membaca **isi catatan** (hasil `Catatan`) dan **isi/penghubung SMS** (`Pesan · <nomor>`), selain pengaturan, alat, aplikasi, folder, dan aksi.
- **Pratinjau ikut:** layar tidur, opsi `PROFIL`/`TIDUR` pada pintasan bawah, dan hasil cari dari catatan + pesan.

## Progres Terbaru (Pesan belum dibaca, aksi Panel Profil, ekspor-impor profil)
- **Pesan belum dibaca:** `SmsBox.unreadCount()` menghitung `content://sms/inbox` dengan `read = 0`; diperbarui tiap menit di latar (hanya bila izin `READ_SMS` sudah ada — tanpa izin tidak pernah meminta). Angkanya tampil di `Launcher & Bawaan → Pesan` (`3 belum dibaca`) dan di header layar Pesan (`12 · 3 baru`).
- **Aksi `Panel Profil`:** aksi baru di pemilih pintasan bawah (label `PANEL PROFIL`, glyph `◧`) yang langsung membuka panel cepat setengah layar untuk ganti profil tanpa masuk Pengaturan.
- **`Bagikan Profil` / `Impor Profil`** (grup Tampilan): berbagi hanya profil tampilan + status jadwal sebagai JSON (`kind: look-profiles`), dan mengimpor balik dari papan klip dengan menggabungkan profil yang belum ada (id sama dilewati). Setelan lain tidak tersentuh.
- **Pratinjau ikut:** jumlah belum dibaca di baris Pesan dan header, tombol salin/tempel profil lewat `navigator.clipboard`.

## Progres Terbaru (Profil simpan-sendiri, jadwal 06/18, batal 10 detik, cari universal, telepon & pesan)
- **Profil milik sendiri:** `Pengaturan → Tampilan → Profil Tampilan` kini menampilkan `Siang · Malam · Fokus · Profil 1 · Profil 2 · … · Simpan Profil Ini`. Pilih `Simpan Profil Ini` dan seluruh nilai desain saat itu (grill, posisi knob, daftar folder, jam, jarak baris, folder/layar, AI dock, mode malam) langsung disimpan sebagai profil baru di pref `look_profiles` (`id|label|grill|knobCenter|knobOnLeft|foldersBottom|clock|rowPad|rows|compactDock|night` per baris). Profil buatan sendiri ikut muncul di panel cepat.
- **Jadwal profil otomatis:** baris `Jadwal Profil Otomatis` (grup Tampilan) → `Aktif` = Siang 06:00–17:59, Malam 18:00–05:59. Hanya menyentuh profil bawaan; kalau kamu sedang memakai profil sendiri atau `Khusus`, jadwal diam. Disimpan di `auto_profile`.
- **Batalkan perubahan (10 detik):** setiap perubahan tampilan menyimpan snapshot nilai sebelumnya. Chip `KEMBALIKAN TAMPILAN · BATAL` muncul di panel cepat dan baris `Batalkan Perubahan Terakhir` muncul di grup Tampilan; hilang sendiri setelah 10 detik.
- **Cari universal:** kotak cari di puncak Pengaturan sekarang membaca empat sumber sekaligus — baris pengaturan (`Pengaturan`), alat bawaan (`Alat`: telepon, pesan, catatan, kalkulator, timer), aplikasi terpasang (`Aplikasi`), folder (`Folder`), dan aksi (`Aksi`: kunci, mode malam, jeda sadar, fokus). Mengetuk hasil langsung membuka layarnya — bukan hanya membuka grup pengaturan.
- **Telepon (layar sendiri):** papan angka 12 tombol mono, nomor besar, `HAPUS`/`KOSONG`/`TELEPON`. Panggilan memakai `ACTION_DIAL` (tidak memaksa izin `CALL_PHONE`), jadi tetap bisa dipakai walau izin telepon ditolak.
- **Pesan (layar sendiri):** kotak masuk SMS dibaca dari `content://sms/inbox` (`SmsBox.loadThreads`, satu baris per nomor, 40 terbaru). Izin `READ_SMS` diminta saat pertama dibuka; bila ditolak muncul penjelasan + tombol `Izinkan` lagi. Mengetuk percakapan membuka aplikasi pesan bawaan untuk membalas.
- **Pintu masuk baru:** entri `sys:dialer` / `sys:sms` kini bertipe `tool-phone` / `tool-sms` (dulu hanya melempar ke aplikasi sistem), dan grup `Launcher & Bawaan` berisi baris `Telepon`, `Pesan`, `Aplikasi Bawaan Sistem`.
- **Pratinjau (`preview/index.html`) ikut:** penyimpanan profil, jadwal 06/18, chip batal, cari universal (aplikasi/folder/aksi), plus layar telepon dan pesan dengan data contoh.

## Progres Terbaru (Profil tampilan, panel setengah layar, cari pengaturan, sorot perubahan)
- **Profil Tampilan (Siang / Malam / Fokus):** satu ketukan mengubah seluruh nilai desain sekaligus — grill, posisi knob, jam, jarak baris, folder per layar, AI dock, dan mode malam. Tersimpan di `appearance_profile`; begitu ada nilai yang diubah manual, profil otomatis jadi **Khusus**.
- **Panel setengah layar:** `Pengaturan → Tampilan & Ergonomi → Buka Panel Cepat`, atau **geser ke bawah** di zona gestur bawah. Beranda tetap hidup di atas; panel menempel di bawah dengan pegangan yang bisa ditarik (32%–94% tinggi), berisi chip langsung untuk Profil, Jam, Folder/layar, Jarak baris, Knob vertikal, Daftar folder, plus jalan pintas `BUKA PENGATURAN LENGKAP`. Back/ketuk latar = tutup.
- **Cari pengaturan:** kotak cari di puncak Pengaturan membaca indeks ±50 baris (`jam`, `grill`, `pin`, `kalender`, …); hasil menampilkan nama baris + grupnya, dan mengetuk hasil langsung membuka grup itu dengan barisnya sudah terbuka. Di dalam grup, filter yang sama menyaring baris dan bisa dilepas lewat chip `TAMPILKAN SEMUA`.
- **Sorot perubahan:** baris yang baru diubah menyala redup selama 1,6 detik, jadi jelas mana yang barusan dipakai saat mencoba-coba.
- **`Geser ke Bawah → Panel Cepat`** (grup Gestur) bisa dimatikan; gestur atas tetap tidak aktif.
- **Catatan teknis (penting untuk gelombang berikutnya):** `LightOSApp()` menembus batas 64 KB per method (`MethodTooLargeException`) karena `Column`/`Row`/`Box` adalah fungsi **inline**. Dua langkah perbaikan: (1) blok baru dipindah ke komposabel terpisah — `QuickLookSheet`, `SettingsSearchField`, `SettingOptionPanel`, `SettingsTabs`, `SettingsGroupList`, `SettingsSearchResults`, `QuickSettingRow`; (2) seluruh layar dipindah ke empat lambda komposit — `contentSimple()` (beranda, folder, semua aplikasi, catatan/kalk/timer, jeda, blokir), `contentEditor()` (tata letak, edit folder), `contentSettings()` (pengaturan + sub-pengaturan), `contentSystem()` (PIN, tersembunyi, pemilih pintasan, app terjeda, wizard izin, diagnostik, pulihkan). Kalau menambah layar baru, taruh di salah satu lambda itu — jangan di `LightOSApp()` langsung.

## Progres Terbaru (Pilih manual, tab Tampilan/Fungsi, reset tampilan)
- **Tanpa siklus lagi:** baris pengaturan yang punya beberapa nilai kini menampilkan `▾`; sekali ketuk langsung membuka daftar opsinya tepat di bawah baris (`140dp / 155dp / 165dp / 180dp`, `34sp / 38sp / 42sp / 46sp`, `10 / 13 / 16dp`, `4 / 5 / 6 folder`, `3 / 5 / 10 detik`, dan seterusnya). Nilai aktif ditandai `●`, satu ketuk langsung dipakai — tidak perlu menekan berulang sampai nilai yang diinginkan lewat.
- **Semua penerapan langsung (`applyChoice`)** menulis ke DataStore saat itu juga, jadi hasilnya bertahan setelah reboot. Pratinjau langsung di grup Tampilan tetap terlihat sambil memilih (tingginya mengecil otomatis supaya daftar opsi muat).
- **Dua kategori pengaturan:** chip `SEMUA · TAMPILAN · FUNGSI` di puncak Pengaturan dengan judul bagian **DESAIN & TAMPILAN** (Tampilan & Ergonomi, Gestur & Tata Letak) dan **FUNGSI LAUNCHER** (Folder, Fokus, AI, Launcher & Bawaan, Perizinan). Sekali ketuk untuk fokus ke bagian yang sedang diatur.
- **Judul grup + petunjuk** di setiap sub-pengaturan (`TAMPILAN & ERGONOMI`, `FOKUS & JEDA SADAR`, …) dan petunjuk `KETUK BARIS ▾ LALU PILIH LANGSUNG`.
- **`Kembalikan Tampilan Awal`:** satu baris untuk mengembalikan grill 165dp, knob kiri–tengah, daftar folder rata bawah, jam 38sp, jarak baris 13dp, 5 folder/layar, dan AI dock penuh.

## Progres Terbaru (Pratinjau langsung, folder per layar, HUD ikut knob, zona gestur 36dp)
- **Pratinjau Langsung:** grup `Pengaturan → Tampilan & Ergonomi` kini punya kartu **PRATINJAU / LANGSUNG** di atas daftar. Miniatur beranda (±30% skala) langsung berubah saat `Posisi Knob Vertikal`, `Ukuran Jam`, `Posisi Daftar Folder`, `Jarak Baris Folder`, `Jumlah Folder per Layar`, `AI Dock Ringkas`, dan `Bar Baterai & Hari` diubah — tidak perlu kembali ke beranda untuk mengecek.
- **`Jumlah Folder per Layar` (4/5/6):** tinggi tiap baris folder = `tinggi area / jumlah` (dibatasi 44–96dp), jadi 4 folder tampil lega dan 6 folder tampil padat. Karena daftar bisa melebihi satu layar, pemilihan lewat knob **otomatis menggeser daftar** hanya bila folder terpilih tidak terlihat.
- **HUD menempel di roda knob:** bar volume/cahaya tidak lagi dipaku di tengah — posisinya memakai rumus yang sama dengan `KnobStrip`, jadi ikut turun saat `Posisi Knob Vertikal = Bawah`.
- **Zona gestur bawah 36dp + haptik:** area ketuk-2× (kunci) dan geser-ke-atas (Semua Aplikasi) diperlebar dari 26dp ke 36dp, dan getaran halus muncul hanya ketika gestur benar-benar dikenali (bukan tiap sentuhan).
- **Perbaikan:** `Bagikan Diagnostik` sebelumnya mengirim teks literal `${it.first}: ${it.second}`; sekarang berisi data sebenarnya. Diagnostik juga menambah baris **Tampilan** (`knob … · …sp · …dp · N/layar`) untuk verifikasi cepat.

## Progres Terbaru (Kontrol tampilan penuh + gestur di area bawah)
- **Pengaturan → Tampilan & Ergonomi:** kini bisa langsung mengubah `Posisi Knob Vertikal` (Tengah/Bawah), `Ukuran Jam` (34/38/42/46sp), `Posisi Daftar Folder` (Bawah/Atas), `Jarak Baris Folder` (10/13/16dp), selain tinggi grill, posisi knob kiri/kanan, bar baterai, dan mode malam.
- **`AI Dock Ringkas`** (grup AI): menyembunyikan log percakapan agar area folder lebih lega.
- **Dua pintasan bawah bisa diganti lewat pemilih**, bukan siklus: `Gestur & Tata Letak → Pintasan Kiri/Kanan (bawah)` membuka daftar Aksi / Bawaan LightOS / Folder / Aplikasi terpasang.
- **Gestur dipindah ke bawah:** ketuk 2× (kunci) dan geser ke atas (Semua Aplikasi) kini bekerja di **zona tengah bar bawah**; area jam/atas tidak lagi menerima gestur, jadi tidak ada salah-kunci saat meraih jam.

## Progres Terbaru (Ergonomi satu tangan: knob di tengah, daftar folder rata bawah)
- **Knob di tengah vertikal:** `KnobStrip` kini memakai `BoxWithConstraints`; roda 170dp diletakkan tepat di `maxHeight/2`, dan 3 ikon mode + `⚙` mengikuti di bawahnya. Ikon bulan tetap di ujung atas, garis track mengisi ruang di antaranya. HUD vertikal ikut pindah ke tengah (`Alignment.CenterStart/End`).
- **Daftar folder rata bawah:** `LazyColumn` beranda memakai `verticalArrangement = Arrangement.Bottom`, sehingga 4 folder menempel di atas bar `CATATAN`/`SEMUA` — semua target sentuh berada di jangkauan jempol.

## Progres Terbaru (Label folder: komposabel khusus)
- Beranda tidak lagi memakai `ListRow` untuk folder, melainkan **`FolderRow`**: satu `Row` dengan `Text` nama (19sp, putih murni, `weight(1f)` + ellipsis), dot, lalu jumlah aplikasi. Tidak ada letter-spacing negatif, tidak ada tinggi tetap — tahan terhadap `fontScale` XOS.
- `HomeLayout.safeName()`: nama folder yang kosong **atau hanya berisi satu glyph** (`✉`, `▤`, …) otomatis tampil sebagai `Folder N`, jadi mustahil muncul baris tanpa label.
- Diagnostik menampilkan **Skala Font** dan nama folder apa adanya (`∅` bila kosong).

## Progres Terbaru (Dua pintasan bawah bisa diganti + label 11sp)
- `Pengaturan → Gestur & Tata Letak` kini punya **`Pintasan Kiri (bawah)`** dan **`Pintasan Kanan (bawah)`**. Ketuk untuk bergilir: Catatan → Kalk → Timer → Semua → Fokus → Kunci → Setelan. Tersimpan di `bottom_left` / `bottom_right`.
- `CATATAN` / `SEMUA` di bar bawah naik ukuran ke **11sp** (tracking 0.5sp) agar terbaca saat jempol menutupi layar.
- **Perbaikan label folder:** nama kosong tidak mungkin lagi membuat baris tanpa judul (`ifBlank { "Folder N" }` di UI, sanitasi di `HomeLayout.encode/decode`), plus baris bantuan bila daftar folder kosong, dan baris `Folder` di Diagnostik yang menampilkan nama folder apa adanya untuk memastikan data vs render.

## Progres Terbaru (Beranda dikembalikan: tanpa baris 4 tombol)
- **Baris 4–5 slot pintasan dihapus** dari beranda beserta baris pengaturannya. Beranda kembali: jam → Fokus Hari Ini → daftar folder → bar bawah `CATATAN` (kiri) & `SEMUA` (kanan).
- Strip geser 26dp di bawah daftar juga dihapus; geser-ke-atas tetap bisa dari **area jam/Fokus** dan dari **overscroll daftar folder**.
- Model data `shortcuts_v1` & layar `shortcut-pick` masih ada di kode (tidak dipakai) agar fitur bisa dihidupkan lagi tanpa menulis ulang.

## Progres Terbaru (Perbaikan: pintasan jadi label teks)
- Baris 4–5 slot pintasan di beranda tidak lagi berupa kotak berikon (glyph `▤ = ◷ ▦` yang nyaris tak terbaca di OLED). Sekarang tampil sebagai **teks monospace 9sp** dipisah garis tipis: `Catatan · Kalk · Timer · Semua`.
- Daftar folder sendiri tetap memakai label teks (`label = folder.name`), tidak pernah diubah menjadi ikon.

## Progres Terbaru (Mode Fokus, Poles Tipografi)
- **`FOKUS 30 MENIT`:** aksi pintasan baru + baris `Fokus Sekarang` di Pengaturan. Selama fokus: Jeda Sadar naik ke 15 detik, dot notifikasi & titik grill dimatikan, dan beranda menampilkan `● FOKUS 24 mnt · AKHIRI`.
- **Jadwal Fokus Malam 22:00–06:00:** toggle di grup Fokus; otomatis menyalakan Mode Malam saat masuk jendela.
- **Bagikan Diagnostik:** halaman Diagnostik kini punya tombol untuk membagikan seluruh status sistem sebagai teks.
- **Poles tipografi:** jam 38sp (`-1.6sp`), baris daftar 12dp, garis pemisah lebih halus (`#141414`), letter-spacing pada label kecil & navigasi bawah.

## Progres Terbaru (Impor JSON, Voice+, Wizard Izin, Level Blokir, Diagnostik)
- **Pulihkan dari JSON:** `Pengaturan → Perizinan Sistem → Pulihkan dari JSON` — tempel teks atau pilih file (`ACTION_OPEN_DOCUMENT`), lalu seluruh konfigurasi (catatan, folder, pintasan, label, hidden, app terjeda, preferensi) dipulihkan dan disimpan ke DataStore.
- **Perintah suara lebih luas:** `buka <app>`, `cari <kata>`, `volume <0-100>`, `kunci`, `senter`, `mode malam` (selain catat/timer/catatan/kalkulator/beranda).
- **Wizard izin sekali jalan:** layar `SIAPKAN LIGHTOS` saat pertama dibuka (Launcher Default, Aksesibilitas, Admin, Notifikasi, Usage Access, Kalender, Mikrofon, Baterai XOS) + bisa dibuka ulang lewat `Panduan Izin`.
- **Level App Terjeda:** tiap aplikasi kini 3 tingkat — `BEBAS → JEDA → BLOKIR`. Aplikasi BLOKIR menampilkan layar blokir dengan opsi "Buka (jeda)".
- **Diagnostik:** halaman baru berisi status semua subsistem (launcher default, A11y service hidup, admin, notifikasi masuk, usage, screen time, kalender, agenda, mikrofon, speech engine, keyboard, baterai XOS).

## Progres Terbaru (Kalender, Voice AI, Pengaturan fungsional)
- **Fokus Hari Ini dari Kalender:** `readNextCalendarEvent()` (`CalendarContract.Instances`, izin `READ_CALENDAR` runtime). Tanpa izin → "Kalender belum diizinkan".
- **AI Voice nyata:** `VoiceInput.kt` (`SpeechRecognizer`, `id-ID`, partial results) memakai pola tahan-untuk-bicara; hasil ucapan langsung dijalankan lewat `runAiCommand` (catat / timer / catatan / kalkulator / beranda).
- **Dot notifikasi per aplikasi** di dalam folder + toggle `Dot Notifikasi`.
- **Titik grill menyala** halus saat ada notifikasi aktif.
- **Jeda Sadar bisa diatur:** 3/5/10 detik (normal) dan 5/10/15 detik (mode malam), disimpan di DataStore.
- **Launcher default:** baris `Jadikan Launcher Default` memakai `RoleManager.ROLE_HOME` (Android 10+) atau halaman Beranda sistem, dengan status SUDAH/Belum.
- **Semua baris Pengaturan kini berfungsi:** tinggi grill (siklus 140/155/165/180dp), urutan daftar (Manual/A–Z), mode malam otomatis 22:00–06:00, dot notifikasi, durasi jeda, editor `App Terjeda`, status tiap izin, dan `Cadangkan (JSON)` yang membagikan seluruh konfigurasi sebagai teks JSON.

## Progres Terbaru (Tahap A + B + C + Notifikasi/Screen Time)
- **Dot notifikasi nyata:** `LightNotifService` (`NotificationListenerService`) → `NotifBus` (Compose state). Dot folder muncul hanya bila ada notifikasi aktif milik aplikasi di folder itu.
- **Screen time nyata:** `DeviceStats.kt` (`UsageStatsManager`, total `totalTimeInForeground` hari ini) menggantikan `1j 20m` statis; diperbarui tiap menit, tampil `—` bila izin Usage Access belum ada.
- **Aksi pintasan baru:** `Jeda Sadar` dan `Senter` (total 6 aksi).
- **Jumlah slot pintasan:** 3 / 4 / 5, diatur di `Pengaturan → Gestur & Tata Letak → Jumlah Pintasan`.
- **Drag & drop deterministik:** garis indikator putih menunjukkan posisi tujuan saat menyeret, getar tiap perubahan slot, dan folder mendarat tepat di garis tersebut.

## Progres Terbaru (Tahap A + B + C — Homescreen)
- **Keystore tetap:** `android/keystore/lightos.jks` (dibuat sekali oleh workflow, di-commit otomatis) + `android/keystore.properties`. Sejak build ini, update APK berikutnya **tidak perlu uninstall** (sekali uninstall hanya untuk build ini).
- **Pintasan 4 slot:** di bawah daftar folder. Ketuk = jalankan, tahan = atur. Sumber: Aksi (Kunci, Semua Aplikasi, Mode Malam, Pengaturan), Bawaan LightOS, Folder, atau aplikasi terpasang. Disimpan sebagai `shortcuts_v1`.
- **Drag & drop folder:** tahan & seret di Mode Tata Letak (panah ↑ ↓ tetap ada).
- **Undo hapus folder:** banner `URUNGKAN` 5 detik.
- **Zona geser diperluas:** seluruh daftar folder bisa di-*overscroll* ke atas (nested scroll) untuk membuka Semua Aplikasi.

- **Gestur beranda:** ketuk 2× jam → kunci perangkat (Aksesibilitas `GLOBAL_ACTION_LOCK_SCREEN` → cadangan Device Admin `lockNow()`), geser ke atas pada jam/Fokus → Semua Aplikasi.
- **Mode Tata Letak:** tahan `⚙` di bawah knob atau buka `Pengaturan → Gestur & Tata Letak` → urutkan folder (`↑`/`↓`), tambah folder, ubah nama (maks 14 huruf), pilih glyph, pilih isi folder (Bawaan LightOS + aplikasi terpasang), hapus folder.
- **Folder dinamis:** `HomeLayout.kt` (token `tool:*` / `sys:*` / `pkg:*`, JSON `folders_layout_v2` di DataStore) menggantikan daftar folder hardcode.
- **Grup Pengaturan baru:** `Gestur & Tata Letak` (toggle gestur, status Aksesibilitas & Admin, pintasan editor).
- **Preview HTML disamakan:** geser ke atas, ketuk 2× jam (overlay TERKUNCI), tekan lama `⚙` → Mode Tata Letak.

## Status Saat Ini
- **Preview interaktif:** Selesai (`preview/index.html`).
- **Spesifikasi desain final:** Tersimpan (`DESIGN_SPEC.md`).
- **Proyek Android Fase 1 (Kotlin + Jetpack Compose):** Struktur & UI utama selesai (`android/`).
- **Build otomatis GitHub Actions:** Siap (`.github/workflows/build-apk.yml`).

## Ringkasan File Penting
- `preview/index.html` — Live preview interaktif LightOS untuk Infinix GT 30 Pro.
- `DESIGN_SPEC.md` — Seluruh keputusan UI/UX, interaksi knob, grill atas, AI dock, & roadmap.
- `android/app/src/main/java/id/lightos/launcher/MainActivity.kt` — Implementasi Compose Fase 1.
- `android/app/src/main/java/id/lightos/launcher/HomeLayout.kt` — Model folder dinamis + encode/decode JSON.
- `android/app/src/main/java/id/lightos/launcher/LockHelper.kt` — Device Admin + Service Aksesibilitas untuk kunci layar.
- `android/app/src/main/AndroidManifest.xml` — Konfigurasi Home Launcher & perizinan sistem.
- `.github/workflows/build-apk.yml` — Workflow GitHub Actions untuk menghasilkan APK debug.

## Langkah Selanjutnya (Backlog)
0. **Homescreen lanjutan:**
   - Dot notifikasi folder nyata (`NotificationListenerService`) & screen time nyata (`UsageStatsManager`).
   - Aksi pintasan `Jeda Sadar` langsung dan `Senter`.
   - Pilihan jumlah slot pintasan (3/4/5).
1. **Fase 1 Lanjutan:**
   - Hubungkan `SpeechRecognizer` asli Bahasa Indonesia untuk tombol *Tahan untuk Bicara*.
   - Simpan folder, catatan, aplikasi tersembunyi, & pengaturan dengan `DataStore`.
   - Tambahkan dukungan izin runtime (WRITE_SETTINGS, DND, Usage Access, Notification Listener, Baterai XOS).
   - Eksperimen *Freeform Window* (`ActivityOptions.setLaunchBounds` + Shizuku) agar aplikasi pihak ketiga terbuka seukuran area utama homescreen.
   - Ekspor/Impor cadangan pengaturan (JSON).
2. **Fase 2:** LightOS Keyboard minimalis (`InputMethodService`).
3. **Fase 3:** Default Dialer & SMS + Kalender/Musik lokal.

## Cara Build APK via GitHub Actions
1. Commit & push perubahan ke GitHub.
2. Buka tab **Actions** di repository GitHub `thiscistco/LightOS`.
3. Pilih workflow **Build LightOS APK** → jalankan otomatis (atau klik *Run workflow*).
4. Unduh APK dari **Releases** (`LightOS-v0.1.0-release.apk`) lalu pasang di Infinix GT 30 Pro.

> Catatan keystore: workflow saat ini memakai `debug.keystore` baru di setiap runner, sehingga Android menganggap setiap build sebagai aplikasi berbeda (harus uninstall dulu). Agar update bisa langsung menimpa, tambahkan keystore tetap via secret `KEYSTORE_BASE64`.
