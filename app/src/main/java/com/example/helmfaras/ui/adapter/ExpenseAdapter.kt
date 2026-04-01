package com.example.helmfaras.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.helmfaras.data.local.entity.Expense
import com.example.helmfaras.databinding.ItemGenericBinding
import java.text.SimpleDateFormat
import java.util.*

class ExpenseAdapter : RecyclerView.Adapter<ExpenseAdapter.ViewHolder>() {

    private var items: List<Expense> = emptyList()

    fun submitList(newItems: List<Expense>) {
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
        fun bind(item: Expense) {
            val date = Date(item.dateTimestamp)
            val format = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault())
            
            binding.tvItemTitle.text = item.description
            
            val amountStr = String.format("%,.0f", item.amount).replace(",", ".")
            val typeLabel = if (item.isIncome) "Pemasukan" else "Pengeluaran"
            binding.tvItemSubtitle.text = "$typeLabel (${item.paymentMethod}) • ${format.format(date)} - Rp $amountStr"
        }
    }
}
