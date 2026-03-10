package com.igino.pebblehealthcompanion

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.getpebble.android.kit.PebbleKit
import com.getpebble.android.kit.util.PebbleDictionary
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private val PREFS_NAME = "PebbleHealthPrefs"
    private val PEBBLE_APP_UUID = UUID.fromString("359b47c2-1ba9-11f1-b599-24b6fdfdf126")

    private val KEY_LAST_SENT = 110
    private val KEY_UPLOAD_DONE = 130
    private val KEY_UPLOAD_START = 140
    private val KEY_DATA_KEY = 210
    private val KEY_DATA_LINE = 220

    private lateinit var statusText: TextView
    private lateinit var stepChart: HealthChartView
    private lateinit var sleepChart: HealthChartView
    private lateinit var resetButton: Button

    private var dataReceiver: PebbleKit.PebbleDataReceiver? = null
    
    private var lastSavedTsEpoch: Long = 0
    private val dailySteps = mutableMapOf<String, Int>()
    private val dailySleep = mutableMapOf<String, Int>()
    private val dailyDeepSleep = mutableMapOf<String, Int>()
    
    private var minutesSyncedInSession = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        stepChart = findViewById(R.id.stepChart)
        sleepChart = findViewById(R.id.sleepChart)
        resetButton = findViewById(R.id.resetButton)

        stepChart.setup("Passi Settimanali", "#4CAF50", "Passi")
        sleepChart.setup("Sonno Settimanale", "#2196F3", "Ore", isSleep = true)

        resetButton.setOnClickListener { showResetConfirmation() }

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        lastSavedTsEpoch = prefs.getLong("last_ts_epoch", 0L)
        
        loadLocalData()
        statusText.setOnClickListener { sendReadySignal() }
        checkPermissions()
    }

    private fun showResetConfirmation() {
        AlertDialog.Builder(this)
            .setTitle("Resetta Dati")
            .setMessage("Vuoi eliminare tutti i dati locali e riscaricare tutto dalla memoria del Pebble?")
            .setPositiveButton("Sì, Resetta") { _, _ -> resetAndSyncAll() }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun resetAndSyncAll() {
        // 1. Pulisci memoria RAM
        dailySteps.clear()
        dailySleep.clear()
        dailyDeepSleep.clear()
        lastSavedTsEpoch = 0
        minutesSyncedInSession = 0

        // 2. Pulisci disco (SharedPreferences)
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()

        // 3. Aggiorna Grafici (vuoti)
        stepChart.setData(emptyList(), emptyList())
        sleepChart.setData(emptyList(), emptyList(), emptyList())

        // 4. Forza il Pebble a ignorare il suo bookmark locale inviando 0
        if (PebbleKit.isWatchConnected(applicationContext)) {
            PebbleKit.startAppOnPebble(applicationContext, PEBBLE_APP_UUID)
            val dict = PebbleDictionary()
            dict.addUint32(KEY_LAST_SENT, 1) // Usiamo 1 per indicare un reset forzato
            PebbleKit.sendDataToPebble(applicationContext, PEBBLE_APP_UUID, dict)
            statusText.text = "Reset inviato. Riscaricamento..."
        }
    }

    private fun loadLocalData() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        dailySteps.clear()
        dailySteps.putAll(parseMap(prefs.getString("steps_history_map", "") ?: ""))
        dailySleep.clear()
        dailySleep.putAll(parseMap(prefs.getString("sleep_history_map", "") ?: ""))
        dailyDeepSleep.clear()
        dailyDeepSleep.putAll(parseMap(prefs.getString("deep_sleep_history_map", "") ?: ""))

        stepChart.setData(dailySteps.values.toList(), dailySteps.keys.toList())
        sleepChart.setData(dailySleep.values.toList(), dailySleep.keys.toList(), dailyDeepSleep.values.toList())

        val ts = prefs.getString("last_ts", "")
        if (!ts.isNullOrEmpty()) statusText.text = "Ultimo Sync: $ts"
    }

    private fun processMinuteData(tsEpoch: Long, tsStr: String, steps: Int, sleepVal: Int) {
        if (tsEpoch <= lastSavedTsEpoch) return

        val dateKey = if (tsStr.length >= 10) tsStr.substring(0, 10) else "unknown"

        dailySteps[dateKey] = (dailySteps[dateKey] ?: 0) + steps
        if (sleepVal > 0) {
            dailySleep[dateKey] = (dailySleep[dateKey] ?: 0) + 1
            if (sleepVal == 2) {
                dailyDeepSleep[dateKey] = (dailyDeepSleep[dateKey] ?: 0) + 1
            }
        }
        
        lastSavedTsEpoch = tsEpoch
        minutesSyncedInSession++
        
        if (minutesSyncedInSession % 50 == 0) {
            saveAllDataToPrefs(tsStr)
        }
    }

    private fun saveAllDataToPrefs(finalTsStr: String) {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
            putLong("last_ts_epoch", lastSavedTsEpoch)
            putString("last_ts", finalTsStr)
            putString("steps_history_map", formatMap(dailySteps))
            putString("sleep_history_map", formatMap(dailySleep))
            putString("deep_sleep_history_map", formatMap(dailyDeepSleep))
            apply()
        }
    }

    private fun parseMap(str: String): MutableMap<String, Int> {
        val map = mutableMapOf<String, Int>()
        if (str.isNotEmpty()) {
            str.split(",").forEach { pair ->
                val parts = pair.split(":")
                if (parts.size == 2) map[parts[0]] = parts[1].toIntOrNull() ?: 0
            }
        }
        return map.toSortedMap()
    }

    private fun formatMap(map: Map<String, Int>): String {
        return map.keys.sorted().takeLast(14).joinToString(",") { "$it:${map[it]}" }
    }

    private fun sendReadySignal() {
        if (PebbleKit.isWatchConnected(applicationContext)) {
            PebbleKit.startAppOnPebble(applicationContext, PEBBLE_APP_UUID)
            val dict = PebbleDictionary()
            dict.addUint32(KEY_LAST_SENT, lastSavedTsEpoch.toInt())
            PebbleKit.sendDataToPebble(applicationContext, PEBBLE_APP_UUID, dict)
            runOnUiThread { statusText.text = "Sync..." }
        }
    }

    private fun checkPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val permissions = arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            if (permissions.any { ActivityCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }) {
                ActivityCompat.requestPermissions(this, permissions, 1)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        dataReceiver = object : PebbleKit.PebbleDataReceiver(PEBBLE_APP_UUID) {
            override fun receiveData(context: Context, transactionId: Int, data: PebbleDictionary) {
                PebbleKit.sendAckToPebble(applicationContext, transactionId)

                data.getInteger(KEY_UPLOAD_START)?.let { 
                    minutesSyncedInSession = 0
                    return
                }

                if (data.getInteger(KEY_UPLOAD_DONE) != null) {
                    val lastKey = data.getInteger(KEY_UPLOAD_DONE)?.toInt() ?: 0
                    saveAllDataToPrefs(statusText.text.toString().replace("Sync: ", ""))
                    val ackDict = PebbleDictionary()
                    ackDict.addUint32(KEY_UPLOAD_DONE, lastKey)
                    PebbleKit.sendDataToPebble(applicationContext, PEBBLE_APP_UUID, ackDict)
                    runOnUiThread { loadLocalData() }
                    return
                }

                val minuteKey = data.getInteger(KEY_DATA_KEY)
                val rawLine = data.getString(KEY_DATA_LINE)

                if (minuteKey != null && rawLine != null) {
                    val parts = rawLine.split(",")
                    if (parts.size >= 4) {
                        processMinuteData(minuteKey * 60L, parts[0].trim(), parts[1].trim().toIntOrNull() ?: 0, parts[2].trim().toIntOrNull() ?: 0)
                        runOnUiThread { statusText.text = "Sync: ${parts[0].trim()}" }
                    }
                }
            }
        }
        PebbleKit.registerReceivedDataHandler(this, dataReceiver)
    }

    override fun onPause() {
        super.onPause()
        dataReceiver?.let { try { unregisterReceiver(it) } catch (e: Exception) {} }
    }
}
