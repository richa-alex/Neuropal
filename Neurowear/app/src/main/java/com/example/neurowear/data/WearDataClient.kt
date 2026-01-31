package com.example.neurowear.data

import kotlinx.coroutines.flow.StateFlow

/**
 * Interface for managing communication between watch and phone apps
 */
interface WearDataClient {
    val wearData: StateFlow<WearAppData?>
    val connectionState: StateFlow<ConnectionState>
    
    suspend fun requestDataFromPhone()
    suspend fun completeTask(taskId: String, conceptId: String): Result<Unit>
    suspend fun triggerEmergencyOnPhone(): Result<Unit>
    fun startListening()
    fun stopListening()
}