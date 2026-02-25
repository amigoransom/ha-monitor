package com.homeassistant.app.api

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.*

class HomeAssistantApi(context: Context) {

    private val prefs = context.getSharedPreferences("ha_prefs", Context.MODE_PRIVATE)

    private val baseUrl: String
        get() = prefs.getString("ha_url", "")?.trimEnd('/') ?: ""

    private val token: String
        get() = prefs.getString("ha_token", "") ?: ""

    private val trustAllCerts: Boolean
        get() = prefs.getBoolean("trust_self_signed", false)

    /** Generic GET request to HA REST API */
    suspend fun get(path: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val url = URL("$baseUrl/api$path")
            val conn = openConnection(url)
            conn.requestMethod = "GET"
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Content-Type", "application/json")
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000

            val code = conn.responseCode
            val body = if (code in 200..299) {
                conn.inputStream.bufferedReader().readText()
            } else {
                conn.errorStream?.bufferedReader()?.readText() ?: "HTTP $code"
            }
            conn.disconnect()

            if (code in 200..299) Result.success(body)
            else Result.failure(Exception("HTTP $code: $body"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** POST request */
    suspend fun post(path: String, body: String = ""): Result<String> = withContext(Dispatchers.IO) {
        try {
            val url = URL("$baseUrl/api$path")
            val conn = openConnection(url)
            conn.requestMethod = "POST"
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Content-Type", "application/json")
            conn.doOutput = true
            conn.connectTimeout = 10_000
            conn.readTimeout = 30_000
            if (body.isNotEmpty()) {
                conn.outputStream.write(body.toByteArray())
            }

            val code = conn.responseCode
            val response = if (code in 200..299) {
                conn.inputStream.bufferedReader().readText()
            } else {
                conn.errorStream?.bufferedReader()?.readText() ?: "HTTP $code"
            }
            conn.disconnect()

            if (code in 200..299) Result.success(response)
            else Result.failure(Exception("HTTP $code: $response"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun openConnection(url: URL): HttpURLConnection {
        return if (url.protocol == "https" && trustAllCerts) {
            val sslContext = SSLContext.getInstance("TLS")
            sslContext.init(null, arrayOf<TrustManager>(object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
                override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
            }), SecureRandom())
            val conn = url.openConnection() as HttpsURLConnection
            conn.sslSocketFactory = sslContext.socketFactory
            conn.hostnameVerifier = HostnameVerifier { _, _ -> true }
            conn
        } else {
            url.openConnection() as HttpURLConnection
        }
    }

    // ── Energy ────────────────────────────────────────────────────────────────

    suspend fun getEnergyStates(): Result<List<EnergyEntity>> {
        val result = get("/states")
        return result.map { json ->
            val arr = JSONArray(json)
            val energyEntities = mutableListOf<EnergyEntity>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val entityId = obj.optString("entity_id")
                val state = obj.optString("state")
                val attrs = obj.optJSONObject("attributes")

                // Include sensor entities with energy-related unit of measurement
                val unit = attrs?.optString("unit_of_measurement") ?: ""
                val friendlyName = attrs?.optString("friendly_name") ?: entityId
                val deviceClass = attrs?.optString("device_class") ?: ""

                if (isEnergyEntity(unit, deviceClass, entityId)) {
                    val value = state.toDoubleOrNull()
                    if (value != null) {
                        energyEntities.add(
                            EnergyEntity(
                                entityId = entityId,
                                name = friendlyName,
                                state = value,
                                unit = unit,
                                deviceClass = deviceClass
                            )
                        )
                    }
                }
            }
            energyEntities.sortedBy { it.name }
        }
    }

    private fun isEnergyEntity(unit: String, deviceClass: String, entityId: String): Boolean {
        val energyUnits = setOf("kWh", "Wh", "W", "kW", "MWh", "A", "V", "VA", "var")
        val energyClasses = setOf("energy", "power", "current", "voltage", "apparent_power", "reactive_power")
        return unit in energyUnits || deviceClass in energyClasses ||
                entityId.contains("energy") || entityId.contains("power") ||
                entityId.contains("consumption") || entityId.contains("kwh")
    }

    // ── Updates ───────────────────────────────────────────────────────────────

    suspend fun getUpdates(): Result<List<UpdateEntity>> {
        val result = get("/states")
        return result.map { json ->
            val arr = JSONArray(json)
            val updates = mutableListOf<UpdateEntity>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val entityId = obj.optString("entity_id")
                if (!entityId.startsWith("update.")) continue

                val state = obj.optString("state")
                val attrs = obj.optJSONObject("attributes")
                val name = attrs?.optString("friendly_name") ?: entityId
                val installedVersion = attrs?.optString("installed_version") ?: ""
                val latestVersion = attrs?.optString("latest_version") ?: ""
                val releaseNotes = attrs?.optString("release_notes") ?: ""
                val releaseUrl = attrs?.optString("release_url") ?: ""
                val skipped = attrs?.optString("skipped_version") ?: ""
                val autoUpdate = attrs?.optBoolean("auto_update") ?: false
                val inProgress = attrs?.optBoolean("in_progress") ?: false

                updates.add(
                    UpdateEntity(
                        entityId = entityId,
                        name = name,
                        updateAvailable = state == "on",
                        installedVersion = installedVersion,
                        latestVersion = latestVersion,
                        releaseNotes = releaseNotes,
                        releaseUrl = releaseUrl,
                        skippedVersion = skipped,
                        autoUpdate = autoUpdate,
                        inProgress = inProgress
                    )
                )
            }
            updates.sortedWith(compareByDescending<UpdateEntity> { it.updateAvailable }.thenBy { it.name })
        }
    }

    suspend fun installUpdate(entityId: String): Result<String> {
        val body = JSONObject().apply {
            put("entity_id", entityId)
        }.toString()
        return post("/services/update/install", body)
    }

    suspend fun skipUpdate(entityId: String): Result<String> {
        val body = JSONObject().apply {
            put("entity_id", entityId)
        }.toString()
        return post("/services/update/skip", body)
    }

    // ── Health Check ──────────────────────────────────────────────────────────

    suspend fun checkConnection(): Result<String> = get("")
}

data class EnergyEntity(
    val entityId: String,
    val name: String,
    val state: Double,
    val unit: String,
    val deviceClass: String
)

data class UpdateEntity(
    val entityId: String,
    val name: String,
    val updateAvailable: Boolean,
    val installedVersion: String,
    val latestVersion: String,
    val releaseNotes: String,
    val releaseUrl: String,
    val skippedVersion: String,
    val autoUpdate: Boolean,
    val inProgress: Boolean
)
