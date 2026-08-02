package com.example.helmfaras.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.helmfaras.databinding.ItemReportDetailBinding
import java.text.SimpleDateFormat
import java.util.*

data class ReportItem(
    val description: String,
    val amount: Double,
    val timestamp: Long,
    val isIncome: Boolean,
    val subDetail: String? = null,
    val notes: String? = null,
    val profit: Double = 0.0
)

class ReportDetailAdapter(private val isIncomeMode: Boolean) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var rawItems: List<ReportItem> = emptyList()
    private var displayItems: List<DisplayItem> = emptyList()
    private val expandedGroups = mutableSetOf<String>()

    sealed class DisplayItem {
        data class Header(val title: String, val count: Int, val totalAmount: Double, val totalProfit: Double, val isExpanded: Boolean) : DisplayItem()
        data class Child(val item: ReportItem, val isLast: Boolean) : DisplayItem()
    }

    fun submitList(newItems: List<ReportItem>) {
        rawItems = newItems
        updateDisplayItems()
    }

    private fun updateDisplayItems() {
        val grouped = rawItems.groupBy { it.description }
        val newDisplayList = mutableListOf<DisplayItem>()

        // Sort groups by total amount descending, then by total profit
        val sortedGroups = grouped.entries.sortedByDescending { it.value.sumOf { item -> if (item.amount != 0.0) item.amount else item.profit } }

        for ((groupName, items) in sortedGroups) {
            val totalAmt = items.sumOf { it.amount }
            val totalProf = items.sumOf { it.profit }
            val isExpanded = expandedGroups.contains(groupName)
            
            newDisplayList.add(DisplayItem.Header(groupName, items.size, totalAmt, totalProf, isExpanded))
            
            if (isExpanded) {
                items.sortedByDescending { it.timestamp }.forEachIndexed { index, item ->
                    newDisplayList.add(DisplayItem.Child(item, index == items.size - 1))
                }
            }
        }
        displayItems = newDisplayList
        notifyDataSetChanged()
    }
    
    // Toggle
    private fun toggleGroup(groupName: String) {
        if (expandedGroups.contains(groupName)) {
            expandedGroups.remove(groupName)
        } else {
            expandedGroups.add(groupName)
        }
        updateDisplayItems()
    }

    override fun getItemViewType(position: Int): Int {
        return when (displayItems[position]) {
            is DisplayItem.Header -> 0
            is DisplayItem.Child -> 1
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == 0) {
            val view = LayoutInflater.from(parent.context).inflate(com.example.helmfaras.R.layout.item_report_group_header, parent, false)
            HeaderViewHolder(view)
        } else {
            val binding = ItemReportDetailBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            ChildViewHolder(binding)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = displayItems[position]) {
            is DisplayItem.Header -> (holder as HeaderViewHolder).bind(item)
            is DisplayItem.Child -> (holder as ChildViewHolder).bind(item)
        }
    }

    override fun getItemCount() = displayItems.size

    inner class HeaderViewHolder(itemView: android.view.View) : RecyclerView.ViewHolder(itemView) {
        private val tvName: android.widget.TextView = itemView.findViewById(com.example.helmfaras.R.id.tv_group_name)
        private val tvCount: android.widget.TextView = itemView.findViewById(com.example.helmfaras.R.id.tv_item_count)
        private val tvTotal: android.widget.TextView = itemView.findViewById(com.example.helmfaras.R.id.tv_group_total)
        private val ivExpand: android.widget.ImageView = itemView.findViewById(com.example.helmfaras.R.id.iv_expand_icon)
        
        fun bind(item: DisplayItem.Header) {
            tvName.text = item.title
            tvCount.text = "${item.count} Transaksi"
            
            val (totalStr, color) = when {
                !isIncomeMode -> Pair("- Rp ${String.format("%,.0f", item.totalAmount).replace(",", ".")}", 0xFFC62828.toInt())
                item.totalAmount > 0 -> Pair("+ Rp ${String.format("%,.0f", item.totalAmount).replace(",", ".")}", 0xFF2E7D32.toInt())
                item.totalAmount < 0 -> Pair("- Rp ${String.format("%,.0f", kotlin.math.abs(item.totalAmount)).replace(",", ".")}", 0xFFC62828.toInt())
                item.totalProfit < 0 -> Pair("- Rp ${String.format("%,.0f", kotlin.math.abs(item.totalProfit)).replace(",", ".")}", 0xFFC62828.toInt())
                else -> Pair("Rp 0", 0xFF757575.toInt())
            }
            
            tvTotal.text = totalStr
            tvTotal.setTextColor(color)
            
            // Icon rotation
            ivExpand.rotation = if (item.isExpanded) 90f else 0f
            
            itemView.setOnClickListener {
                toggleGroup(item.title)
            }
        }
    }

    inner class ChildViewHolder(private val binding: ItemReportDetailBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(data: DisplayItem.Child) {
            val item = data.item
            binding.tvDescription.text = item.description
            
            // Indent content for hierarchy visual
            binding.root.setPadding(32, 0, 0, 0) 
            
            binding.tvDescription.visibility = android.view.View.GONE // Deduplicate
            
            val noteStr = if (!item.notes.isNullOrEmpty()) "\nCatatan: ${item.notes}" else ""
            if (!item.subDetail.isNullOrEmpty()) {
                binding.tvSubDetail.text = item.subDetail + noteStr
                binding.tvSubDetail.visibility = android.view.View.VISIBLE
            } else {
                binding.tvSubDetail.text = if (noteStr.isNotEmpty()) "Item Transaksi$noteStr" else "Item Transaksi"
                binding.tvSubDetail.visibility = android.view.View.VISIBLE
            }
            
            val (prefix, color) = when {
                !item.isIncome || item.amount < 0 -> Pair("-", 0xFFC62828.toInt())
                item.amount > 0 -> Pair("+", 0xFF2E7D32.toInt())
                else -> Pair("", 0xFF757575.toInt())
            }
            
            val amountStr = when {
                !item.isIncome -> "- Rp ${String.format("%,.0f", item.amount).replace(",", ".")}"
                item.amount < 0 -> "- Rp ${String.format("%,.0f", kotlin.math.abs(item.amount)).replace(",", ".")}"
                item.amount > 0 -> "+ Rp ${String.format("%,.0f", item.amount).replace(",", ".")}"
                else -> "Rp 0"
            }
            binding.tvAmount.text = amountStr
            binding.tvAmount.setTextColor(color)
            
            val dateFormat = SimpleDateFormat("dd/MM, HH:mm", Locale.getDefault())
            binding.tvTime.text = dateFormat.format(Date(item.timestamp))
        }
    }
}
