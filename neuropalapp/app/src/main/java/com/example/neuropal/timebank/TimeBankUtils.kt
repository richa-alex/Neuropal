package com.example.neuropal.timebank

import com.example.neuropal.models.TimeBank
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

object TimeBankUtils {
    
    /**
     * Calculate time bank minutes earned from task completion
     * Earned at multiples of 5, based on task duration
     */
    fun calculateEarnedMinutes(
        startTime: String?,
        endTime: String?,
        isDaily: Boolean = false
    ): Int {
        if (startTime == null || endTime == null) {
            // Default rewards for tasks without specific times
            return if (isDaily) 10 else 15
        }
        
        return try {
            val start = if (isDaily) {
                // For daily tasks, parse as HH:mm format
                val time = LocalDateTime.parse("2024-01-01T$startTime:00")
                time.hour * 60 + time.minute
            } else {
                // For scheduled tasks, parse as ISO format
                val dateTime = LocalDateTime.parse(startTime)
                dateTime.hour * 60 + dateTime.minute
            }
            
            val end = if (isDaily) {
                val time = LocalDateTime.parse("2024-01-01T$endTime:00")
                time.hour * 60 + time.minute
            } else {
                val dateTime = LocalDateTime.parse(endTime)
                dateTime.hour * 60 + dateTime.minute
            }
            
            val durationMinutes = if (end > start) end - start else (24 * 60) - start + end
            
            // Round to nearest multiple of 5, with minimum of 5 minutes
            val earnedMinutes = ((durationMinutes * 0.5).roundToInt() / 5) * 5
            maxOf(5, earnedMinutes)
            
        } catch (e: Exception) {
            // Fallback to default values
            if (isDaily) 10 else 15
        }
    }
    
