package com.example.helmfaras.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.helmfaras.data.local.entity.TopProduct
import com.example.helmfaras.databinding.ItemGenericBinding

class TopProductAdapter : RecyclerView.Adapter<TopProductAdapter.ViewHolder>() {

    private var items: List<TopProduct> = emptyList()
    var onItemClick: ((TopProduct) -> Unit)? = null

    fun submitList(newItems: List<TopProduct>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemGenericBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position], position + 1)
    }

    override fun getItemCount() = items.size

    inner class ViewHolder(private val binding: ItemGenericBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: TopProduct, rank: Int) {
            binding.root.setOnClickListener { onItemClick?.invoke(item) }
            binding.tvItemTitle.text = "$rank. ${item.productName}"
            val numberFormat = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.Builder().setLanguage("id").setRegion("ID").build())
            val formattedProfit = numberFormat.format(item.totalProfit).replace("Rp", "Untung: Rp ").replace(",00", "")
            binding.tvItemSubtitle.text = "Varian: ${item.variantName} • Terjual: ${item.totalQty}\n$formattedProfit"
        }
    }
}
