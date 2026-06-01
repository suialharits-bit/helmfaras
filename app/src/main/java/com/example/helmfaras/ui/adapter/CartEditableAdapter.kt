package com.example.helmfaras.ui.adapter

import com.example.helmfaras.utils.CurrencyUtils
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import com.example.helmfaras.R
import com.example.helmfaras.databinding.ItemCartEditableBinding
import com.example.helmfaras.ui.MainViewModel

class CartEditableAdapter(
    private val onQtyChange: (MainViewModel.CartItem, Int) -> Unit,
    private val onPriceEdit: (MainViewModel.CartItem, Double) -> Unit
) : RecyclerView.Adapter<CartEditableAdapter.ViewHolder>() {

    private var items: List<MainViewModel.CartItem> = emptyList()

    fun submitList(newItems: List<MainViewModel.CartItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemCartEditableBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount() = items.size

    inner class ViewHolder(private val binding: ItemCartEditableBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: MainViewModel.CartItem) {
            binding.tvCartItemName.text = item.productName
            binding.tvCartItemVariant.text = "${item.variant.color} - ${item.variant.size}"
            
            // Display effective price (custom or original)
            val effectivePrice = item.getEffectivePrice()
            val priceText = CurrencyUtils.formatRp(effectivePrice)
            binding.tvCartItemPrice.text = priceText
            
            // Show indicator if custom price is set
            if (item.customPrice != null) {
                binding.tvCartItemPrice.text = "$priceText (Custom)"
            }
            
            binding.tvCartQty.text = item.qty.toString()
            
            // Quantity controls
            binding.btnCartMinus.setOnClickListener {
                onQtyChange(item, -1)
            }
            
            binding.btnCartPlus.setOnClickListener {
                onQtyChange(item, 1)
            }
            
            // Price edit
            binding.tvCartItemPrice.setOnClickListener {
                showPriceEditDialog(item)
            }
        }
        
        private fun showPriceEditDialog(item: MainViewModel.CartItem) {
            val context = binding.root.context
            val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_edit_cart_price, null)
            val etNewPrice = dialogView.findViewById<EditText>(R.id.et_new_price)
            
            // Set current price as hint
            etNewPrice.hint = CurrencyUtils.formatIndonesian(item.getEffectivePrice())
            CurrencyUtils.setupCurrencyFormat(etNewPrice)
            
            val dialog = AlertDialog.Builder(context)
                .setView(dialogView)
                .create()
            
            dialogView.findViewById<android.widget.Button>(R.id.btn_cancel).setOnClickListener {
                dialog.dismiss()
            }
            
            dialogView.findViewById<android.widget.Button>(R.id.btn_confirm).setOnClickListener {
                val newPriceStr = CurrencyUtils.cleanNumberString(etNewPrice.text.toString())
                val newPrice = newPriceStr.toDoubleOrNull()
                
                if (newPrice == null || newPrice <= 0) {
                    Toast.makeText(context, "Harga tidak valid", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                
                onPriceEdit(item, newPrice)
                dialog.dismiss()
                Toast.makeText(context, "Harga berhasil diubah", Toast.LENGTH_SHORT).show()
            }
            
            dialog.show()
        }
    }
}
