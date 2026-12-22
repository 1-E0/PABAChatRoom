package com.c14240126.pabachatroom

import android.R
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.c14240126.pabachatroom.databinding.ActivityMainBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var chatAdapter: ChatAdapter
    private var currentUser: String = ""
    private val colors = listOf("#DBEAFE", "#DCFCE7", "#FEF08A", "#FEE2E2", "#F3E8FF")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        setupRecyclerView()
        setupSpinner()
        setupListeners()
        fetchMessages()
    }

    private fun setupRecyclerView() {
        chatAdapter = ChatAdapter(emptyList(), currentUser)
        binding.rvChat.apply {
            layoutManager = LinearLayoutManager(this@MainActivity).apply {
                stackFromEnd = true
            }
            adapter = chatAdapter
        }
    }

    private fun setupSpinner() {
        val adapter = ArrayAdapter(this, R.layout.simple_spinner_dropdown_item, colors)
        binding.spinnerColor.adapter = adapter
    }

    private fun setupListeners() {
        binding.btnUser.setOnClickListener {
            val username = binding.etSender.text.toString().trim()
            if (username.isNotEmpty()) {
                currentUser = username
                Toast.makeText(this, "Logged in as $username", Toast.LENGTH_SHORT).show()
                fetchMessages()
            } else {
                Toast.makeText(this, "Please enter sender name", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnSend.setOnClickListener {
            val messageText = binding.etMessage.text.toString().trim()
            if (messageText.isNotEmpty()) {
                if (currentUser.isEmpty()) {
                    Toast.makeText(this, "Please save your sender name first", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val selectedColor = binding.spinnerColor.selectedItem.toString()
                val chatMessage = ChatMessage(
                    sender = currentUser,
                    message = messageText,
                    color = selectedColor
                )
                sendMessage(chatMessage)
            } else {
                Toast.makeText(this, "Message cannot be empty", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun fetchMessages() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val messages = ChatClient.service.getMessages()
                withContext(Dispatchers.Main) {
                    chatAdapter.updateData(messages, currentUser)
                    if (messages.isNotEmpty()) {
                        binding.rvChat.scrollToPosition(messages.size - 1)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun sendMessage(message: ChatMessage) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ChatClient.service.sendMessage(message)
                withContext(Dispatchers.Main) {
                    binding.etMessage.setText("")
                    fetchMessages()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Failed to send: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
