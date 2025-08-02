package com.emergencymesh.failuermesh.ui.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.emergencymesh.failuermesh.databinding.FragmentNetworkBinding
import com.emergencymesh.failuermesh.ui.adapters.PeerAdapter
import com.emergencymesh.failuermesh.viewmodel.MainViewModel
import com.emergencymesh.failuermesh.viewmodel.NetworkStatus

class NetworkFragment : Fragment() {
    private var _binding: FragmentNetworkBinding? = null
    private val binding get() = _binding!!
    
    private lateinit var viewModel: MainViewModel
    private lateinit var peerAdapter: PeerAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentNetworkBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        viewModel = ViewModelProvider(requireActivity())[MainViewModel::class.java]
        setupRecyclerView()
        observeNetworkData()
    }

    private fun setupRecyclerView() {
        peerAdapter = PeerAdapter()
        binding.recyclerViewPeers.apply {
            adapter = peerAdapter
            layoutManager = LinearLayoutManager(context)
        }
    }

    private fun observeNetworkData() {
        viewModel.networkStatus.observe(viewLifecycleOwner) { status ->
            updateNetworkStatus(status)
        }

        viewModel.connectedPeerCount.observe(viewLifecycleOwner) { count ->
            binding.textViewPeerCount.text = "Connected Peers: $count"
        }

        viewModel.getConnectedPeers().observe(viewLifecycleOwner) { peers ->
            peerAdapter.submitList(peers)
            binding.textViewPeerCount.text = "Connected Peers: ${peers.size}"
        }
    }

    private fun updateNetworkStatus(status: NetworkStatus) {
        val statusText = viewModel.getNetworkStatusText()
        binding.textViewNetworkStatus.text = "Network Status: $statusText"
        
        val statusColor = when (status) {
            NetworkStatus.DISCONNECTED -> android.graphics.Color.RED
            NetworkStatus.SEARCHING -> android.graphics.Color.YELLOW
            NetworkStatus.WEAK -> android.graphics.Color.rgb(255, 165, 0) // Orange
            NetworkStatus.STRONG -> android.graphics.Color.GREEN
        }
        
        binding.textViewNetworkStatus.setTextColor(statusColor)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
} 