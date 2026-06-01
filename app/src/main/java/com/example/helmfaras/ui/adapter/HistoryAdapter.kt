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
    private val showTotalAmount: Boolean = true,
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
            val priceStr = String.format("%,.0f", item.totalAmount).replace(",", ".")
            val notesStr = if (!item.notes.isNullOrEmpty()) "\n📝 Catatan: ${item.notes}" else ""
            val cashierStr = "\n👤 Kasir: ${item.cashierName}"

            if (item.isExchange) {
                // === Tampilan khusus transaksi TUKAR BARANG ===
                binding.tvItemTitle.text = "🔄 TUKAR  ${displayItem.productSummary}"
                binding.tvItemTitle.setTextColor(android.graphics.Color.parseColor("#1565C0"))

                val selisihLabel = when {
                    item.totalAmount > 0 -> "Selisih: +Rp $priceStr (${item.paymentMethod})"
                    item.totalAmount < 0 -> "Kembalian: Rp ${String.format("%,.0f", -item.totalAmount).replace(",", ".")} ke pembeli"
                    else -> "Tidak ada selisih"
                }
                val refStr = if (item.originalTransactionId > 0) "Ref #${item.originalTransactionId}  •  " else ""
                binding.tvItemSubtitle.text = "$refStr$selisihLabel\n📅 ${format.format(date)}$cashierStr"
                binding.tvItemSubtitle.setTextColor(android.graphics.Color.parseColor("#1565C0"))

                // Card background biru muda
                (binding.root as? com.google.android.material.card.MaterialCardView)
                    ?.setCardBackgroundColor(android.graphics.Color.parseColor("#E3F2FD"))

            } else if (!item.isPaidOff) {
                // === Transaksi DP belum lunas ===
                binding.tvItemTitle.text = displayItem.productSummary
                binding.tvItemTitle.setTextColor(android.graphics.Color.parseColor("#212121"))

                val dpStr = String.format("%,.0f", item.dpAmount).replace(",", ".")
                val sisaStr = String.format("%,.0f", item.totalAmount - item.dpAmount).replace(",", ".")
                val totalSuffix = if (showTotalAmount) "\nTotal Tagihan: Rp $priceStr" else ""
                binding.tvItemSubtitle.text = "⏳ DP — Terbayar: Rp $dpStr | Sisa: Rp $sisaStr\n📅 ${format.format(date)}$totalSuffix$notesStr$cashierStr"
                binding.tvItemSubtitle.setTextColor(android.graphics.Color.parseColor("#E65100"))

                (binding.root as? com.google.android.material.card.MaterialCardView)
                    ?.setCardBackgroundColor(android.graphics.Color.WHITE)

            } else {
                // === Transaksi biasa ===
                binding.tvItemTitle.text = displayItem.productSummary
                binding.tvItemTitle.setTextColor(android.graphics.Color.parseColor("#212121"))

                val totalSuffix = if (showTotalAmount) " — Rp $priceStr" else ""
                binding.tvItemSubtitle.text = "${item.paymentMethod}${totalSuffix}\n📅 ${format.format(date)}$notesStr$cashierStr"
                binding.tvItemSubtitle.setTextColor(android.graphics.Color.parseColor("#616161"))

                (binding.root as? com.google.android.material.card.MaterialCardView)
                    ?.setCardBackgroundColor(android.graphics.Color.WHITE)
            }

            binding.root.setOnClickListener { onItemClick(item) }

            val printAction = onPrintClick
            if (printAction != null) {
                binding.btnItemPrint.visibility = android.view.View.VISIBLE
                binding.btnItemPrint.setOnClickListener { printAction.invoke(item) }
            } else {
                binding.btnItemPrint.visibility = android.view.View.GONE
            }
        }
    }
}
