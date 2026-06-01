package com.example.helmfaras.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.helmfaras.data.local.entity.ProductVariant
import com.example.helmfaras.databinding.ItemTempVariantBinding
import java.text.NumberFormat
import java.util.Locale

class TempVariantAdapter(
    private val onDelete: (ProductVariant) -> Unit
) : RecyclerView.Adapter<TempVariantAdapter.TempVariantViewHolder>() {

    private val variants = mutableListOf<ProductVariant>()

    fun submitList(newVariants: List<ProductVariant>) {
        variants.clear()
        variants.addAll(newVariants)
        notifyDataSetChanged()
    }

    inner class TempVariantViewHolder(private val binding: ItemTempVariantBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(variant: ProductVariant) {
             val price = NumberFormat.getNumberInstance(Locale.Builder().setLanguage("id").setRegion("ID").build()).format(variant.price)
             val variantText = when {
                 variant.color.isNotEmpty() && variant.size.isNotEmpty() -> "${variant.color} - ${variant.size}"
                 variant.color.isNotEmpty() -> variant.color
                 variant.size.isNotEmpty() -> variant.size
                 else -> "Default"
             }
             binding.tvVariantDetail.text = "$variantText (Rp $price)"
             
             binding.btnDeleteVariant.setOnClickListener {
                 onDelete(variant)
             }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TempVariantViewHolder {
        val binding = ItemTempVariantBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return TempVariantViewHolder(binding)
    }

    override fun getItemCount() = variants.size

    override fun onBindViewHolder(holder: TempVariantViewHolder, position: Int) {
        holder.bind(variants[position])
    }
}
