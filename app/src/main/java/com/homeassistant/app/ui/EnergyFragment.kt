package com.homeassistant.app.ui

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
import com.homeassistant.app.api.EnergyEntity
import com.homeassistant.app.api.HomeAssistantApi
import kotlinx.coroutines.launch

class EnergyFragment : Fragment() {

    private lateinit var api: HomeAssistantApi
    private lateinit var recyclerView: RecyclerView
    private lateinit var progressBar: ProgressBar
    private lateinit var errorText: TextView
    private lateinit var refreshButton: Button
    private lateinit var totalText: TextView
    private lateinit var filterSpinner: Spinner

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return inflater.inflate(R.layout.fragment_energy, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        api = HomeAssistantApi(requireContext())

        recyclerView = view.findViewById(R.id.energy_recycler)
        progressBar = view.findViewById(R.id.progress_bar)
        errorText = view.findViewById(R.id.error_text)
        refreshButton = view.findViewById(R.id.refresh_button)
        totalText = view.findViewById(R.id.total_energy_text)
        filterSpinner = view.findViewById(R.id.filter_spinner)

        recyclerView.layoutManager = LinearLayoutManager(requireContext())

        val filterOptions = arrayOf("All", "Energy (kWh)", "Power (W/kW)", "Voltage (V)", "Current (A)")
        filterSpinner.adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, filterOptions)

        refreshButton.setOnClickListener { loadEnergy() }
        filterSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                (recyclerView.adapter as? EnergyAdapter)?.setFilter(filterOptions[position])
            }
            override fun onNothingSelected(parent: AdapterView<*>) {}
        }

        loadEnergy()
    }

    private fun loadEnergy() {
        showLoading(true)
        lifecycleScope.launch {
            val result = api.getEnergyStates()
            showLoading(false)
            result.onSuccess { entities ->
                errorText.visibility = View.GONE
                val adapter = EnergyAdapter(entities)
                recyclerView.adapter = adapter
                updateTotals(entities)
            }.onFailure { e ->
                errorText.text = "Error: ${e.message}"
                errorText.visibility = View.VISIBLE
            }
        }
    }

    private fun updateTotals(entities: List<EnergyEntity>) {
        val kwhTotal = entities.filter { it.unit == "kWh" }.sumOf { it.state }
        val wTotal = entities.filter { it.unit == "W" }.sumOf { it.state }
        val kwTotal = entities.filter { it.unit == "kW" }.sumOf { it.state }
        val sb = StringBuilder()
        if (kwhTotal > 0) sb.append("Total Energy: %.2f kWh".format(kwhTotal))
        if (wTotal > 0) { if (sb.isNotEmpty()) sb.append("  •  "); sb.append("Total Power: %.1f W".format(wTotal)) }
        if (kwTotal > 0) { if (sb.isNotEmpty()) sb.append("  •  "); sb.append("%.2f kW".format(kwTotal)) }
        totalText.text = if (sb.isEmpty()) "No energy data" else sb.toString()
    }

    private fun showLoading(loading: Boolean) {
        progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        recyclerView.visibility = if (loading) View.GONE else View.VISIBLE
    }
}

class EnergyAdapter(private val allEntities: List<EnergyEntity>) : RecyclerView.Adapter<EnergyAdapter.ViewHolder>() {

    private var filtered = allEntities.toMutableList()

    fun setFilter(option: String) {
        filtered = when (option) {
            "Energy (kWh)" -> allEntities.filter { it.unit in listOf("kWh", "Wh", "MWh") }.toMutableList()
            "Power (W/kW)" -> allEntities.filter { it.unit in listOf("W", "kW") }.toMutableList()
            "Voltage (V)" -> allEntities.filter { it.unit == "V" }.toMutableList()
            "Current (A)" -> allEntities.filter { it.unit == "A" }.toMutableList()
            else -> allEntities.toMutableList()
        }
        notifyDataSetChanged()
    }

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val nameText: TextView = view.findViewById(R.id.entity_name)
        val valueText: TextView = view.findViewById(R.id.entity_value)
        val unitText: TextView = view.findViewById(R.id.entity_unit)
        val progressBar: ProgressBar = view.findViewById(R.id.power_bar)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_energy, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val entity = filtered[position]
        holder.nameText.text = entity.name
        holder.valueText.text = "%.2f".format(entity.state)
        holder.unitText.text = entity.unit

        // Show relative progress for power values
        if (entity.unit in listOf("W", "kW")) {
            holder.progressBar.visibility = View.VISIBLE
            val maxInList = filtered.filter { it.unit == entity.unit }.maxOfOrNull { it.state } ?: 1.0
            holder.progressBar.progress = if (maxInList > 0) ((entity.state / maxInList) * 100).toInt() else 0
        } else {
            holder.progressBar.visibility = View.GONE
        }
    }

    override fun getItemCount() = filtered.size
}
