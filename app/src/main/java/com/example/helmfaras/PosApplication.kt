package com.example.helmfaras

import android.app.Application
import android.util.Log
import com.google.firebase.database.FirebaseDatabase

class PosApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        try {
            val rtdb = FirebaseDatabase.getInstance("https://galeryhelmet-default-rtdb.asia-southeast1.firebasedatabase.app")
            rtdb.setPersistenceEnabled(true)
        } catch (e: Exception) {
            Log.e("PosApplication", "Firebase persistence error: ${e.message}")
        }
    }
}
