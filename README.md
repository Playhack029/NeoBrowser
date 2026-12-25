# NeoBrowser Android v4

Peramban Android berbasis Kotlin + WebView dengan fitur lengkap dan GitHub Actions untuk build APK otomatis.

## Baru di v4
- **Tombol X di bilah pencarian:** Hapus URL secara instan (muncul otomatis saat ada teks).
- **Halaman Download Modern (`DownloadsActivity`):** Info pemakaian penyimpanan, filter kategori (Semua, Video, Audio, Gambar, Lainnya), pencarian file, pengelompokan tanggal, dan buka/bagikan/hapus file langsung via `FileProvider`.
- **Optimasi Video:** `hardwareAccelerated="true"`, `mediaPlaybackRequiresUserGesture = false`, dan `LAYER_TYPE_HARDWARE`.
- **Fullscreen Video:** Dukungan `onShowCustomView` dan `onHideCustomView`.
