# Dokumentasi Fitur & Arsitektur Web POS

## 1. Ringkasan Halaman Aplikasi
- Total Halaman: 8 Halaman/Screen (Fragment)
- Daftar Halaman:
  1. **Kasir (POS)** - `PosFragment`
  2. **Daftar Produk** - `ProductListFragment`
  3. **Tambah / Edit Produk** - `ProductFragment`
  4. **Riwayat Transaksi** - `HistoryFragment`
  5. **Laporan Keuangan & Penjualan** - `ReportFragment`
  6. **Manajemen Kas & Operational** - `KasFragment`
  7. **Rincian Pengeluaran** - `ExpenseDetailFragment`
  8. **Rincian Omset Transaksi** - `TransactionDetailFragment`

---

## 2. Detail Spesifikasi Halaman & Fitur

### Halaman: Kasir (POS)
- **Tujuan Halaman:** Sebagai modul Point of Sale (POS) utama untuk pencatatan transaksi penjualan helm dan aksesoris secara cepat, mendukung berbagai metode pembayaran (Cash, QRIS, Mix, DP/Uang Muka), serta cetak/bagikan struk belanja.
- **Elemen UI & Fitur:**
  - **Pencarian & Filter Produk:** Autocomplete search bar berdasarkan brand/model/varian helm.
  - **Grid / List Produk POS:** Menampilkan gambar, nama produk, warna, ukuran, stok, dan harga.
  - **Keranjang Belanja (Cart):** List barang yang dipilih, kontrol tambah/kurang kuantitas, hapus item, serta input diskon per item / diskon total.
  - **Panel Ringkasan Pembayaran:**
    - Total belanja (Subtotal, Diskon, Total Akhir).
    - Opsi Metode Pembayaran: **Cash**, **QRIS**, **Mix (Cash + QRIS)**, dan **DP / Belum Lunas (Penyimpanan Uang Muka)**.
    - Input Nominal Tunai (Cash) & kalkulasi Kembalian otomatis.
    - Input Nama Kasir & Catatan Transaksi.
  - **Modal Struk & Cetak:** Dialog preview struk dengan opsi cetak ke Printer Bluetooth Thermal (ESC/POS) atau simpan/bagikan gambar/PDF struk.
- **Alur Data & Interaksi (Data Flow):**
  - **Input Pengguna:** Pengguna memilih/mencari produk, mengubah kuantitas/diskon, memilih metode pembayaran, memasukkan jumlah uang tunai/DP, dan menekan tombol *Proses Transaksi*.
  - **State Management:** Menggunakan `MainViewModel` untuk mengelola `cartItems`, `totalAmount`, `paymentMethod`, `cashAmount`, `qrisAmount`, `dpAmount`, dan `isPaidOff`.
  - **Penarikan & Penyimpanan Data:**
    - Memanggil `HelmRepository.saveTransaction()` untuk menyimpan `TransactionHeader` dan `TransactionItem` ke Room Database lokal.
    - Memanggil `FirebaseRepository.saveTransaction()` untuk sinkronisasi transaksi ke Google Cloud Firestore.
    - Mengurangi stok varian via `HelmRepository.updateProductVariant()` & `FirebaseRepository.updateProductVariant()`.
  - **Navigasi:** Pengguna tetap di halaman Kasir setelah transaksi selesai (keranjang di-reset) atau dapat berpindah via Bottom Navigation.

---

### Halaman: Daftar Produk
- **Tujuan Halaman:** Mengelola katalog master produk dan varian (stok, harga jual, harga modal/HPP, warna, ukuran), serta menyediakan fitur sinkronisasi/migrasi data antara database lokal (Room) dan Firebase.
- **Elemen UI & Fitur:**
  - **Pencarian & Filtering:** Input pencarian (search bar) nama produk, filter dropdown berdasarkan Brand, serta filter ketersediaan stok (Semua / Stok Habis / Stok Sedang).
  - **List Master Produk & Varian:** RecyclerView bertingkat yang menampilkan kelompok Master Helm (Brand & Model Name) beserta daftar variannya (Warna, Size, Stok, Harga Jual, Harga Modal).
  - **Aksi Produk:**
    - Tombol *Tambah Master Produk Baru* (Navigasi ke `ProductFragment`).
    - Tombol *Tambah Varian* pada kartu master produk.
    - Tombol *Edit Master / Edit Varian*.
    - Tombol *Hapus Master / Hapus Varian* (dilengkapi konfirmasi Dialog).
  - **Tombol Migrasi Data:** Fitur sinkronisasi data dari Room DB ke Firebase Firestore atau sebaliknya.
