# Panduan Tes Damz IFP Studio v0.3.0-alpha02

## APK yang dipasang

1. Buka tab **Actions** repository dan pilih workflow run paling baru yang berstatus **success**.
2. Unduh artifact **Damz-IFP-Studio-v0.3.0-alpha02-debug**.
3. Ekstrak ZIP, lalu pasang file `app-debug.apk`.
4. Artifact `release-unsigned` bukan APK yang direkomendasikan untuk dipasang; file tersebut belum ditandatangani untuk distribusi.

Paket debug memakai application ID `net.damz.ifpstudio.debug`. Apabila Android menolak pembaruan karena konflik tanda tangan dari build CI sebelumnya, hapus instalasi debug lama terlebih dahulu lalu pasang APK baru. Simpan project JSON dan file IFP di lokasi penyimpanan pengguna agar mudah dicadangkan.

## Skenario smoke test

### 1. Buka aplikasi dan buat project

- Pastikan aplikasi terbuka tanpa crash.
- Pilih **BUAT PROJECT ANIMASI**.
- Gunakan nama `smoke_test`, 30 frame, dan 30 FPS.
- Pastikan halaman draft, preview rig, timeline, dan editor rotasi muncul.

### 2. Buat dan edit keyframe

- Buat keyframe bone `Root` pada frame 0 dengan rotasi 0/0/0.
- Centang translasi track dan masukkan posisi 0/0/0.
- Pindah ke frame 10, ubah rotasi Z menjadi 45 derajat dan posisi X menjadi 1.
- Tekan **TAMBAH KEYFRAME**.
- Ubah nilai pada keyframe yang sama lalu tekan **UPDATE KEYFRAME**.
- Putar preview dan pastikan timeline bergerak serta pose berubah.

### 3. Coba operasi pose dan riwayat

- Tambahkan keyframe untuk bone lain pada frame 10.
- Pilih keyframe pada frame sumber, lalu coba **DUPLIKASI SELURUH POSE KE FRAME** ke frame kosong.
- Pindahkan playhead ke frame sumber, isi frame tujuan di kotak frame, lalu tekan **PINDAHKAN SELURUH POSE KE FRAME** dan konfirmasi.
- Pilih frame berisi beberapa bone lalu coba **HAPUS SEMUA KEYFRAME DI FRAME INI**.
- Uji **UNDO** dan **REDO** setelah setiap operasi.
- Ulangi duplikasi atau pemindahan ke frame yang sudah memiliki keyframe bone yang sama. Aplikasi seharusnya menolak konflik tanpa mengubah pose.

### 4. Simpan dan buka project

- Tekan **SIMPAN PROJECT (.JSON)** dan simpan file.
- Tutup project, lalu buka kembali melalui **BUKA PROJECT (.JSON)**.
- Pastikan nama project, jumlah keyframe, nilai rotasi, dan status translasi tetap benar.

### 5. Export dan inspeksi ulang

- Tekan **EXPORT ANP3 IFP (EKSPERIMENTAL)** dan simpan file dengan nama baru.
- Impor kembali file tersebut lewat **IMPORT FILE IFP**.
- Periksa jumlah animasi, nama bone, jenis frame, jumlah keyframe, serta sampel translasi/rotasi.
- Jangan menimpa file IFP asli; gunakan nama file baru.

### 6. Cek file asli dan format yang belum didukung

- Impor file ANP3 yang sudah dimiliki dan gunakan **EXPORT SALINAN IFP ASLI** untuk membuat salinan.
- Jika file ber-signature ANPK, aplikasi seharusnya menampilkan pemberitahuan bahwa pembacaan ANPK legacy belum didukung. Ini bukan bukti bahwa file rusak.

## Batasan alpha yang perlu diingat

- Reader saat ini mendukung ANP3; ANPK legacy belum didukung.
- Export menghasilkan satu animation block ANP3 per file dengan track terkompresi. Kompatibilitas runtime GTA SA Android belum dikonfirmasi melalui tes perangkat/game.
- Preview 3D adalah rig humanoid referensi, bukan model DFF atau skeleton GTA SA yang diimpor.
- Nama bone harus cocok dengan skeleton DFF tujuan. Pemetaan hierarki dan deformasi skin DFF belum tersedia.
- Build CI yang lulus membuktikan unit test dan proses kompilasi, bukan bahwa hasil export sudah pasti berjalan di GTA SA.

## Saat melaporkan bug

Sertakan:
- model perangkat dan versi Android;
- langkah yang dilakukan tepat sebelum masalah;
- apakah masalah terjadi saat import, edit, save, export, atau membuka aplikasi;
- file contoh yang aman dibagikan (hapus data pribadi bila ada);
- screenshot pesan error atau log crash bila tersedia.

Simpan backup file IFP asli dan jangan uji export pertama langsung pada instalasi GTA SA utama.
