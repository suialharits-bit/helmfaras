package com.example.helmfaras.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.helmfaras.data.local.entity.ProductVariant
import com.example.helmfaras.databinding.ItemGenericBinding

class VariantAdapter(
    private val onItemClick: (ProductVariant) -> Unit
) : RecyclerView.Adapter<VariantAdapter.ViewHolder>() {

    private var items: List<Pair<ProductVariant, String>> = emptyList() // Variant + MasterName

    fun submitList(variants: List<ProductVariant>, masterNameResolver: (Int) -> String) {
        // optimizable: resolve master names beforehand
        // For simplicity: we assume caller passes a resolved list or we handle it simply.
        // Actually, passing just variants means we can't show Master Name easily without generic lookup map.
        // Let's change data structure:
    }
    
    // Simpler approach: List of Pojo
    data class VariantUiModel(val variant: ProductVariant, val fullName: String)
    
    private var data: List<VariantUiModel> = emptyList()

    fun setData(newData: List<VariantUiModel>) {
        data = newData
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemGenericBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = data[position]
        holder.bind(item)
    }

    override fun getItemCount() = data.size

    inner class ViewHolder(private val binding: ItemGenericBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: VariantUiModel) {
            binding.tvItemTitle.text = item.fullName
            binding.tvItemSubtitle.text = "${item.variant.color} / ${item.variant.size} - Rp ${item.variant.price} (Stok: ${item.variant.stock})"
            binding.root.setOnClickListener { onItemClick(item.variant) }
        }
    }
}
