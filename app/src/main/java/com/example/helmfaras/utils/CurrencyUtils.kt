package com.example.helmfaras.utils

import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import java.util.Locale

object CurrencyUtils {

    fun setupCurrencyFormat(editText: EditText) {
        editText.addTextChangedListener(object : TextWatcher {
            private var current = ""
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (s.toString() != current) {
                    editText.removeTextChangedListener(this)

                    val cleanString = s.toString().replace("[^0-9]".toRegex(), "")
                    if (cleanString.isNotEmpty()) {
                        val parsed = cleanString.toDouble()
                        val formatted = String.format("%,.0f", parsed).replace(",", ".")
                        current = formatted
                        editText.setText(formatted)
                        editText.setSelection(formatted.length)
                    } else {
                        current = ""
                        editText.setText("")
                    }

                    editText.addTextChangedListener(this)
                }
            }
        })
    }

    fun cleanNumberString(s: String): String {
        return s.replace("[^0-9]".toRegex(), "")
    }

    fun formatIndonesian(amount: Double): String {
        return String.format("%,.0f", amount).replace(",", ".")
    }
    
    fun formatRp(amount: Double): String {
        return "Rp ${formatIndonesian(amount)}"
    }
}
