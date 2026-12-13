# GeoCam TM-3

Kamera Android yang mencetak waktu, tanggal, alamat, dan koordinat **TM-3** (BPN) langsung di foto.

- Tanpa login, tanpa iklan, **tanpa izin internet**.
- **Langsung jepret** saat aplikasi dibuka; akurasi GPS dioptimalkan otomatis di belakang layar lewat *inverse-variance weighted averaging* + penolakan lonjakan *multipath*.
- Zona TM-3 (46.2–54.1) dipilih otomatis dari GPS; akurasi konversi diuji terhadap PROJ (< 1 mm).
- Pilihan format koordinat: **TM-3 + WGS 84**, **TM-3 saja**, atau **WGS 84 saja** (bisa diganti cepat langsung dari HUD).
- **QR Code Google Maps** offline: dicetak langsung di foto (opsional) dan bisa ditampilkan sebagai modal QR live dari layar kamera untuk langsung di-scan ke Google Maps.
- Kontrol lapangan: **Tombol Volume sebagai shutter fisik**, **Flash / Senter**, **Pinch-to-Zoom & preset 1×/2×**, **Tap-to-Focus**, **Quick Note +1 otomatis**, **Elevasi MSL/WGS84**, **Kompas Azimuth**, serta **Export Log Survei (CSV & GeoJSON)**.
- Foto tersimpan di `DCIM/GeoCam` lengkap dengan EXIF kamera asli, EXIF GPS, elevasi, arah kompas, dan ringkasan TM-3.
- Kotlin + Jetpack Compose + CameraX. Android 8.0 ke atas.

## Contoh stamp

```
Sen, 26 Okt 2026  19:18:42 WIB   [QR Code]
TM-3 Zona 48.2                    Google
X (E): 236.205,15 m                Maps
Y (N): 817.191,18 m
Lat/Long: -6.175392, 106.827153
Elev: 14,5 mdpl  ·  Arah: 045° TL
Gambir, Jakarta Pusat
Catatan: BT-01
```

## Build APK

### Cara 1: GitHub Actions (tanpa install apa pun)

1. Upload folder ini ke repo GitHub baru.
2. Buka tab **Actions** → workflow **Build APK** berjalan otomatis.
3. Unduh `GeoCam-TM3-apk` dari hasil run (berisi APK + checksum SHA-256).
4. Untuk rilis publik: buat tag `v1.0.0` → APK otomatis terlampir di **Releases**.

### Cara 2: Komputer sendiri

Butuh JDK 17 dan Android SDK (cara termudah: install Android Studio).

```
./gradlew testReleaseUnitTest assembleRelease
```

APK: `app/build/outputs/apk/release/app-release.apk`

## Kunci rilis (wajib sebelum dibagikan ke publik)

Tanpa kunci rilis, APK ditandatangani kunci debug: bisa diinstal, tapi update berikutnya akan ditolak HP.

```
keytool -genkeypair -v -keystore release.jks -alias geocam -keyalg RSA -keysize 4096 -validity 10000
```

- Lokal: buat `keystore.properties` di root proyek:
  ```
  storeFile=release.jks
  storePassword=...
  keyAlias=geocam
  keyPassword=...
  ```
- GitHub: tambahkan secrets `KEYSTORE_BASE64` (`base64 -w0 release.jks`), `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

Simpan `release.jks` dan passwordnya di tempat aman. Hilang = tidak bisa merilis update.

## Instal di HP

1. Kirim file APK ke HP.
2. Buka APK, izinkan "Instal aplikasi tidak dikenal" bila diminta.
3. Sejak 30 Sep 2026, HP Android di Indonesia hanya menerima APK dari developer terdaftar.
   Daftarkan akun di Android Developer Console (akun penuh USD 25, atau distribusi terbatas gratis untuk ≤ 20 HP),
   lalu daftarkan nama paket `id.geocam.tm3` (ganti dulu jika perlu, di `app/build.gradle.kts`).

## Struktur

| File | Isi |
| --- | --- |
| `geo/Tm3.kt` | Konversi WGS84 → TM-3 (deret Krüger orde 6) |
| `location/LocationFilter.kt` | Filter GPS *inverse-variance* & penolakan *multipath* |
| `location/LocationTracker.kt` | GPS 500 ms (Fused, fallback GNSS, deteksi status provider) |
| `location/AddressLookup.kt` | Reverse geocoding (API 33+ non-blocking & fallback, dengan timeout) |
| `location/CompassTracker.kt` | Kompas azimuth terkompensasi portrait/landscape |
| `stamp/Format.kt` | Formatter angka, koordinat, elevasi MSL, catatan `+1`, dan waktu |
| `stamp/QrCode.kt` | Generator QR Code Google Maps 100% offline (ZXing) |
| `stamp/StampText.kt` | Penyusun baris stamp & deskripsi EXIF |
| `stamp/StampRenderer.kt` | Menggambar panel stamp + QR Code di foto |
| `stamp/PhotoSaver.kt` | Rotasi, preservasi EXIF kamera + GPS/arah, simpan ke galeri |
| `stamp/SurveyLog.kt` | Log survei offline & ekspor CSV / GeoJSON ke `Downloads/GeoCam` |
| `ui/CameraScreen.kt` | Layar kamera, ViewPort WYSIWYG, shutter volume, & capture |
| `ui/CameraComponents.kt` | Top bar, bottom coordinate strip, zoom, & instant shutter |
| `ui/CameraDialogs.kt` | Quick Note `+1` & Modal QR Lokasi Google Maps |
| `ui/SettingsDialog.kt` | Pengaturan format, resolusi, QR, & ekspor log survei |
