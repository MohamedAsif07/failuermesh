package com.emergencymesh.failuermesh.ui.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.emergencymesh.failuermesh.databinding.FragmentMessagesBinding
import com.emergencymesh.failuermesh.model.MessageType
import com.emergencymesh.failuermesh.ui.adapters.MessageAdapter
import com.emergencymesh.failuermesh.viewmodel.MainViewModel

class MessagesFragment : Fragment() {
    private var _binding: FragmentMessagesBinding? = null
    private val binding get() = _binding!!
    
    private lateinit var viewModel: MainViewModel
    private lateinit var messageAdapter: MessageAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMessagesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        viewModel = ViewModelProvider(requireActivity())[MainViewModel::class.java]
        setupRecyclerView()
        setupMessageInput()
        setupActionButtons()
        observeMessages()
    }

    private fun setupRecyclerView() {
        messageAdapter = MessageAdapter()
        binding.recyclerViewMessages.apply {
            adapter = messageAdapter
            layoutManager = LinearLayoutManager(context).apply {
                stackFromEnd = true
                reverseLayout = false
            }
        }
    }

    private fun setupMessageInput() {
        binding.buttonSend.setOnClickListener {
            val message = binding.editTextMessage.text?.toString()?.trim() ?: ""
            if (message.isNotEmpty()) {
                viewModel.sendMessage(message)
                binding.editTextMessage.text?.clear()
            }
        }
    }

    private fun setupActionButtons() {
        // Clear messages button
        binding.buttonClearMessages.setOnClickListener {
            viewModel.clearAllMessages()
            Toast.makeText(context, "All messages cleared!", Toast.LENGTH_SHORT).show()
        }
        
        // Test message button
        binding.buttonTestMessage.setOnClickListener {
            viewModel.sendTestMessage()
            Toast.makeText(context, "Test message sent!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun observeMessages() {
        viewModel.messages.observe(viewLifecycleOwner) { messages ->
            messageAdapter.submitList(messages)
            
            // Show/hide empty state
            if (messages.isEmpty()) {
                binding.emptyStateLayout.visibility = View.VISIBLE
                binding.recyclerViewMessages.visibility = View.GONE
            } else {
                binding.emptyStateLayout.visibility = View.GONE
                binding.recyclerViewMessages.visibility = View.VISIBLE
                binding.recyclerViewMessages.smoothScrollToPosition(messages.size - 1)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
} 