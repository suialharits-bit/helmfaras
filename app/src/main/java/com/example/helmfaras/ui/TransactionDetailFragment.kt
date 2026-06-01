package com.example.helmfaras.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.helmfaras.data.local.AppDatabase
import com.example.helmfaras.data.repository.HelmRepository
import com.example.helmfaras.data.repository.FirebaseRepository
import com.google.firebase.firestore.FirebaseFirestore
import com.example.helmfaras.databinding.FragmentTransactionDetailBinding
import com.example.helmfaras.ui.adapter.HistoryAdapter

class TransactionDetailFragment : Fragment() {
    private var _binding: FragmentTransactionDetailBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: MainViewModel
    private val historyAdapter = HistoryAdapter { }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTransactionDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        setupViewModel()
        setupRecyclerView()
        setupBackButton()
        loadTransactions()
    }

    private fun setupViewModel() {
        val db = AppDatabase.getDatabase(requireContext())
        val roomRepository = HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val firebaseRepository = FirebaseRepository(FirebaseFirestore.getInstance())
        val factory = HelmViewModelFactory(roomRepository, firebaseRepository)
        viewModel = ViewModelProvider(requireActivity(), factory)[MainViewModel::class.java]
    }

    private fun setupRecyclerView() {
        binding.rvTransactions.layoutManager = LinearLayoutManager(requireContext())
        binding.rvTransactions.adapter = historyAdapter
    }

    private fun setupBackButton() {
        binding.btnBack.setOnClickListener {
            androidx.navigation.fragment.NavHostFragment.findNavController(this).popBackStack()
        }
    }

    private fun loadTransactions() {
        // Load transactions for current period
        val today = java.util.Calendar.getInstance().timeInMillis
        viewModel.loadHistory(today)
        
        viewModel.transactionHistory.observe(viewLifecycleOwner) { transactions ->
            historyAdapter.submitList(transactions)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
