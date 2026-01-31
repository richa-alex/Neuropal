package com.example.neuropal.gamification

import com.example.neuropal.models.UserProgress
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.format.DateTimeFormatter

object GamificationUtils {
    
    /**
     * Award XP to a user and update their progress
     */
    suspend fun awardXP(
        db: FirebaseFirestore,
        userId: String,
        xpAmount: Int,
        reason: String = "Activity completion"
    ): Boolean {
        return try {
            val progressRef = db.collection("users").document(userId)
                .collection("progress").document("current")
            
            db.runTransaction { transaction ->
                val snapshot = transaction.get(progressRef)
                val currentProgress = if (snapshot.exists()) {
                    UserProgress.fromFirestore(userId, snapshot.data ?: emptyMap())
                } else {
                    UserProgress(userId = userId)
                }
                
                val newTotalXP = currentProgress.totalXP + xpAmount
                val newLevel = UserProgress.calculateLevel(newTotalXP)
                val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                
                // Check if this is a new day for streak calculation
                val newStreak = if (currentProgress.lastActivityDate == today) {
                    currentProgress.currentStreak
                } else if (currentProgress.lastActivityDate == LocalDate.now().minusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)) {
                    currentProgress.currentStreak + 1
                } else {
                    1 // Reset streak if more than 1 day gap
                }
                
                val updatedProgress = currentProgress.copy(
                    totalXP = newTotalXP,
                    level = newLevel,
                    currentStreak = newStreak,
                    longestStreak = maxOf(currentProgress.longestStreak, newStreak),
                    lastActivityDate = today,
                    weeklyXP = currentProgress.weeklyXP + xpAmount,
                    monthlyXP = currentProgress.monthlyXP + xpAmount
                )
                
                transaction.set(progressRef, updatedProgress.toFirestore())
                
                // Log the XP transaction
                val xpTransactionData = mapOf(
                    "userId" to userId,
                    "xpAmount" to xpAmount,
                    "reason" to reason,
                    "timestamp" to System.currentTimeMillis().toString(),
                    "totalXPAfter" to newTotalXP,
                    "levelAfter" to newLevel
                )
                
                transaction.set(
                    db.collection("users").document(userId)
                        .collection("xp_transactions")
                        .document(),
                    xpTransactionData
                )
            }.await()
            
            true
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * Check and award achievements based on user progress
     */
    suspend fun checkAndAwardAchievements(
        db: FirebaseFirestore,
        userId: String
    ): List<String> {
        return try {
            val progressDoc = db.collection("users").document(userId)
                .collection("progress").document("current").get().await()
            
            if (!progressDoc.exists()) return emptyList()
            
            val progress = UserProgress.fromFirestore(userId, progressDoc.data ?: emptyMap())
            val newAchievements = mutableListOf<String>()
            
            // Check various achievement conditions
            val achievementChecks = mapOf(
                "first_task" to (progress.totalXP >= 10),
                "streak_7" to (progress.currentStreak >= 7),
                "level_5" to (progress.level >= 5),
                "xp_100" to (progress.totalXP >= 100),
                "xp_500" to (progress.totalXP >= 500),
                "xp_1000" to (progress.totalXP >= 1000),
                "streak_30" to (progress.currentStreak >= 30),
                "level_10" to (progress.level >= 10)
            )
            
            achievementChecks.forEach { (achievementId, condition) ->
                if (condition && !progress.achievements.contains(achievementId)) {
                    newAchievements.add(achievementId)
                }
            }
            
            // Update achievements if any new ones were earned
            if (newAchievements.isNotEmpty()) {
                val updatedAchievements = progress.achievements + newAchievements
                db.collection("users").document(userId)
                    .collection("progress").document("current")
                    .update("achievements", updatedAchievements).await()
                
                // Award bonus XP for achievements
                val bonusXP = newAchievements.size * 50
                awardXP(db, userId, bonusXP, "Achievement bonus")
            }
            
            newAchievements
        } catch (e: Exception) {
            emptyList()
        }
    }
    
    /**
     * Get user's current progress
     */
    suspend fun getUserProgress(
        db: FirebaseFirestore,
        userId: String
    ): UserProgress {
        return try {
            val doc = db.collection("users").document(userId)
                .collection("progress").document("current").get().await()
            
            if (doc.exists()) {
                UserProgress.fromFirestore(userId, doc.data ?: emptyMap())
            } else {
                UserProgress(userId = userId)
            }
        } catch (e: Exception) {
            UserProgress(userId = userId)
        }
    }
    
    /**
     * Reset weekly/monthly counters (should be called periodically)
     */
    suspend fun resetPeriodicCounters(
        db: FirebaseFirestore,
        userId: String,
        resetWeekly: Boolean = false,
        resetMonthly: Boolean = false
    ): Boolean {
        return try {
            val progressRef = db.collection("users").document(userId)
                .collection("progress").document("current")
            
            val updates = mutableMapOf<String, Any>()
            if (resetWeekly) updates["weeklyXP"] = 0
            if (resetMonthly) updates["monthlyXP"] = 0
            
            if (updates.isNotEmpty()) {
                progressRef.update(updates).await()
            }
            
            true
        } catch (e: Exception) {
            false
        }
    }
}