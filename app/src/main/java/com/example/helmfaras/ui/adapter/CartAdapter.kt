package com.example.helmfaras.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.helmfaras.databinding.ItemGenericBinding
import com.example.helmfaras.ui.MainViewModel

class CartAdapter : RecyclerView.Adapter<CartAdapter.ViewHolder>() {

    private var items: List<MainViewModel.CartItem> = emptyList()

    fun submitList(newItems: List<MainViewModel.CartItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemGenericBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount() = items.size

    inner class ViewHolder(private val binding: ItemGenericBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: MainViewModel.CartItem) {
            binding.tvItemTitle.text = item.productName
            binding.tvItemSubtitle.text = "${item.variant.color} ${item.variant.size} x${item.qty} = Rp ${item.variant.price * item.qty}"
        }
    }
}
