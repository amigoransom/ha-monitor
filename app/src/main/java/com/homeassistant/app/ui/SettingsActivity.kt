package com.homeassistant.app.ui

import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.homeassistant.app.R
import com.homeassistant.app.api.HomeAssistantApi
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var urlInput: EditText
    private lateinit var tokenInput: EditText
    private lateinit var trustSelfSigned: CheckBox
    private lateinit var saveButton: Button
    private lateinit var testButton: Button
    private lateinit var statusText: TextView
    private lateinit var progressBar: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = "Settings"

        urlInput = findViewById(R.id.url_input)
        tokenInput = findViewById(R.id.token_input)
        trustSelfSigned = findViewById(R.id.trust_self_signed)
        saveButton = findViewById(R.id.save_button)
        testButton = findViewById(R.id.test_button)
        statusText = findViewById(R.id.status_text)
        progressBar = findViewById(R.id.progress_bar)

        // Load saved prefs
        val prefs = getSharedPreferences("ha_prefs", MODE_PRIVATE)
        urlInput.setText(prefs.getString("ha_url", ""))
        tokenInput.setText(prefs.getString("ha_token", ""))
        trustSelfSigned.isChecked = prefs.getBoolean("trust_self_signed", false)

        saveButton.setOnClickListener { saveSettings() }
        testButton.setOnClickListener { testConnection() }
    }

    private fun saveSettings() {
        val url = urlInput.text.toString().trim()
        val token = tokenInput.text.toString().trim()

        if (url.isEmpty()) { urlInput.error = "URL is required"; return }
        if (token.isEmpty()) { tokenInput.error = "Token is required"; return }

        val prefs = getSharedPreferences("ha_prefs", MODE_PRIVATE)
        prefs.edit()
            .putString("ha_url", url)
            .putString("ha_token", token)
            .putBoolean("trust_self_signed", trustSelfSigned.isChecked)
            .apply()

        Toast.makeText(this, "Settings saved!", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun testConnection() {
        val url = urlInput.text.toString().trim()
        val token = tokenInput.text.toString().trim()

        if (url.isEmpty()) { urlInput.error = "URL is required"; return }
        if (token.isEmpty()) { tokenInput.error = "Token is required"; return }

        // Temporarily save so the API client picks them up
        val prefs = getSharedPreferences("ha_prefs", MODE_PRIVATE)
        prefs.edit()
            .putString("ha_url", url)
            .putString("ha_token", token)
            .putBoolean("trust_self_signed", trustSelfSigned.isChecked)
            .apply()

        progressBar.visibility = View.VISIBLE
        statusText.visibility = View.GONE
        testButton.isEnabled = false

        val api = HomeAssistantApi(this)
        lifecycleScope.launch {
            val result = api.checkConnection()
            progressBar.visibility = View.GONE
            testButton.isEnabled = true
            result.onSuccess {
                statusText.text = "✅ Connected successfully!"
                statusText.setTextColor(getColor(android.R.color.holo_green_dark))
            }.onFailure { e ->
                statusText.text = "❌ Connection failed: ${e.message}"
                statusText.setTextColor(getColor(android.R.color.holo_red_dark))
            }
            statusText.visibility = View.VISIBLE
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }
}
