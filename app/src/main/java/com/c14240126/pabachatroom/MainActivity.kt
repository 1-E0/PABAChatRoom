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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var chatAdapter: ChatAdapter
    private lateinit var galleryAdapter: GalleryAdapter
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

        // Setting spinner
        binding.spinnerColor.adapter = ArrayAdapter(
            this,
            R.layout.simple_spinner_dropdown_item,
            colorOptions.map { it.first }
        )

        // SharedPreferences
        val prefs: SharedPreferences = getSharedPreferences("ChatPrefs", MODE_PRIVATE)

        // Restore session
        savedUsername = prefs.getString("username", "") ?: ""
        savedUserId = prefs.getString("userId", "") ?: ""
        val savedColorIndex: Int = prefs.getInt("colorIndex", 0)
        binding.spinnerColor.setSelection(savedColorIndex)
        if (savedUsername.isNotEmpty()) {
            binding.etSender.setText(savedUsername)
        }
        updatesSessionUI(savedUsername.isNotEmpty())

        // Setup recyclerview chat
        chatAdapter = ChatAdapter(messages = emptyList(), currentUser = savedUsername)
        binding.rvChat.apply {
            layoutManager = LinearLayoutManager(this@MainActivity).apply {
                stackFromEnd = true
            }
            adapter = chatAdapter
        }

        // Setup recyclerview gallery (top)
        galleryAdapter = GalleryAdapter(emptyList())
        binding.rvGallery.apply {
            layoutManager = LinearLayoutManager(this@MainActivity, LinearLayoutManager.HORIZONTAL, false)
            adapter = galleryAdapter
        }

        // Auth button click listener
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

        // Periodic refresh every 3 seconds
        lifecycleScope.launch {
            while (isActive) {
                loadMessages()
                loadGallery()
                delay(3000)
            }
        }

        // Send button click listener
        binding.btnSend.setOnClickListener {
            val text: String = binding.etMessage.text.toString().trim()
            val selectedColorHex: String = colorOptions[binding.spinnerColor.selectedItemPosition].second

            if (savedUsername.isNotEmpty() && text.isNotEmpty()) {
                binding.etMessage.text.clear()
                sendNewMessage(sender = savedUsername, message = text, color = selectedColorHex)
            }
        }

        // Foto button click listener
        binding.btnFoto.setOnClickListener {
            if (savedUsername.isEmpty()) {
                Toast.makeText(this, "Please save your sender name first", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            var imageUrl = binding.etMessage.text.toString().trim()
            if (imageUrl.isEmpty()) {
                val randomId = (1..1000).random()
                imageUrl = "https://picsum.photos/id/$randomId/600/400"
            }
            binding.etMessage.text.clear()

            lifecycleScope.launch {
                try {
                    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                    val currentDate = dateFormat.format(Date())
                    GalleryClient.service.uploadImage(
                        GalleryItem(
                            sender = savedUsername,
                            imageUrl = imageUrl,
                            date = currentDate
                        )
                    )
                    loadGallery()
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "Gagal upload foto: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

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

    private fun loadGallery() {
        lifecycleScope.launch {
            try {
                val items = GalleryClient.service.getGallery()
                // Take the last 10 images as requested
                val latest10 = items.takeLast(10)
                galleryAdapter.updateData(latest10)
                if (latest10.isNotEmpty()) {
                    binding.rvGallery.scrollToPosition(latest10.size - 1)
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
