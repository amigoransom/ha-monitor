package com.homeassistant.app.ui

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.homeassistant.app.R
import com.homeassistant.app.api.HomeAssistantApi
import com.homeassistant.app.api.UpdateEntity
import kotlinx.coroutines.launch

class UpdatesFragment : Fragment() {

    private lateinit var api: HomeAssistantApi
    private lateinit var recyclerView: RecyclerView
    private lateinit var progressBar: ProgressBar
    private lateinit var errorText: TextView
    private lateinit var refreshButton: Button
    private lateinit var summaryText: TextView

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return inflater.inflate(R.layout.fragment_updates, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        api = HomeAssistantApi(requireContext())

        recyclerView = view.findViewById(R.id.updates_recycler)
        progressBar = view.findViewById(R.id.progress_bar)
        errorText = view.findViewById(R.id.error_text)
        refreshButton = view.findViewById(R.id.refresh_button)
        summaryText = view.findViewById(R.id.summary_text)

        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        refreshButton.setOnClickListener { loadUpdates() }
        loadUpdates()
    }

    private fun loadUpdates() {
        showLoading(true)
        lifecycleScope.launch {
            val result = api.getUpdates()
            showLoading(false)
            result.onSuccess { updates ->
                errorText.visibility = View.GONE
                val available = updates.count { it.updateAvailable }
                summaryText.text = if (available == 0) "✅ Everything is up to date"
                else "🔄 $available update${if (available == 1) "" else "s"} available"

                val adapter = UpdatesAdapter(updates, api,
                    onInstall = { entity -> confirmInstall(entity) },
                    onSkip = { entity -> confirmSkip(entity) },
                    onViewNotes = { entity -> showReleaseNotes(entity) },
                    onOpenUrl = { url ->
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                )
                recyclerView.adapter = adapter
            }.onFailure { e ->
                errorText.text = "Error: ${e.message}"
                errorText.visibility = View.VISIBLE
            }
        }
    }

    private fun confirmInstall(entity: UpdateEntity) {
        AlertDialog.Builder(requireContext())
            .setTitle("Install Update")
            .setMessage("Install ${entity.name} v${entity.latestVersion}?")
            .setPositiveButton("Install") { _, _ ->
                lifecycleScope.launch {
                    api.installUpdate(entity.entityId)
                        .onSuccess { Toast.makeText(requireContext(), "Update started!", Toast.LENGTH_SHORT).show(); loadUpdates() }
                        .onFailure { Toast.makeText(requireContext(), "Failed: ${it.message}", Toast.LENGTH_LONG).show() }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmSkip(entity: UpdateEntity) {
        AlertDialog.Builder(requireContext())
            .setTitle("Skip Update")
            .setMessage("Skip ${entity.name} v${entity.latestVersion}?")
            .setPositiveButton("Skip") { _, _ ->
                lifecycleScope.launch {
                    api.skipUpdate(entity.entityId)
                        .onSuccess { Toast.makeText(requireContext(), "Update skipped", Toast.LENGTH_SHORT).show(); loadUpdates() }
                        .onFailure { Toast.makeText(requireContext(), "Failed: ${it.message}", Toast.LENGTH_LONG).show() }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showReleaseNotes(entity: UpdateEntity) {
        val notes = entity.releaseNotes.ifEmpty { "No release notes available." }
        AlertDialog.Builder(requireContext())
            .setTitle("${entity.name} Release Notes")
            .setMessage(notes)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showLoading(loading: Boolean) {
        progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        recyclerView.visibility = if (loading) View.GONE else View.VISIBLE
    }
}

class UpdatesAdapter(
    private val entities: List<UpdateEntity>,
    private val api: HomeAssistantApi,
    private val onInstall: (UpdateEntity) -> Unit,
    private val onSkip: (UpdateEntity) -> Unit,
    private val onViewNotes: (UpdateEntity) -> Unit,
    private val onOpenUrl: (String) -> Unit
) : RecyclerView.Adapter<UpdatesAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val nameText: TextView = view.findViewById(R.id.update_name)
        val installedText: TextView = view.findViewById(R.id.installed_version)
        val latestText: TextView = view.findViewById(R.id.latest_version)
        val statusBadge: TextView = view.findViewById(R.id.status_badge)
        val installButton: Button = view.findViewById(R.id.install_button)
        val skipButton: Button = view.findViewById(R.id.skip_button)
        val notesButton: Button = view.findViewById(R.id.notes_button)
        val autoUpdateText: TextView = view.findViewById(R.id.auto_update_text)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_update, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val entity = entities[position]
        holder.nameText.text = entity.name
        holder.installedText.text = "Installed: ${entity.installedVersion.ifEmpty { "Unknown" }}"
        holder.latestText.text = "Latest: ${entity.latestVersion.ifEmpty { "Unknown" }}"
        holder.autoUpdateText.text = if (entity.autoUpdate) "🔁 Auto-update enabled" else ""
        holder.autoUpdateText.visibility = if (entity.autoUpdate) View.VISIBLE else View.GONE

        if (entity.inProgress) {
            holder.statusBadge.text = "⏳ Installing..."
            holder.statusBadge.setBackgroundResource(R.drawable.badge_warning)
        } else if (entity.updateAvailable) {
            holder.statusBadge.text = "⬆ Update Available"
            holder.statusBadge.setBackgroundResource(R.drawable.badge_update)
        } else {
            holder.statusBadge.text = "✅ Up to date"
            holder.statusBadge.setBackgroundResource(R.drawable.badge_ok)
        }

        holder.installButton.visibility = if (entity.updateAvailable && !entity.inProgress) View.VISIBLE else View.GONE
        holder.skipButton.visibility = if (entity.updateAvailable && !entity.inProgress) View.VISIBLE else View.GONE
        holder.notesButton.visibility = if (entity.releaseNotes.isNotEmpty() || entity.releaseUrl.isNotEmpty()) View.VISIBLE else View.GONE

        holder.installButton.setOnClickListener { onInstall(entity) }
        holder.skipButton.setOnClickListener { onSkip(entity) }
        holder.notesButton.setOnClickListener {
            if (entity.releaseNotes.isNotEmpty()) onViewNotes(entity)
            else if (entity.releaseUrl.isNotEmpty()) onOpenUrl(entity.releaseUrl)
        }
    }

    override fun getItemCount() = entities.size
}
