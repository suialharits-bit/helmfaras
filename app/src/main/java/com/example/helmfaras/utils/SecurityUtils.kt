package com.example.helmfaras.utils

import android.content.Context
import android.view.LayoutInflater
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import com.example.helmfaras.R
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

object SecurityUtils {

    private const val PREFS_NAME = "helm_security_prefs"
    private const val KEY_PASSWORD = "report_export_password"
    private const val DEFAULT_PASSWORD = "089514" // Default password: 089514

    fun getExportPassword(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_PASSWORD, DEFAULT_PASSWORD) ?: DEFAULT_PASSWORD
    }

    fun setExportPassword(context: Context, newPassword: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_PASSWORD, newPassword).apply()
    }

    fun showPasswordConfirmationDialog(context: Context, onConfirm: () -> Unit) {
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_password_confirmation, null)
        val etPassword = dialogView.findViewById<TextInputEditText>(R.id.et_password)
        val tilPassword = dialogView.findViewById<TextInputLayout>(R.id.til_password)
        val btnCancel = dialogView.findViewById<Button>(R.id.btn_cancel)
        val btnConfirm = dialogView.findViewById<Button>(R.id.btn_confirm)

        val dialog = AlertDialog.Builder(context)
            .setView(dialogView)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnConfirm.setOnClickListener {
            val inputPassword = etPassword.text.toString().trim()
            val correctPassword = getExportPassword(context)

            if (inputPassword == correctPassword) {
                dialog.dismiss()
                onConfirm()
            } else {
                tilPassword.error = "Kata sandi salah!"
            }
        }

        dialog.show()
    }
}
