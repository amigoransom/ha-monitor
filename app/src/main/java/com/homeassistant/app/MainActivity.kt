package com.homeassistant.app

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.homeassistant.app.ui.EnergyFragment
import com.homeassistant.app.ui.UpdatesFragment
import com.homeassistant.app.ui.SettingsActivity

class MainActivity : AppCompatActivity() {

    private lateinit var bottomNav: BottomNavigationView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Redirect to settings if not configured
        val prefs = getSharedPreferences("ha_prefs", MODE_PRIVATE)
        if (prefs.getString("ha_url", "").isNullOrEmpty()) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        setContentView(R.layout.activity_main)
        setSupportActionBar(findViewById(R.id.toolbar))

        bottomNav = findViewById(R.id.bottom_navigation)
        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_energy -> loadFragment(EnergyFragment())
                R.id.nav_updates -> loadFragment(UpdatesFragment())
            }
            true
        }

        // Default fragment
        loadFragment(EnergyFragment())
    }

    private fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_settings -> {
                startActivity(Intent(this, SettingsActivity::class.java))
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
}
