package com.example.helmfaras.ui.adapter

import com.example.helmfaras.utils.CurrencyUtils
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.helmfaras.data.local.entity.TransactionItem
import com.example.helmfaras.databinding.ItemTransactionEditBinding
import com.example.helmfaras.ui.MainViewModel.TransactionDetailItem

class EditTransactionAdapter : RecyclerView.Adapter<EditTransactionAdapter.ViewHolder>() {

    private var items = mutableListOf<TransactionDetailItem>()
    val currentItems: List<TransactionItem>
        get() = items.map { it.item }

    fun submitList(newItems: List<TransactionDetailItem>) {
        items = newItems.toMutableList()
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemTransactionEditBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position], position)
    }

    override fun getItemCount() = items.size

    inner class ViewHolder(private val binding: ItemTransactionEditBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(detailItem: TransactionDetailItem, position: Int) {
            val item = detailItem.item
            binding.tvName.text = item.productNameSnapshot
            val noteText = if (!item.notes.isNullOrEmpty()) "\nCatatan: ${item.notes}" else ""
            binding.tvVariant.text = "${item.variantSnapshot} x${item.quantity}$noteText"
            
            // Bind Cost Price
            val costString = CurrencyUtils.formatIndonesian(detailItem.costPrice)
            binding.tvCostPrice.text = "Modal: Rp $costString"
            
            // Format Price
            val priceString = CurrencyUtils.formatIndonesian(item.priceSnapshot)
            binding.etPrice.text = "Rp $priceString"
            
            binding.etPrice.setOnClickListener {
                val dialogView = LayoutInflater.from(binding.root.context).inflate(com.example.helmfaras.R.layout.dialog_edit_price, null)
                val tvTitle = dialogView.findViewById<android.widget.TextView>(com.example.helmfaras.R.id.tv_dialog_title)
                val tilPrice = dialogView.findViewById<com.google.android.material.textfield.TextInputLayout>(com.example.helmfaras.R.id.til_edit_price_dialog)
                val editText = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(com.example.helmfaras.R.id.et_edit_price_dialog)
                val tilTotalPrice = dialogView.findViewById<com.google.android.material.textfield.TextInputLayout>(com.example.helmfaras.R.id.til_edit_total_price)
                val btnSave = dialogView.findViewById<android.view.View>(com.example.helmfaras.R.id.btn_save_edit_price)
                val btnCancel = dialogView.findViewById<android.view.View>(com.example.helmfaras.R.id.btn_cancel_edit_price)
                
                tvTitle?.text = "Ubah Harga"
                tilPrice?.hint = "Harga Baru"
                tilTotalPrice?.visibility = android.view.View.GONE

                editText.setText(CurrencyUtils.formatIndonesian(item.priceSnapshot))
                CurrencyUtils.setupCurrencyFormat(editText)
                
                // Bind Shortcut Buttons
                val btnMinus10k = dialogView.findViewById<android.view.View>(com.example.helmfaras.R.id.btn_edit_price_minus_10k)
                val btnMinus5k = dialogView.findViewById<android.view.View>(com.example.helmfaras.R.id.btn_edit_price_minus_5k)
                val btnPlus5k = dialogView.findViewById<android.view.View>(com.example.helmfaras.R.id.btn_edit_price_plus_5k)
                val btnPlus10k = dialogView.findViewById<android.view.View>(com.example.helmfaras.R.id.btn_edit_price_plus_10k_alt)

                val adjustPrice = { offset: Double ->
                    val currentStr = CurrencyUtils.cleanNumberString(editText.text.toString())
                    val current = currentStr.toDoubleOrNull() ?: 0.0
                    val newVal = Math.max(0.0, current + offset)
                    editText.setText(CurrencyUtils.formatIndonesian(newVal))
                    editText.setSelection(editText.text?.length ?: 0)
                }

                btnMinus10k?.setOnClickListener { adjustPrice(-10000.0) }
                btnMinus5k?.setOnClickListener { adjustPrice(-5000.0) }
                btnPlus5k?.setOnClickListener { adjustPrice(5000.0) }
                btnPlus10k?.setOnClickListener { adjustPrice(10000.0) }

                val dialog = androidx.appcompat.app.AlertDialog.Builder(binding.root.context)
                    .setView(dialogView)
                    .create()
                dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
                
                btnSave.setOnClickListener {
                    val newPriceStr = CurrencyUtils.cleanNumberString(editText.text.toString())
                    val newPrice = newPriceStr.toDoubleOrNull() ?: item.priceSnapshot
                    items[position] = detailItem.copy(item = item.copy(priceSnapshot = newPrice))
                    notifyItemChanged(position)
                    dialog.dismiss()
                }
                
                btnCancel.setOnClickListener {
                    dialog.dismiss()
                }
                
                dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
                dialog.show()
                
                editText.requestFocus()
            }
        }
    }
}
