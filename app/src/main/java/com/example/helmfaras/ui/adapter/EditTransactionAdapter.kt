package com.example.helmfaras.ui.adapter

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
            binding.tvVariant.text = "${item.variantSnapshot} x${item.quantity}"
            
            // Bind Cost Price
            val costString = String.format("%,.0f", detailItem.costPrice)
            binding.tvCostPrice.text = "Modal: Rp $costString"
            
            // Format Price
            val priceString = String.format("%,.0f", item.priceSnapshot)
            binding.etPrice.text = "Rp $priceString"
            
            binding.etPrice.setOnClickListener {
                val dialogView = LayoutInflater.from(binding.root.context).inflate(com.example.helmfaras.R.layout.dialog_edit_price, null)
                val editText = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(com.example.helmfaras.R.id.et_edit_price_dialog)
                val btnSave = dialogView.findViewById<android.view.View>(com.example.helmfaras.R.id.btn_save_edit_price)
                val btnCancel = dialogView.findViewById<android.view.View>(com.example.helmfaras.R.id.btn_cancel_edit_price)
                
                editText.setText(item.priceSnapshot.toString())
                
                val dialog = androidx.appcompat.app.AlertDialog.Builder(binding.root.context)
                    .setView(dialogView)
                    .create()
                dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
                
                btnSave.setOnClickListener {
                    val newPriceStr = editText.text.toString()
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