- **Alur Data & Interaksi (Data Flow):**
  - **Input Pengguna:** Ketik pencarian, pilih filter brand, klik tombol Tambah/Edit/Hapus, atau klik tombol Migrasi Firebase.
  - **State Management:** Observer LiveData `allMasters`, `allVariants`, dan state terfilter `filteredMasters`.
  - **Penarikan & Penyimpanan Data:**
    - Mengambil data via `HelmRepository.getAllMasters()` dan `getAllVariants()`.
    - Menghapus data melalui `HelmRepository.deleteProductMaster()` / `deleteProductVariant()` dan dipicu juga ke `FirebaseRepository`.
  - **Navigasi:**
    - Klik *Tambah Produk* / *Edit Produk* -> Navigasi ke `ProductFragment` (`nav_add_product`).

---

### Halaman: Tambah / Edit Produk
- **Tujuan Halaman:** Formulir masukan data untuk menambah Master Produk baru beserta varian-variannya, atau mengedit data master/varian yang sudah ada.
- **Elemen UI & Fitur:**
  - **Form Master Produk:** Input Text AutoComplete / Input Biasa untuk **Brand** (contoh: KYT, NHK, INK) dan **Model Helm** (contoh: NFR, TT Course).
  - **Form Varian Produk:**
    - Input Warna (AutoComplete suggestion dari varian terdahulu).
    - Input Ukuran (S, M, L, XL, XXL).
    - Input Harga Jual (Rp).
    - Input Harga Modal / Cost Price (Rp).
    - Input Jumlah Stok Awal.
  - **Tombol Simpan & Batal:** Melakukan validasi input sebelum menyimpan.
- **Alur Data & Interaksi (Data Flow):**
  - **Input Pengguna:** Pengguna mengisi formulir Brand, Model, Warna, Ukuran, Harga, Modal, Stok, lalu menekan tombol *Simpan*.
  - **State Management:** Form state dikelola di fragment atau dikirim ke `MainViewModel`.
  - **Penarikan & Penyimpanan Data:**
    - Memanggil `HelmRepository.addProductMaster()` / `updateProductMaster()`.
    - Memanggil `HelmRepository.addProductVariant()` / `updateProductVariant()`.
    - Menyinkronkan perubahan secara asynchronous ke Firestore via `FirebaseRepository`.
  - **Navigasi:** Setelah sukses menyimpan, popBackStack kembali ke Halaman Daftar Produk (`nav_product`).

---

### Halaman: Riwayat Transaksi
- **Tujuan Halaman:** Memantau seluruh riwayat transaksi penjualan, memfilter transaksi yang belum lunas (DP), melakukan koreksi/edit harga transaksi, pembatalan/hapus transaksi, retur/tukar barang, serta cetak ulang struk.
- **Elemen UI & Fitur:**
  - **Filter & Pencarian Riwayat:**
    - Filter Rentang Tanggal (Hari ini, 7 hari terakhir, Custom Date Picker).
    - Filter Metode Pembayaran (Semua, Cash, QRIS, DP / Belum Lunas).
    - Input pencarian ID Transaksi / Catatan / Kasir.
  - **Daftar Transaksi (RecyclerView):** Kartu transaksi menampilkan Tanggal/Waktu, ID Transaksi, Metode Pembayaran, Status (Lunas / DP), Total Bayar, dan Nama Kasir.
  - **Dialog Detail & Aksi Transaksi:**
    - Menampilkan rincian barang yang dibeli (Snapshot Nama, Varian, Qty, Harga).
    - Tombol *Pelunasan DP* (Modal pelunasan sisa tagihan via Cash/QRIS).
    - Tombol *Cetak Ulang Struk* (Bluetooth Printer / Share PDF).
    - Tombol *Edit Transaksi / Tukar Barang* (Mengubah item/harga transaksi terpilih).
    - Tombol *Hapus / Batalkan Transaksi* (Mengembalikan stok ke database).
- **Alur Data & Interaksi (Data Flow):**
  - **Input Pengguna:** Memilih filter tanggal/status, mengklik kartu transaksi untuk melihat detail, melakukan pelunasan DP, atau mengedit/menghapus transaksi.
  - **State Management:** LiveData `transactionHistory`, `pendingDpTransactions`.
  - **Penarikan & Penyimpanan Data:**
    - Memanggil `HelmRepository.getTransactionsByDateRange()`, `getTransactionItems()`.
    - Memanggil `HelmRepository.updateDpStatus()`, `deleteTransaction()`, `updateTransactionPrice()` di Room & Firebase.
  - **Navigasi:** Tetap di `HistoryFragment` atau membuka Dialog Modal khusus.

---

### Halaman: Laporan Keuangan & Penjualan
- **Tujuan Halaman:** Menampilkan ringkasan eksekutif performa bisnis toko helm, termasuk total omset (Gross Sales), Total HPP, Laba Bersih (Net Profit), breakdown metode pembayaran, rincian pengeluaran, serta analisis produk terlaris (Top Selling Products).
- **Elemen UI & Fitur:**
  - **Pemilih Periode Laporan:** Filter tanggal cepat (Hari Ini, Bulan Ini, Rentang Kustom).
  - **Kartu Metric Ringkasan Keuangan:**
    - Total Omset / Pendapatan Kotor.
    - Total HPP (Harga Pokok Penjualan).
    - Laba / Profit Bersih (Omset - HPP - Pengeluaran).
    - Rincian Pemasukan Cash vs QRIS.
  - **Daftar Produk Terlaris (Top Selling Products):** Tabel/List yang menampilkan varian produk paling banyak terjual, total qty, total omset, dan total profit per varian.
  - **Navigasi Rincian (Detail Breakdown):**
    - Tombol *Lihat Rincian Omset* -> Membuka `TransactionDetailFragment`.
    - Tombol *Lihat Rincian Pengeluaran* -> Membuka `ExpenseDetailFragment`.
  - **Fitur Ekspor / Purge Data:** Fitur ekspor laporan atau pembersihan riwayat lama.
