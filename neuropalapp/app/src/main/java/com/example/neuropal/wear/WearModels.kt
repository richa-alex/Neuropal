package com.example.neuropal.wear

import kotlinx.serialization.Serializable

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
data class EmergencyContact(
    val name: String,
    val phoneNumber: String,
    val relationship: String
)

@Serializable
data class WearAppData(
    val currentTask: CurrentTask?,
    val nextTask: NextTask?, // Added next task for "waiting" state
    val emergencyContacts: List<EmergencyContact>,
    val lastUpdated: Long,
    val userId: String
)