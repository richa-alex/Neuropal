package com.example.neurowear.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString

/**
 * Manages offline data persistence for the Wear OS app
 */
class OfflineDataManager(context: Context) {
    
    private val sharedPreferences: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME, Context.MODE_PRIVATE
    )
    
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    
    companion object {
        private const val TAG = "OfflineDataManager"
        private const val PREFS_NAME = "neuropal_wear_offline_data"
        private const val KEY_WEAR_DATA = "wear_data"
        private const val KEY_LAST_UPDATED = "last_updated"
        private const val KEY_PHONE_APP_AVAILABLE = "phone_app_available"
    }
    
    /**
     * Save wear data for offline access
     */
    fun saveWearData(wearData: WearAppData) {
        try {
            val jsonString = json.encodeToString(wearData)
            sharedPreferences.edit()
                .putString(KEY_WEAR_DATA, jsonString)
                .putLong(KEY_LAST_UPDATED, System.currentTimeMillis())
                .putBoolean(KEY_PHONE_APP_AVAILABLE, true)
                .apply()
            
            Log.d(TAG, "Wear data saved for offline access")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save wear data", e)
        }
    }
    
    /**
     * Load last known wear data for offline mode
     */
    fun loadLastKnownData(): WearAppData? {
        return try {
            val jsonString = sharedPreferences.getString(KEY_WEAR_DATA, null)
            if (jsonString != null) {
                json.decodeFromString<WearAppData>(jsonString)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load offline data", e)
            null
        }
    }
    
    /**
     * Get the timestamp of last successful data update
     */
    fun getLastUpdatedTimestamp(): Long {
        return sharedPreferences.getLong(KEY_LAST_UPDATED, 0L)
    }
    
    /**
     * Check if phone app was previously available
     */
    fun wasPhoneAppAvailable(): Boolean {
        return sharedPreferences.getBoolean(KEY_PHONE_APP_AVAILABLE, false)
    }
    
    /**
     * Mark phone app as unavailable
     */
    fun markPhoneAppUnavailable() {
        sharedPreferences.edit()
            .putBoolean(KEY_PHONE_APP_AVAILABLE, false)
            .apply()
    }
    
    /**
     * Clear all offline data
     */
    fun clearOfflineData() {
        sharedPreferences.edit().clear().apply()
        Log.d(TAG, "Offline data cleared")
    }
    
    /**
     * Check if offline data is stale (older than threshold)
     */
    fun isDataStale(thresholdMs: Long = 300000L): Boolean { // 5 minutes default
        val lastUpdated = getLastUpdatedTimestamp()
        return lastUpdated == 0L || (System.currentTimeMillis() - lastUpdated) > thresholdMs
    }
}