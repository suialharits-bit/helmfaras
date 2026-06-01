package com.example.helmfaras

import android.app.AlertDialog
import android.os.Bundle
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.example.helmfaras.data.local.AppDatabase
import com.example.helmfaras.data.repository.FirebaseRepository
import com.example.helmfaras.data.repository.HelmRepository
import com.example.helmfaras.databinding.ActivityDashboardBinding
import com.example.helmfaras.ui.HelmViewModelFactory
import com.example.helmfaras.ui.MainViewModel
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityDashboardBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController

        binding.bottomNavigation.setupWithNavController(navController)

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            if (item.itemId == R.id.nav_product && navController.currentDestination?.id == R.id.nav_add_product) {
                navController.popBackStack(R.id.nav_product, false)
                true
            } else {
                androidx.navigation.ui.NavigationUI.onNavDestinationSelected(item, navController)
                true
            }
        }

        binding.bottomNavigation.setOnItemReselectedListener { item ->
            if (item.itemId == R.id.nav_product && navController.currentDestination?.id == R.id.nav_add_product) {
                navController.popBackStack(R.id.nav_product, false)
            }
        }

        // ── Auto-migrate data dari Room (lokal) ke Firestore ──
        runAutoMigration()
    }

    /**
     * Otomatis mengecek apakah Firestore masih kosong tapi Room punya data.
     * Jika iya, tampilkan dialog loading dan upload semua data ke Firestore.
     * Cukup berjalan sekali — jika Firestore sudah ada data, langsung skip.
     */
    private fun runAutoMigration() {
        val db = AppDatabase.getDatabase(this)
        val roomRepository = HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val firebaseRepository = FirebaseRepository(FirebaseFirestore.getInstance())
        val factory = HelmViewModelFactory(roomRepository, firebaseRepository)
        val viewModel = ViewModelProvider(this, factory)[MainViewModel::class.java]

        val progressDialog = AlertDialog.Builder(this)
            .setTitle("⏳ Sinkronisasi Data")
            .setMessage("Mengupload data lokal ke server...\nMohon tunggu dan jangan tutup aplikasi.")
            .setCancelable(false)
            .create()

        lifecycleScope.launch {
            try {
                // Cek dulu apakah Room punya data — kalau tidak, tidak perlu apa-apa
                val roomMasters = roomRepository.getAllMasters()
                if (roomMasters.isEmpty()) {
                    Log.d("Migration", "Room kosong, skip migrasi")
                    return@launch
                }

                // Room punya data → jalankan migrasi (merge by ID, aman dijalankan berulang)
                Log.d("Migration", "Room punya ${roomMasters.size} produk, mulai sinkronisasi...")
                progressDialog.show()

                viewModel.migrateDataFromRoomToFirebase { masterCount, transCount, expenseCount ->
                    progressDialog.dismiss()

                    if (masterCount > 0 || transCount > 0 || expenseCount > 0) {
                        val msg = buildString {
                            append("✅ Data berhasil disinkronisasi!\n")
                            if (masterCount > 0) append("• $masterCount produk baru\n")
                            if (transCount > 0) append("• $transCount transaksi baru\n")
                            if (expenseCount > 0) append("• $expenseCount catatan kas baru")
                        }
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("Sinkronisasi Selesai")
                            .setMessage(msg)
                            .setPositiveButton("OK", null)
                            .show()
                        Log.d("Migration", "Sinkronisasi selesai: $masterCount produk, $transCount transaksi, $expenseCount expenses")
                    } else {
                        Log.d("Migration", "Semua data sudah sinkron, tidak ada yang baru")
                    }
                }

            } catch (e: Exception) {
                progressDialog.dismiss()
                Log.e("Migration", "Error sinkronisasi: ${e.message}", e)
            }
        }
    }
}