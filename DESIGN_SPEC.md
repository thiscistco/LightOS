# LightOS Design Specification (Infinix GT 30 Pro)

Ringkasan keputusan desain dari diskusi dan live preview (`preview/index.html`) sebagai acuan pembangunan aplikasi Android (**Kotlin + Jetpack Compose**).

## 1. Perangkat & Estetika
- **Target perangkat:** Infinix GT 30 Pro (AMOLED, XOS).
- **Tema:** Monokrom OLED matte (`#000000` pure black background, teks putih `#F5F5F3`, abu-abu sekunder `#9A9A98` / `#4F4F4D`), tanpa ikon warna-warni, tanpa badge merah.
- **Bahasa:** Bahasa Indonesia.
- **Orientasi ergonomi:** *One-hand operation* (semua elemen yang diketuk berada di zona tengah–bawah).

## 2. Tata Letak 3 Zona (Atas → Tengah → Bawah)

### A. Atas — Grill Speaker ala Light Phone 3
- Mengisi area atas yang sulit dijangkau jempol.
- Garis *earpiece* tipis (opsional).
- **2 bar tipis di atas grill (tanpa label teks):**
  1. Bar baterai (`0–100%`).
  2. Bar waktu harian yang telah berlalu (default `00:00–24:00`, opsi jam bangun–tidur di Android).
- Pola titik (*perforated dot matrix*) monokrom.
- **Gestur tersembunyi (tanpa label teks):**
  - *Double tap* → Kembali ke Beranda.
  - *Long press* → Senter (Torch).

### B. Tengah — Area Aktif + Knob Scroll Sisi Kiri
- **Strip Knob (rata bawah untuk jempol):**
  - Atas: Ikon bulan (**Mode Tidur / Malam**) — meredupkan layar & menaikkan Jeda Sadar dari 5 detik → 10 detik.
  - Tengah: Garis *scroll track* vertikal tipis.
  - Bawah: Roda knob bergerigi (*knurled*) + 3 ikon mode (`Nav` · `Vol` · `Cahaya`) + ikon `⚙` **Pengaturan Launcher**.
  - **Menu Pengaturan Terpadu (6 grup):**
    1. *Tampilan & Ergonomi* (tinggi grill, posisi knob, earpiece, bar baterai & hari, jam bangun–tidur, Mode Tidur / Malam).
    2. *Folder & Aplikasi* (kelola folder, sembunyikan aplikasi, urutan daftar, dot notifikasi).
    3. *Fokus & Jeda Sadar* (durasi normal & malam, daftar aplikasi terjeda, batas harian).
    4. *AI, Suara & Bahasa* (bahasa Indonesia, unduh model AI offline, paket suara, penyedia cloud opsional).
    5. *Keyboard & Bawaan* (LightOS Keyboard Fase 2, Dialer/SMS Fase 3, Launcher default Fase 1).
    6. *Perizinan Sistem* (ubah cahaya, volume/DND, akses notifikasi, usage access, mikrofon, senter/kamera, pengecualian baterai XOS, cadangkan/pulihkan JSON).
  - **Interaksi Knob (batas `< 6px` = ketuk, `>= 6px` = putar):**
    - Mode `Nav`: putar untuk menggulir daftar folder/aplikasi.
    - Mode `Vol`: putar untuk atur volume; **ketuk** untuk berganti **Aktif → Getar → Hening**.
    - Mode `Cahaya`: putar untuk atur kecerahan manual (otomatis mematikan mode Auto); **ketuk** untuk toggle **Auto**.
  - **HUD Vertikal:** Bar vertikal setinggi roda knob tepat di sebelah kanan knob (tanpa popup horizontal).
  - Opsi memindah posisi knob ke kanan di Pengaturan.
- **Layar Konten:**
  - Baris status: **Jam besar** + **tanggal & baterai/screen time ringkas** (sejajar *center* vertikal terhadap jam).
  - 1 baris teks tipis **Fokus Hari Ini** di bawah jam.
  - **Pintasan Berupa Folder Saja** (tanpa ikon warna-warni), dengan **dot putih kecil** untuk folder yang punya notifikasi masuk.
  - Daftar *All Apps* + pencarian cepat, tidak bisa digeser kiri-kanan (*horizontal overflow locked*).
  - **Anti-Distraction:** *Sembunyikan Aplikasi*, *Jeda Sadar* (5 detik normal / 10 detik Mode Tidur).
  - **Tools Bawaan (tetap menampilkan grill atas, knob kiri, dan bar AI bawah):** Catatan, Kalkulator, Timer, Pengaturan.

### C. Bawah — AI Voice & Kotak Percakapan Ringkas
- **Tanpa label `Light AI:` dan tanpa chip.**
- Kotak percakapan ringkas (*scroll* 2–3 baris) untuk riwayat perintah & balasan.
- Gelombang suara (*waveform*) monokrom halus saat mendengarkan.
- Tombol utama **Tahan untuk Bicara** + ikon papan ketik kecil di sampingnya untuk input teks 1 baris.

## 3. Roadmap Implementasi Android
- **Fase 1:** Launcher Kotlin + Jetpack Compose (Home folder, All Apps, Anti-Distraction, Grill atas, Knob kiri + HUD vertikal, AI Voice/Command bar, Catatan/Kalkulator/Timer).
- **Fase 2:** Keyboard minimalis (IME `InputMethodService`).
- **Fase 3:** Default Dialer & SMS + Kalender/Musik lokal.