- **Alur Data & Interaksi (Data Flow):**
  - **Input Pengguna:** Memilih rentang tanggal laporan, menekan kartu rincian omset/pengeluaran.
  - **State Management:** LiveData `reportSummary`, `topProductsList`.
  - **Penarikan & Penyimpanan Data:**
    - Memanggil query kalkulasi agregat dari `HelmRepository.getTopSellingProductsInRange()`, `getTransactionsByDateRange()`, dan `getExpensesByDateRange()`.
  - **Navigasi:** Navigasi ke `ExpenseDetailFragment` (`nav_expense_detail`) atau `TransactionDetailFragment` (`nav_transaction_detail`).

---

### Halaman: Manajemen Kas & Operasional
- **Tujuan Halaman:** Mengelola pencatatan kas masuk & kas keluar operasional toko (misal: bayar listrik, beli perlengkapan toko, modal awal kasir), perhitungan saldo fisik kas (Kas Opname), serta riwayat pengeluaran.
- **Elemen UI & Fitur:**
  - **Kartu Status Kas:**
    - Total Saldo Kas Saat Ini.
    - Pemasukan Kas dari Penjualan Tunai (Cash Sales).
    - Pemasukan Manual / Modal Awal.
    - Total Pengeluaran Kas Operasional.
  - **Tombol Aksi Kas:**
    - Tombol *Tambah Pengeluaran / Pemasukan Manual* (Membuka dialog form biaya/kas).
    - Tombol *Audit / Kas Opname* (Form pencocokan uang fisik di laci kasir).
  - **Daftar Pengeluaran & Pemasukan Operasional:** List transaksi pengeluaran/pemasukan non-penjualan dilengkapi deskripsi, nominal, metode pembayaran (Cash/QRIS), dan tanggal.
- **Alur Data & Interaksi (Data Flow):**
  - **Input Pengguna:** Menambah catatan pengeluaran/pemasukan baru, memasukkan nominal kas fisik saat audit opname, menghapus/mengedit pengeluaran.
  - **State Management:** LiveData `expensesList`, `cashBalance`.
  - **Penarikan & Penyimpanan Data:**
    - Memanggil `HelmRepository.addExpense()`, `deleteExpense()`, `getAllExpenses()`.
    - Menyinkronkan perubahan ke `FirebaseRepository.addExpense()`.
  - **Navigasi:** Tetap di `KasFragment` (`nav_kas`).

---

### Halaman: Rincian Pengeluaran
- **Tujuan Halaman:** Menampilkan daftar mendalam seluruh transaksi pengeluaran (expense) dan pemasukan manual berdasarkan rentang waktu yang dipilih dari Halaman Laporan.
- **Elemen UI & Fitur:**
  - **Header Periode:** Keterangan rentang tanggal yang dipantau.
  - **Daftar Pengeluaran (RecyclerView):** Deskripsi pengeluaran, nominal, kategori (Biaya/Pemasukan), metode pembayaran, dan tanggal jam.
  - **Opsi Edit & Hapus Item Pengeluaran.**
- **Alur Data & Interaksi (Data Flow):**
  - **Input Pengguna:** Menekan tombol edit/hapus pengeluaran.
  - **State Management:** State detail pengeluaran yang dikirim via Bundle/Arguments.
  - **Penarikan & Penyimpanan Data:** Memanggil `HelmRepository.getExpensesByDateRange()`.
  - **Navigasi:** Kembali ke `ReportFragment`.

---

### Halaman: Rincian Omset Transaksi
- **Tujuan Halaman:** Menampilkan daftar mendalam seluruh transaksi penjualan yang berkontribusi pada Total Omset dalam rentang waktu yang dipilih dari Halaman Laporan.
- **Elemen UI & Fitur:**
  - **Header Summary Omset:** Total Omset dan Jumlah Transaksi pada periode terpilih.
  - **Daftar Transaksi Penjualan:** List item transaksi beserta detail produk yang terjual pada periode tersebut.
- **Alur Data & Interaksi (Data Flow):**
  - **Input Pengguna:** Scroll daftar transaksi, klik transaksi untuk melihat item snapshot.
  - **State Management:** State transaksi periode terpilih.
  - **Penarikan & Penyimpanan Data:** Memanggil `HelmRepository.getTransactionsByDateRange()`.
  - **Navigasi:** Kembali ke `ReportFragment`.
