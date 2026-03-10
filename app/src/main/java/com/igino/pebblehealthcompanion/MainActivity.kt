package com.igino.pebblehealthcompanion

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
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
    
    private val KEY_DAY_DATE = 310
    private val KEY_DAY_STEPS = 320
    private val KEY_DAY_SLEEP = 330
    private val KEY_DAY_DEEP = 340

    private lateinit var statusText: TextView
    private lateinit var stepChart: HealthChartView
    private lateinit var sleepChart: HealthChartView
    private lateinit var resetButton: Button

    private var dataReceiver: PebbleKit.PebbleDataReceiver? = null
    
    private var lastSavedTsEpoch: Long = 0
    private val dailySteps = mutableMapOf<String, Int>()
    private val dailySleep = mutableMapOf<String, Int>()
    private val dailyDeepSleep = mutableMapOf<String, Int>()
    
    // Set per evitare di sommare i minuti ai totali già ricevuti ufficialmente
    private val authoritativeDays = mutableSetOf<String>()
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

        initFromPrefs()
        updateCharts()
        
        statusText.setOnClickListener { sendReadySignal() }
        checkPermissions()
    }

    private fun showResetConfirmation() {
        AlertDialog.Builder(this)
            .setTitle("Resetta Dati")
            .setMessage("Vuoi eliminare tutti i dati locali e riscaricare tutto?")
            .setPositiveButton("Sì, Resetta") { _, _ -> resetAndSyncAll() }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun resetAndSyncAll() {
        dailySteps.clear()
        dailySleep.clear()
        dailyDeepSleep.clear()
        authoritativeDays.clear()
        lastSavedTsEpoch = 0
        minutesSyncedInSession = 0
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
        updateCharts()

        if (PebbleKit.isWatchConnected(applicationContext)) {
            val dict = PebbleDictionary()
            dict.addUint32(KEY_LAST_SENT, 1)
            PebbleKit.sendDataToPebble(applicationContext, PEBBLE_APP_UUID, dict)
            statusText.text = "Resetting..."
        }
    }

    private fun initFromPrefs() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        lastSavedTsEpoch = prefs.getLong("last_ts_epoch", 0L)
        dailySteps.clear()
        dailySteps.putAll(parseMap(prefs.getString("steps_history_map", "") ?: ""))
        dailySleep.clear()
        dailySleep.putAll(parseMap(prefs.getString("sleep_history_map", "") ?: ""))
        dailyDeepSleep.clear()
        dailyDeepSleep.putAll(parseMap(prefs.getString("deep_sleep_history_map", "") ?: ""))
    }

    private fun updateCharts() {
        val sortedSteps = dailySteps.toSortedMap()
        val sortedSleep = dailySleep.toSortedMap()
        val sortedDeep = dailyDeepSleep.toSortedMap()

        stepChart.setData(sortedSteps.values.toList(), sortedSteps.keys.toList())
        sleepChart.setData(sortedSleep.values.toList(), sortedSleep.keys.toList(), sortedDeep.values.toList())
    }

    private fun processMinuteData(tsEpoch: Long, tsStr: String, steps: Int, sleepVal: Int) {
        if (tsEpoch <= lastSavedTsEpoch) return
        val dateKey = if (tsStr.length >= 10) tsStr.substring(0, 10) else "unknown"

        // NON sommiamo se abbiamo già ricevuto il totale ufficiale per questo giorno in questa sessione
        if (!authoritativeDays.contains(dateKey)) {
            dailySteps[dateKey] = (dailySteps[dateKey] ?: 0) + steps
            if (sleepVal > 0) {
                dailySleep[dateKey] = (dailySleep[dateKey] ?: 0) + 1
                if (sleepVal == 2) dailyDeepSleep[dateKey] = (dailyDeepSleep[dateKey] ?: 0) + 1
            }
        }
        
        lastSavedTsEpoch = tsEpoch
        minutesSyncedInSession++
        if (minutesSyncedInSession % 100 == 0) saveAllDataToPrefs(tsStr)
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
        return map
    }

    private fun formatMap(map: Map<String, Int>): String {
        val sortedKeys = map.keys.sorted()
        val lastKeys = if (sortedKeys.size > 30) sortedKeys.takeLast(30) else sortedKeys
        val result = StringBuilder()
        for (i in lastKeys.indices) {
            val key = lastKeys[i]
            result.append(key).append(":").append(map[key])
            if (i < lastKeys.size - 1) result.append(",")
        }
        return result.toString()
    }

    private fun sendReadySignal() {
        if (PebbleKit.isWatchConnected(applicationContext)) {
            authoritativeDays.clear() // Reset per la nuova sessione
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

                // I Totali (authoritative)
                data.getString(KEY_DAY_DATE)?.let { date ->
                    val steps = data.getInteger(KEY_DAY_STEPS)?.toInt() ?: 0
                    val sleep = data.getInteger(KEY_DAY_SLEEP)?.toInt() ?: 0
                    val deep = data.getInteger(KEY_DAY_DEEP)?.toInt() ?: 0
                    
                    authoritativeDays.add(date)
                    dailySteps[date] = steps
                    dailySleep[date] = sleep
                    dailyDeepSleep[date] = deep
                    
                    runOnUiThread { 
                        statusText.text = "Dato: $date"
                        updateCharts() 
                    }
                    return
                }

                data.getInteger(KEY_UPLOAD_START)?.let { 
                    minutesSyncedInSession = 0
                    return 
                }

                if (data.getInteger(KEY_UPLOAD_DONE) != null) {
                    val lastKey = data.getInteger(KEY_UPLOAD_DONE)?.toInt() ?: 0
                    saveAllDataToPrefs(statusText.text.toString().replace("Dato: ", ""))
                    val ackDict = PebbleDictionary()
                    ackDict.addUint32(KEY_UPLOAD_DONE, lastKey)
                    PebbleKit.sendDataToPebble(applicationContext, PEBBLE_APP_UUID, ackDict)
                    runOnUiThread { updateCharts() }
                    return
                }

                val minuteKey = data.getInteger(KEY_DATA_KEY)
                val rawLine = data.getString(KEY_DATA_LINE)
                if (minuteKey != null && rawLine != null) {
                    val parts = rawLine.split(",")
                    if (parts.size >= 4) {
                        processMinuteData(minuteKey * 60L, parts[0].trim(), parts[1].trim().toIntOrNull() ?: 0, parts[2].trim().toIntOrNull() ?: 0)
                        runOnUiThread { statusText.text = "Sync: ${parts[0].trim().takeLast(8)}" }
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
