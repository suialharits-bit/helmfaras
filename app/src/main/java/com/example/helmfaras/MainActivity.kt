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

        // Initialize Realtime Sync Engine (HP 1 <-> HP 2)
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val db = AppDatabase.getDatabase(applicationContext)
                val roomRepository = HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
                val rtdb = com.google.firebase.database.FirebaseDatabase.getInstance("https://galeryhelmet-default-rtdb.asia-southeast1.firebasedatabase.app")
                val firebaseRealtimeRepo = com.example.helmfaras.data.repository.FirebaseRealtimeRepository(rtdb)

                val syncManager = com.example.helmfaras.data.sync.RealtimeSyncManager(
                    roomRepository,
                    firebaseRealtimeRepo
                )
                syncManager.startSync()

                Log.d("MainActivity", "Realtime Sync Engine successfully started")
            } catch (e: Throwable) {
                Log.e("MainActivity", "Error starting Realtime Sync Engine: ${e.message}", e)
            }
        }
    }
}