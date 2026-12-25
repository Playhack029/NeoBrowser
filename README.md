# NeoBrowser Android v2

Proyek peramban (browser) Android berbasis Kotlin + WebView yang sudah dilengkapi dengan fitur umum browser modern, fitur developer, dan GitHub Actions untuk build `.apk` otomatis.

## Fitur Lengkap (v2)
- **Multi-Tab & Mode Incognito:** Tambah, pindah, dan tutup tab lewat tombol angka tab di bilah alamat.
- **Download Manager Bawaan:** Unduh file langsung ke folder `Download` HP dengan notifikasi sistem + riwayat unduhan.
- **Bookmark:** Simpan dan buka kembali halaman favorit.
- **Cari di Halaman (Find in Page):** Temukan teks tertentu di halaman web.
- **DevTools (Eruda):** Lihat/edit HTML, CSS, Console, Network langsung dari layar HP.
- **Mode Edit Halaman (`designMode`) & JS Console Dialog.**
- **AdBlock Bawaan, Mode Desktop, Mode Gelap Web (Force Dark).**
- **Game Dino Offline** lengkap dengan tombol Mode Kebal.
- **Hapus Cache, History & Cookies.**

## Cara Upload dari Termux ke GitHub & Build APK
```bash
pkg install unzip git -y
unzip NeoBrowser-Android-v2.zip
cd NeoBrowser-Android
git init
git add .
git commit -m "NeoBrowser v2 with tabs and downloads"
git branch -M main
git remote add origin https://github.com/USERNAME/NAMA_REPO.git
git push -u origin main
```
