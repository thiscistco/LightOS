# LightOS — Log & Langkah Pembuatan

## Status Saat Ini
- **Preview interaktif:** Selesai (`preview/index.html`).
- **Spesifikasi desain final:** Tersimpan (`DESIGN_SPEC.md`).
- **Proyek Android Fase 1 (Kotlin + Jetpack Compose):** Struktur & UI utama selesai (`android/`).
- **Build otomatis GitHub Actions:** Siap (`.github/workflows/build-apk.yml`).

## Ringkasan File Penting
- `preview/index.html` — Live preview interaktif LightOS untuk Infinix GT 30 Pro.
- `DESIGN_SPEC.md` — Seluruh keputusan UI/UX, interaksi knob, grill atas, AI dock, & roadmap.
- `android/app/src/main/java/id/lightos/launcher/MainActivity.kt` — Implementasi Compose Fase 1.
- `android/app/src/main/AndroidManifest.xml` — Konfigurasi Home Launcher & perizinan sistem.
- `.github/workflows/build-apk.yml` — Workflow GitHub Actions untuk menghasilkan APK debug.

## Langkah Selanjutnya (Backlog)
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
4. Setelah selesai, unduh artifact **`LightOS-debug-apk`** (`app-debug.apk`) lalu pasang di Infinix GT 30 Pro.
