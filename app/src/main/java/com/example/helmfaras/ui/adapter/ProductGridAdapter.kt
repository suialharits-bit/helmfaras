package com.example.helmfaras.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.helmfaras.data.local.entity.ProductMaster
import com.example.helmfaras.databinding.ItemProductCardBinding
import java.text.NumberFormat
import java.util.Locale

class ProductGridAdapter(
    private val onProductClick: (ProductMaster) -> Unit
) : RecyclerView.Adapter<ProductGridAdapter.ProductViewHolder>() {

    private var masters = listOf<ProductMaster>()
    // In a real app we might want to show price range or min price, 
    // but for now we'll just show the product info. 
    // We need a way to pass price/stock if we want to show it on the card.
    // Simplifying: The Card just shows Brand/Model. Price shown in Dialog.
    // OR: We pass a wrapper that has price info. 
    // Ideally ProductMaster should be joined with Variant to get price.
    // For now, let's assume we pass ProductMaster and fetch variants in dialog.
    
    // Correction: The reference layout shows Price on the card.
    // So we need to pass data that includes Price.
    
    fun submitList(newMasters: List<ProductMaster>) {
        masters = newMasters
        notifyDataSetChanged()
    }

    inner class ProductViewHolder(private val binding: ItemProductCardBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(master: ProductMaster) {
            binding.tvBrand.text = master.brand
            binding.tvTitle.text = master.modelName
            
            // Placeholder price - usually min price of variants
            binding.tvPrice.text = "Lihat Varian" 

            binding.root.setOnClickListener {
                onProductClick(master)
            }
            binding.btnAdd.setOnClickListener {
                onProductClick(master)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProductViewHolder {
        val binding = ItemProductCardBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ProductViewHolder(binding)
    }

    override fun getItemCount() = masters.size

    override fun onBindViewHolder(holder: ProductViewHolder, position: Int) {
        holder.bind(masters[position])
    }
}
