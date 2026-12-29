# LightOS

Launcher Android minimalis untuk layar kecil: hitam pekat, aksen putih, tipografi monospace, tanpa ikon.

Versi: `0.3.0` — rilis stabil `v0.2.0`, build harian `v0.3.0-<n>` · APK ±7 MB (R8 + mesin AI arm64)
Unduh APK: https://github.com/thiscistco/LightOS/releases

## Yang sudah ada

**Beranda**
- Jam, tanggal, baterai + screen time, satu baris agenda kalender, ringkasan notifikasi.
- Daftar folder menempel bawah; roda knob untuk navigasi, volume, cahaya.
- Gestur: ketuk 2x = kunci, geser atas = semua aplikasi, geser bawah = panel cepat.
- Mode Satu Tangan: jam pindah ke atas bar bawah, knob dipaksa bawah, label 13sp.

**Pengaturan**
- Pilih langsung dari daftar opsi (tanpa menekan berulang): grill, posisi knob, jam, jarak baris, folder/layar, jeda jeda sadar.
- Tab DESAIN / FUNGSI, pencarian universal (pengaturan, alat, aplikasi, folder, aksi, isi catatan, isi SMS), saran cepat, kata cari terakhir.
- Profil tampilan: Siang / Malam / Fokus + profil buatan sendiri, jadwal 06:00–18:00, pemicu Wi-Fi, ekspor-impor profil, batalkan perubahan 10 detik.

**Fungsional harian**
- Catatan, kalkulator, timer, telepon (ACTION_DIAL), pesan (kotak masuk SMS + jumlah belum dibaca).
- Notifikasi ringkas: satu baris per app, tekan lama untuk menghapus.
- Layar Tidur: jam besar + pengingat 5/15/30/60 menit.
- Alarm: jam + menit, ulangi harian, tindihan saat berbunyi dengan tunda 5/10/15 menit, sisa waktu ke alarm berikutnya.

**Ketenangan & kendali (Fase 4)**
- Batas pemakaian harian per aplikasi (15/30/60/120 menit) dengan peringatan sekali sehari.
- Jam tenang per aplikasi (09–17, 17–21, 21–06) yang memblokir sementara.
- Jangan Ganggu otomatis 22:00–06:00 yang berhenti saat alarm berbunyi.
- Laporan 7 hari (per hari + total + rata-rata), layar Pemakaian hari ini, audit izin + ukuran APK.
- Cadangan otomatis mingguan ke penyimpanan aplikasi, plus cadangan/pulihkan JSON manual.

## Struktur kode

- `android/app/src/main/java/id/lightos/launcher/MainActivity.kt` — seluruh UI Compose; layar dipisah ke empat lambda (`contentSimple`, `contentEditor`, `contentSettings`, `contentSystem`) agar tetap di bawah batas 64 KB per method.
- `LightOsStore.kt` — DataStore (semua preferensi), `LightOsProfiles.kt` — profil tampilan + pembaca SMS, `DeviceStats.kt` — screen time, pemakaian harian/mingguan, ukuran APK, `HomeLayout.kt` — folder, pintasan, token bawaan, `LightNotifService.kt` — notifikasi ringkas, `LightOsWifi.kt` — pemicu SSID.
- `preview/index.html` — prototipe interaktif yang mencerminkan semua perilaku di atas.
- `BUILD_LOG.md` — catatan tiap gelombang, `DESIGN_SPEC.md` — arah desain.

## Rencana

- Fase 4 selesai (gelombang 1–3). Ditutup pada build `v0.2.0-<n>`.
- `0.2.1`: urutan Semua Aplikasi (tahan & seret) + R8 mengecilkan APK 20,3 MB → 4,3 MB.
- `0.3.0`: mesin AI luring (llama.cpp, arm64) + model GGUF yang bisa diunduh dari Pengaturan → AI.
- Fase 5 berjalan: ukuran APK sudah dipangkas 43 MB → 20 MB (ikon vektor dilepas, diganti label teks), izin dirapikan, dan `v0.2.0` ditandai stabil. Sisa: uji semua layar baru di perangkat (laporan, audit, jam tenang, batas, alarm) sebelum menambah fitur lagi.
- Rilis stabil dibuat dengan menulis `[stable]` di pesan commit — workflow lalu membuat tag `v0.2.0` berisi APK terbaru.
