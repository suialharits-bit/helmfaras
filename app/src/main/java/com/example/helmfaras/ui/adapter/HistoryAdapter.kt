package com.example.helmfaras.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.helmfaras.data.local.entity.TransactionHeader
import com.example.helmfaras.databinding.ItemGenericBinding
import com.example.helmfaras.ui.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HistoryAdapter(
    private val onItemClick: (TransactionHeader) -> Unit
) : RecyclerView.Adapter<HistoryAdapter.ViewHolder>() {

    var onPrintClick: ((TransactionHeader) -> Unit)? = null
    private var items: List<MainViewModel.TransactionDisplayItem> = emptyList()

    fun submitList(newItems: List<MainViewModel.TransactionDisplayItem>) {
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
        fun bind(displayItem: MainViewModel.TransactionDisplayItem) {
            val item = displayItem.header
            val date = Date(item.dateTimestamp)
            val format = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault())
            
            // Replaced Transaksi #X with product summary
            binding.tvItemTitle.text = displayItem.productSummary
            
            val priceStr = String.format("%,.0f", item.totalAmount).replace(",", ".")

            if (!item.isPaidOff) {
                // Transaksi DP belum lunas
                val dpStr = String.format("%,.0f", item.dpAmount).replace(",", ".")
                val sisaStr = String.format("%,.0f", item.totalAmount - item.dpAmount).replace(",", ".")
                binding.tvItemSubtitle.text = "⏳DP - DP: Rp $dpStr | Sisa: Rp $sisaStr • ${format.format(date)}\nTotal: Rp $priceStr"
                binding.tvItemSubtitle.setTextColor(android.graphics.Color.parseColor("#FF8F00"))
            } else {
                binding.tvItemSubtitle.text = "${item.paymentMethod} • ${format.format(date)} - Rp $priceStr"
                binding.tvItemSubtitle.setTextColor(android.graphics.Color.parseColor("#757575"))
            }
            
            binding.root.setOnClickListener {
                onItemClick(item)
            }

            val printAction = onPrintClick
            if (printAction != null) {
                binding.btnItemPrint.visibility = android.view.View.VISIBLE
                binding.btnItemPrint.setOnClickListener {
                    printAction.invoke(item)
                }
            } else {
                binding.btnItemPrint.visibility = android.view.View.GONE
            }
        }
    }
}
