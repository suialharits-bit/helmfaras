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
import com.example.helmfaras.databinding.FragmentExpenseDetailBinding
import com.example.helmfaras.ui.adapter.ExpenseAdapter

class ExpenseDetailFragment : Fragment() {
    private var _binding: FragmentExpenseDetailBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: MainViewModel
    private val expenseAdapter = ExpenseAdapter()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentExpenseDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        setupViewModel()
        setupRecyclerView()
        setupBackButton()
        loadExpenses()
    }

    private fun setupViewModel() {
        val db = AppDatabase.getDatabase(requireContext())
        val roomRepository = HelmRepository(db.productDao(), db.transactionDao(), db.expenseDao())
        val firebaseRepository = FirebaseRepository(FirebaseFirestore.getInstance())
        val factory = HelmViewModelFactory(roomRepository, firebaseRepository)
        viewModel = ViewModelProvider(requireActivity(), factory)[MainViewModel::class.java]
    }

    private fun setupRecyclerView() {
        binding.rvExpenses.layoutManager = LinearLayoutManager(requireContext())
        binding.rvExpenses.adapter = expenseAdapter
    }

    private fun setupBackButton() {
        binding.btnBack.setOnClickListener {
            androidx.navigation.fragment.NavHostFragment.findNavController(this).popBackStack()
        }
    }

    private fun loadExpenses() {
        // Load expenses for current month (consistent with KasFragment)
        val cal = java.util.Calendar.getInstance()
        val currentMonth = cal.get(java.util.Calendar.MONTH)
        val currentYear = cal.get(java.util.Calendar.YEAR)
        viewModel.loadExpenses(month = currentMonth, year = currentYear)
        
        viewModel.expenses.observe(viewLifecycleOwner) { expenses ->
            // Filter only expenses (not income)
            val realExpenses = expenses.filter { !it.isIncome }
            expenseAdapter.submitList(realExpenses)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
