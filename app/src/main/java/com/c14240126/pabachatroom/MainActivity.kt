package com.c14240126.pabachatroom

import android.R
import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.c14240126.pabachatroom.databinding.ActivityMainBinding
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var chatAdapter: ChatAdapter
    private var currentMessages: List<ChatMessage> = emptyList()
    private var savedUsername: String = ""
    private var savedUserId: String = ""

    private val colorOptions: List<Pair<String, String>> = listOf(
        "Biru" to "#DBEAFE",
        "Hijau" to "#DCFCE7",
        "Kuning" to "#FEF9C3",
        "Pink" to "#FCE7F3",
        "Ungu" to "#F3E8FF",
        "Oranye" to "#FFEDD5"
    )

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

        // 24. Setting spinner
        binding.spinnerColor.adapter = ArrayAdapter(
            this,
            R.layout.simple_spinner_dropdown_item,
            colorOptions.map { it.first }
        )

        // 25. SharedPreferences
        val prefs: SharedPreferences = getSharedPreferences("ChatPrefs", MODE_PRIVATE)

        // 26. Restore session
        savedUsername = prefs.getString("username", "") ?: ""
        savedUserId = prefs.getString("userId", "") ?: ""
        val savedColorIndex: Int = prefs.getInt("colorIndex", 0)
        binding.spinnerColor.setSelection(savedColorIndex)
        if (savedUsername.isNotEmpty()) {
            binding.etSender.setText(savedUsername)
        }
        updatesSessionUI(savedUsername.isNotEmpty())

        // 27. Setup recyclerview
        chatAdapter = ChatAdapter(messages = emptyList(), currentUser = savedUsername)
        binding.rvChat.apply {
            layoutManager = LinearLayoutManager(this@MainActivity).apply {
                stackFromEnd = true
            }
            adapter = chatAdapter
        }

        // 28. Auth button click listener
        binding.btnAuth.setOnClickListener {
            if (savedUsername.isEmpty()) {
                val inputName: String = binding.etSender.text.toString().trim()
                if (inputName.isEmpty()) {
                    Toast.makeText(this, "Nama tidak boleh kosong", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                loginWithUniqueCheck(inputName, prefs)
            } else {
                logoutUser(prefs)
            }
        }

        // 31. Periodic refresh every 3 seconds
        lifecycleScope.launch {
            while (isActive) {
                loadMessages()
                delay(3000)
            }
        }

        // 32. Send button click listener
        binding.btnSend.setOnClickListener {
            val text: String = binding.etMessage.text.toString().trim()
            val selectedColorHex: String = colorOptions[binding.spinnerColor.selectedItemPosition].second

            if (savedUsername.isNotEmpty() && text.isNotEmpty()) {
                binding.etMessage.text.clear()
                sendNewMessage(sender = savedUsername, message = text, color = selectedColorHex)
            }
        }
    }

    // 29. loginWithUniqueCheck
    private fun loginWithUniqueCheck(inputName: String, prefs: SharedPreferences) {
        binding.btnAuth.isEnabled = false
        binding.btnAuth.text = "Cek..."

        lifecycleScope.launch {
            try {
                val isTaken: Boolean = ChatClient.service.getActiveUsers()
                    .any { it.username.equals(inputName, ignoreCase = true) }
                if (isTaken) {
                    Toast.makeText(this@MainActivity, "Nickname sudah dipakai!", Toast.LENGTH_SHORT).show()
                    return@launch
                }

                val user: ActiveUser = ChatClient.service.registerUser(ActiveUser(username = inputName))
                savedUsername = user.username
                savedUserId = user.id.orEmpty()

                prefs.edit().apply {
                    putString("username", savedUsername)
                    putString("userId", savedUserId)
                    putInt("colorIndex", binding.spinnerColor.selectedItemPosition)
                    apply()
                }

                chatAdapter.updateData(newMessages = currentMessages, user = savedUsername)
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Gagal: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            } finally {
                binding.btnAuth.isEnabled = true
                updatesSessionUI(isLoggedIn = savedUsername.isNotEmpty())
            }
        }
    }

    // 30. logoutUser
    private fun logoutUser(prefs: SharedPreferences) {
        binding.btnAuth.isEnabled = false
        lifecycleScope.launch {
            try {
                if (savedUserId.isNotEmpty()) {
                    ChatClient.service.removeUser(savedUserId)
                }
            } catch (e: Exception) {
            } finally {
                savedUsername = ""
                savedUserId = ""
                prefs.edit().remove("username").remove("userId").apply()
                binding.etSender.text.clear()

                binding.btnAuth.isEnabled = true
                updatesSessionUI(false)
                chatAdapter.updateData(newMessages = currentMessages, user = "")
            }
        }
    }

    private fun loadMessages() {
        lifecycleScope.launch {
            try {
                currentMessages = ChatClient.service.getMessages()
                chatAdapter.updateData(currentMessages, savedUsername)
                if (currentMessages.isNotEmpty()) {
                    binding.rvChat.scrollToPosition(currentMessages.size - 1)
                }
            } catch (e: Exception) {
            }
        }
    }

    private fun sendNewMessage(sender: String, message: String, color: String) {
        lifecycleScope.launch {
            try {
                ChatClient.service.sendMessage(ChatMessage(sender = sender, message = message, color = color))
                loadMessages()
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Gagal kirim: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun updatesSessionUI(isLoggedIn: Boolean) {
        if (isLoggedIn) {
            binding.btnAuth.text = "Logout"
            binding.etSender.isEnabled = false
            binding.spinnerColor.isEnabled = false
        } else {
            binding.btnAuth.text = "Simpan"
            binding.etSender.isEnabled = true
            binding.spinnerColor.isEnabled = true
        }
    }
}