    /**
     * Award time bank minutes for task completion
     */
    suspend fun awardMinutes(
        db: FirebaseFirestore,
        userId: String,
        minutes: Int,
        reason: String = "Task completion"
    ): Boolean {
        return try {
            val timeBankRef = db.collection("users").document(userId)
                .collection("time_bank").document("current")
            
            db.runTransaction { transaction ->
                val snapshot = transaction.get(timeBankRef)
                val currentTimeBank = if (snapshot.exists()) {
                    TimeBank(
                        userId = userId,
                        totalMinutes = snapshot.getLong("totalMinutes")?.toInt() ?: 0,
                        earnedToday = snapshot.getLong("earnedToday")?.toInt() ?: 0,
                        spentToday = snapshot.getLong("spentToday")?.toInt() ?: 0,
                        lastUpdated = snapshot.getString("lastUpdated") ?: ""
                    )
                } else {
                    TimeBank(userId = userId, totalMinutes = 0, lastUpdated = "")
                }
                
                val updatedTimeBank = currentTimeBank.copy(
                    totalMinutes = currentTimeBank.totalMinutes + minutes,
                    earnedToday = currentTimeBank.earnedToday + minutes,
                    lastUpdated = System.currentTimeMillis().toString()
                )
                
                transaction.set(timeBankRef, mapOf(
                    "userId" to updatedTimeBank.userId,
                    "totalMinutes" to updatedTimeBank.totalMinutes,
                    "earnedToday" to updatedTimeBank.earnedToday,
                    "spentToday" to updatedTimeBank.spentToday,
                    "lastUpdated" to updatedTimeBank.lastUpdated
                ))
                
                // Log the transaction
                val transactionData = mapOf(
                    "userId" to userId,
                    "type" to "earned",
                    "amount" to minutes,
                    "reason" to reason,
                    "timestamp" to System.currentTimeMillis().toString(),
                    "balanceAfter" to updatedTimeBank.totalMinutes
                )
                
                transaction.set(
                    db.collection("users").document(userId)
                        .collection("time_bank_transactions")
                        .document(),
                    transactionData
                )
            }.await()
            
            true
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * Spend time bank minutes (for app unblocking)
     */
    suspend fun spendMinutes(
        db: FirebaseFirestore,
        userId: String,
        minutes: Int,
        reason: String = "App unblock"
    ): Boolean {
        return try {
            val timeBankRef = db.collection("users").document(userId)
                .collection("time_bank").document("current")
            
            var success = false
            
            db.runTransaction { transaction ->
                val snapshot = transaction.get(timeBankRef)
                val currentTimeBank = if (snapshot.exists()) {
                    TimeBank(
                        userId = userId,
                        totalMinutes = snapshot.getLong("totalMinutes")?.toInt() ?: 0,
                        earnedToday = snapshot.getLong("earnedToday")?.toInt() ?: 0,
                        spentToday = snapshot.getLong("spentToday")?.toInt() ?: 0,
                        lastUpdated = snapshot.getString("lastUpdated") ?: ""
                    )
                } else {
                    TimeBank(userId = userId, totalMinutes = 0, lastUpdated = "")
                }
                
                if (currentTimeBank.totalMinutes >= minutes) {
                    val updatedTimeBank = currentTimeBank.copy(
                        totalMinutes = currentTimeBank.totalMinutes - minutes,
                        spentToday = currentTimeBank.spentToday + minutes,
                        lastUpdated = System.currentTimeMillis().toString()
                    )
                    
                    transaction.set(timeBankRef, mapOf(
                        "userId" to updatedTimeBank.userId,
                        "totalMinutes" to updatedTimeBank.totalMinutes,
                        "earnedToday" to updatedTimeBank.earnedToday,
                        "spentToday" to updatedTimeBank.spentToday,
                        "lastUpdated" to updatedTimeBank.lastUpdated
                    ))
                    
                    // Log the transaction
                    val transactionData = mapOf(
                        "userId" to userId,
                        "type" to "spent",
                        "amount" to minutes,
                        "reason" to reason,
                        "timestamp" to System.currentTimeMillis().toString(),
                        "balanceAfter" to updatedTimeBank.totalMinutes
                    )
                    
                    transaction.set(
                        db.collection("users").document(userId)
                            .collection("time_bank_transactions")
                            .document(),
                        transactionData
                    )
                    
                    success = true
                } else {
                    success = false
                }
            }.await()
            
            success
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * Get current time bank balance
     */
    suspend fun getCurrentBalance(
        db: FirebaseFirestore,
        userId: String
    ): TimeBank {
        return try {
            val doc = db.collection("users").document(userId)
                .collection("time_bank").document("current")
                .get().await()
            
            if (doc.exists()) {
                TimeBank(
                    userId = userId,
                    totalMinutes = doc.getLong("totalMinutes")?.toInt() ?: 0,
                    earnedToday = doc.getLong("earnedToday")?.toInt() ?: 0,
                    spentToday = doc.getLong("spentToday")?.toInt() ?: 0,
                    lastUpdated = doc.getString("lastUpdated") ?: ""
                )
            } else {
                TimeBank(userId = userId, totalMinutes = 0, lastUpdated = "")
            }
        } catch (e: Exception) {
            TimeBank(userId = userId, totalMinutes = 0, lastUpdated = "")
        }
    }
    
    /**
     * Reset daily counters (should be called daily)
     */
    suspend fun resetDailyCounters(
        db: FirebaseFirestore,
        userId: String
    ): Boolean {
        return try {
            val timeBankRef = db.collection("users").document(userId)
                .collection("time_bank").document("current")
            
            db.runTransaction { transaction ->
                val snapshot = transaction.get(timeBankRef)
                if (snapshot.exists()) {
                    transaction.update(timeBankRef, mapOf(
                        "earnedToday" to 0,
                        "spentToday" to 0,
                        "lastUpdated" to System.currentTimeMillis().toString()
                    ))
                }
            }.await()
            
            true
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * Get time bank transaction history
     */
    suspend fun getTransactionHistory(
        db: FirebaseFirestore,
        userId: String,
        limit: Int = 20
    ): List<Map<String, Any>> {
        return try {
            val query = db.collection("users").document(userId)
                .collection("time_bank_transactions")
                .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(limit.toLong())
                .get().await()
            
            query.documents.mapNotNull { doc ->
                doc.data
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}