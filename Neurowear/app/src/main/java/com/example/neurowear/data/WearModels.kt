package com.example.neurowear.data

import kotlinx.serialization.Serializable

/**
 * Data models shared between phone and watch apps for NeuroPal companion functionality
 */

@Serializable
data class CurrentTask(
    val id: String,
    val title: String,
    val description: String,
    val startTime: String,
    val endTime: String,
    val timeRemaining: Long, // seconds
    val isActive: Boolean,
    val conceptId: String
)

@Serializable
data class EmergencyContact(
    val name: String,
    val phoneNumber: String,
    val relationship: String
)

@Serializable
data class NextTask(
    val id: String,
    val title: String,
    val description: String,
    val startTime: String,
    val endTime: String,
    val timeUntilStart: Long, // seconds until task starts
    val conceptId: String
)

@Serializable
data class WearAppData(
    val currentTask: CurrentTask?,
    val nextTask: NextTask?, // Added next task for "waiting" state
    val emergencyContacts: List<EmergencyContact>,
    val lastUpdated: Long,
    val userId: String
)

/**
 * Connection state for managing communication with phone app
 */
sealed class ConnectionState {
    object Connected : ConnectionState()
    object Disconnected : ConnectionState()
    object Connecting : ConnectionState()
    data class Error(val message: String) : ConnectionState()
}

/**
 * UI state models for different screens
 */
data class HomeScreenState(
    val currentTask: CurrentTask?,
    val connectionState: ConnectionState,
    val lastUpdated: Long?
)

data class TaskScreenState(
    val task: CurrentTask,
    val timeRemaining: Long,
    val isCompleting: Boolean
)

data class EmergencyScreenState(
    val contacts: List<EmergencyContact>,
    val isLoading: Boolean
)