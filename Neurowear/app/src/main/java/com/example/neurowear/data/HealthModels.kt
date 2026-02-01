package com.example.neurowear.data

import java.time.LocalDateTime

/**
 * Health data models for Wear OS direct sensor collection
 */

data class WearHealthData(
    val heartRate: HeartRateData = HeartRateData(),
    val steps: StepsData = StepsData(),
    val sleep: SleepData = SleepData(),
    val lastUpdated: LocalDateTime = LocalDateTime.now(),
    val isCollecting: Boolean = false,
    val lastFirebaseSync: LocalDateTime? = null,
    val lastFirebaseRecord: FirebaseHealthRecord? = null
)

data class HeartRateData(
    val currentBpm: Double = 0.0,
    val averageBpm: Double = 0.0,
    val maxBpm: Double = 0.0,
    val minBpm: Double = 0.0,
    val lastMeasurement: LocalDateTime? = null,
    val isActive: Boolean = false
)

data class StepsData(
    val dailySteps: Long = 0L,
    val stepGoal: Int = 10000,
    val lastUpdate: LocalDateTime? = null,
    val isActive: Boolean = false
)

data class SleepData(
    val totalSleepMinutes: Long = 0L,
    val sleepQuality: String = "Unknown",
    val lastSleepStart: LocalDateTime? = null,
    val lastSleepEnd: LocalDateTime? = null,
    val isSystemData: Boolean = false, // true if from system, false if synthetic
    val lastUpdate: LocalDateTime? = null
)

/**
 * Firebase health record structure (matches main app)
 */
data class FirebaseHealthRecord(
    val userId: String = "",
    val timestamp: String = "",
    val steps: Long = 0L,
    val stepsGoal: Int = 10000,
    val heartRateAvg: Double = 0.0,
    val heartRateMax: Double = 0.0,
    val heartRateMin: Double = 0.0,
    val sleepTotal: Long = 0L,
    val source: String = "wear_os" // Identify data source
)

/**
 * Health collection status
 */
enum class HealthCollectionStatus {
    STOPPED,
    STARTING,
    COLLECTING,
    ERROR,
    PERMISSION_DENIED
}

/**
 * Health permission status
 */
data class HealthPermissions(
    val bodySensors: Boolean = false,
    val activityRecognition: Boolean = false,
    val allGranted: Boolean = false
)