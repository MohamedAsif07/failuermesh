package com.emergencymesh.failuermesh.ui.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.emergencymesh.failuermesh.databinding.FragmentSettingsBinding
import com.emergencymesh.failuermesh.viewmodel.MainViewModel

class SettingsFragment : Fragment() {
    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!
    
    private lateinit var viewModel: MainViewModel

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        viewModel = ViewModelProvider(requireActivity())[MainViewModel::class.java]
        setupSettings()
        observeNetworkStatus()
    }

    private fun setupSettings() {
        binding.switchLocationSharing.setOnCheckedChangeListener { _, isChecked ->
            // Handle location sharing setting
        }

        binding.switchBatteryOptimization.setOnCheckedChangeListener { _, isChecked ->
            // Handle battery optimization setting
        }

        binding.switchAutoConnect.setOnCheckedChangeListener { _, isChecked ->
            // Handle auto-connect setting
        }

        binding.buttonClearMessages.setOnClickListener {
            // Clear all messages
        }

        binding.buttonExportData.setOnClickListener {
            // Export data functionality
        }

        binding.buttonAbout.setOnClickListener {
            // Show about dialog
        }
    }

    private fun observeNetworkStatus() {
        viewModel.networkStatus.observe(viewLifecycleOwner) { status ->
            val statusText = viewModel.getNetworkStatusText()
            binding.textViewCurrentStatus.text = "Current Status: $statusText"
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
} 