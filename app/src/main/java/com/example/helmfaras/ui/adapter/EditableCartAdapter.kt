package com.example.helmfaras.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.helmfaras.R
import com.example.helmfaras.ui.MainViewModel

class EditableCartAdapter(
    private val onUpdateQty: (MainViewModel.CartItem, Int) -> Unit,
    private val onUpdatePrice: (MainViewModel.CartItem) -> Unit,
    private val onUpdateNotes: (MainViewModel.CartItem) -> Unit
) : RecyclerView.Adapter<EditableCartAdapter.ViewHolder>() {

    private var items: List<MainViewModel.CartItem> = emptyList()

    fun submitList(newItems: List<MainViewModel.CartItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_cart_editable, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        
        val effectivePrice = item.getEffectivePrice()
        val priceText = String.format("%,.0f", effectivePrice).replace(",", ".")
        val customLabel = if (item.customPrice != null) " (Custom)" else ""
        
        val variantText = when {
            item.variant.id < 0 -> {
                val costStr = String.format("%,.0f", item.variant.costPrice).replace(",", ".")
                "Modal: Rp $costStr"
            }
            item.variant.color.isNotEmpty() && item.variant.size.isNotEmpty() -> "${item.variant.color}-${item.variant.size}"
            item.variant.color.isNotEmpty() -> item.variant.color
            item.variant.size.isNotEmpty() -> item.variant.size
            else -> "Default"
        }
        
        // Compact format: Name / Color - Size / Price
        holder.tvName.text = "${item.productName} / $variantText / Rp $priceText$customLabel"
        
        holder.tvQty.text = item.qty.toString()
        
        holder.btnPlus.setOnClickListener { onUpdateQty(item, 1) }
        holder.btnMinus.setOnClickListener { onUpdateQty(item, -1) }
        
        // Shortcut to edit price directly
        holder.btnEditPrice.setOnClickListener { onUpdatePrice(item) }
        
        // Display Note
        if (!item.notes.isNullOrEmpty()) {
            holder.tvNote.text = item.notes
            holder.tvNote.setTextColor(holder.itemView.context.getColor(R.color.black))
        } else {
            holder.tvNote.text = "Tambah catatan..."
            holder.tvNote.setTextColor(holder.itemView.context.getColor(R.color.gray_light))
        }
        holder.layoutNote.setOnClickListener { onUpdateNotes(item) }
    }

    override fun getItemCount() = items.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tv_cart_item_name)
        val tvVariant: TextView = view.findViewById(R.id.tv_cart_item_variant)
        val tvPrice: TextView = view.findViewById(R.id.tv_cart_item_price)
        val tvQty: TextView = view.findViewById(R.id.tv_cart_qty)
        val btnPlus: ImageButton = view.findViewById(R.id.btn_cart_plus)
        val btnMinus: ImageButton = view.findViewById(R.id.btn_cart_minus)
        val btnEditPrice: ImageButton = view.findViewById(R.id.btn_cart_edit_price)
        val tvNote: TextView = view.findViewById(R.id.tv_item_note)
        val layoutNote: View = view.findViewById(R.id.layout_item_note)
    }
}
