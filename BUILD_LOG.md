# LightOS — Log & Langkah Pembuatan

## Progres Terbaru (Tahap A + B — Homescreen)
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
   - Seret-lepas (drag & drop) folder di Mode Tata Letak, bukan hanya `↑`/`↓`.
   - `URUNGKAN` (undo 5 detik) setelah menghapus folder.
   - Pintasan yang bisa dipilih (4 slot: Bawaan LightOS / aplikasi / aksi / folder).
   - Dot notifikasi folder nyata (`NotificationListenerService`) & screen time nyata (`UsageStatsManager`).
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
