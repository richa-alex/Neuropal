package com.example.neuropal.models

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class BlockedApp(
    val packageName: String,
    val appName: String,
    val blockMode: BlockMode,
    val timesBankCost: Int = 0 // Cost in minutes to unblock
)

enum class BlockMode {
    BLOCK_DURING_TASKS,
    BLOCK_INDEFINITELY,
    UNBLOCK,
    PAY_AND_UNBLOCK
}

@JsonClass(generateAdapter = true)
data class InstalledApp(
    val packageName: String,
    val appName: String,
    val icon: String? = null
)

@JsonClass(generateAdapter = true)
data class TimeBank(
    val userId: String,
    val totalMinutes: Int = 0,
    val earnedToday: Int = 0,
    val spentToday: Int = 0,
    val lastUpdated: String
)