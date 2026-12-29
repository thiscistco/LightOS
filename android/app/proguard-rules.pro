# LightOS — aturan R8.
# Tujuan: buang kode/resource yang tidak dipakai (mis. bagian Compose/Material yang tak pernah
# dirender) tanpa mengorbankan kelas yang dipanggil Android lewat nama.

# Semua kelas LightOS sendiri dipertahankan: kodenya kecil (±300 KB dex) dan banyak
# komponennya dipanggil Android lewat nama (MainActivity, keyboard, listener notifikasi,
# aksesibilitas, admin perangkat, ComponentName). Yang dipangkas adalah pustaka.
-keep class id.lightos.launcher.** { *; }

# Parcelable / anotasi / metadata yang dibaca framework atau pustaka.
-keepclassmembers class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class kotlin.Metadata { *; }

# DataStore menulis/membaca lewat PreferencesSerializer (bukan refleksi bebas), tapi
# pastikan kelas serializer tetap utuh.
-keep class androidx.datastore.** { *; }
-dontwarn androidx.datastore.**

# Compose memakai kelas internal dari runtime-nya sendiri; jangan dipangkas.
-keep class androidx.compose.runtime.** { *; }
-dontwarn androidx.compose.**
