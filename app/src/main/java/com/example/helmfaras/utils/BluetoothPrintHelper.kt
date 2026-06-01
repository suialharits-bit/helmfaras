package com.example.helmfaras.utils

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.ActivityCompat
import java.io.IOException
import java.io.OutputStream
import java.util.*

object BluetoothPrintHelper {
    private const val TAG = "BluetoothPrintHelper"
    private val PRINTER_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")
    
    private var bluetoothSocket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null

    fun isPermissionGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
            ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED &&
            ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun getPairedDevices(context: Context): List<BluetoothDevice> {
        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
        val adapter = bluetoothManager?.adapter
        return adapter?.bondedDevices?.toList() ?: emptyList()
    }

    @SuppressLint("MissingPermission")
    fun connect(context: Context, deviceAddress: String): Boolean {
        disconnect()
        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
        val adapter = bluetoothManager?.adapter
        val device = adapter?.getRemoteDevice(deviceAddress) ?: return false
        
        return try {
            bluetoothSocket = device.createRfcommSocketToServiceRecord(PRINTER_UUID)
            bluetoothSocket?.connect()
            outputStream = bluetoothSocket?.outputStream
            true
        } catch (e: IOException) {
            Log.e(TAG, "Connection failed", e)
            disconnect()
            false
        }
    }

    fun disconnect() {
        try {
            outputStream?.flush()
            try {
                Thread.sleep(500)
            } catch (e: InterruptedException) {
                Log.e(TAG, "Interrupted during sleep before disconnect", e)
            }
            outputStream?.close()
            bluetoothSocket?.close()
        } catch (e: IOException) {
            Log.e(TAG, "Error closing connection", e)
        }
        outputStream = null
        bluetoothSocket = null
    }

    fun isConnected(): Boolean = bluetoothSocket?.isConnected == true

    fun printText(text: String) {
        try {
            outputStream?.write(text.toByteArray(charset("GBK")))
        } catch (e: IOException) {
            Log.e(TAG, "Printing failed", e)
        }
    }

    fun printNewLine() {
        printText("\n")
    }

    fun printLineSeparator() {
        printText("--------------------------------\n")
    }

    fun resetPrinter() {
        try {
            outputStream?.write(byteArrayOf(0x1B, 0x40))
        } catch (e: IOException) {
            Log.e(TAG, "Reset failed", e)
        }
    }

    fun setAlignCenter() {
        try {
            outputStream?.write(byteArrayOf(0x1B, 0x61, 0x01))
        } catch (e: IOException) {
            Log.e(TAG, "Align center failed", e)
        }
    }

    fun setAlignLeft() {
        try {
            outputStream?.write(byteArrayOf(0x1B, 0x61, 0x00))
        } catch (e: IOException) {
            Log.e(TAG, "Align left failed", e)
        }
    }

    fun setAlignRight() {
        try {
            outputStream?.write(byteArrayOf(0x1B, 0x61, 0x02))
        } catch (e: IOException) {
            Log.e(TAG, "Align right failed", e)
        }
    }

    fun setBold(isBold: Boolean) {
        try {
            outputStream?.write(byteArrayOf(0x1B, 0x45, if (isBold) 0x01 else 0x00))
        } catch (e: IOException) {
            Log.e(TAG, "Bold failed", e)
        }
    }
    
    fun setFontSize(size: Int) {
        // 0: normal, 1: double height, 2: double width, 3: double both
        val value = when(size) {
            1 -> 0x01
            2 -> 0x10
            3 -> 0x11
            else -> 0x00
        }.toByte()
        try {
            outputStream?.write(byteArrayOf(0x1D, 0x21, value))
        } catch (e: IOException) {
            Log.e(TAG, "Font size failed", e)
        }
    }
}
