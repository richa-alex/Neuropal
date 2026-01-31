package com.example.neuropal.models

import com.squareup.moshi.JsonClass
import java.util.*

@JsonClass(generateAdapter = true)
data class UserProgress(
    val userId: String,
    val totalXP: Int = 0,
    val level: Int = 1,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val lastActivityDate: String = "",
    val weeklyXP: Int = 0,
    val monthlyXP: Int = 0,
    val achievements: List<String> = emptyList()
) {
    fun toFirestore(): Map<String, Any> {
        return mapOf(
            "totalXP" to totalXP,
            "level" to level,
            "currentStreak" to currentStreak,
            "longestStreak" to longestStreak,
            "lastActivityDate" to lastActivityDate,
            "weeklyXP" to weeklyXP,
            "monthlyXP" to monthlyXP,
            "achievements" to achievements
        )
    }
    
    companion object {
        fun fromFirestore(userId: String, data: Map<String, Any>): UserProgress {
            return UserProgress(
                userId = userId,
                totalXP = (data["totalXP"] as? Long)?.toInt() ?: 0,
                level = (data["level"] as? Long)?.toInt() ?: 1,
                currentStreak = (data["currentStreak"] as? Long)?.toInt() ?: 0,
                longestStreak = (data["longestStreak"] as? Long)?.toInt() ?: 0,
                lastActivityDate = data["lastActivityDate"] as? String ?: "",
                weeklyXP = (data["weeklyXP"] as? Long)?.toInt() ?: 0,
                monthlyXP = (data["monthlyXP"] as? Long)?.toInt() ?: 0,
                achievements = data["achievements"] as? List<String> ?: emptyList()
            )
        }
        
        fun calculateLevel(totalXP: Int): Int {
            return (totalXP / 100) + 1 // 100 XP per level
        }
        
        fun getXPForNextLevel(currentLevel: Int): Int {
            return currentLevel * 100
        }
        
        fun getXPProgressInCurrentLevel(totalXP: Int, currentLevel: Int): Int {
            return totalXP - ((currentLevel - 1) * 100)
        }
    }
}

@JsonClass(generateAdapter = true)
data class XPReward(
    val taskType: String,
    val baseXP: Int,
    val bonusMultiplier: Float = 1.0f,
    val description: String
) {
    companion object {
        val TASK_COMPLETION = XPReward("task_completion", 10, 1.0f, "Task completed")
        val DAILY_TASK_COMPLETION = XPReward("daily_task", 15, 1.0f, "Daily task completed")
        val STREAK_BONUS = XPReward("streak_bonus", 5, 1.0f, "Streak bonus")
        val GAME_WIN = XPReward("game_win", 20, 1.0f, "Game victory")
        val PERFECT_DAY = XPReward("perfect_day", 50, 1.0f, "All tasks completed")
        val SOCIAL_TASK = XPReward("social_task", 25, 1.0f, "Community task completed")
    }
}

@JsonClass(generateAdapter = true)
data class Achievement(
    val id: String,
    val title: String,
    val description: String,
    val icon: String,
    val xpReward: Int,
    val requirement: AchievementRequirement
)

@JsonClass(generateAdapter = true)
data class AchievementRequirement(
    val type: String, // "streak", "total_xp", "tasks_completed", "games_won"
    val target: Int,
    val timeframe: String? = null // "daily", "weekly", "monthly", null for all-time
)

@JsonClass(generateAdapter = true)
data class Leaderboard(
    val id: String,
    val name: String,
    val type: LeaderboardType,
    val entries: List<LeaderboardEntry>,
    val lastUpdated: String
)

@JsonClass(generateAdapter = true)
data class LeaderboardEntry(
    val userId: String,
    val username: String,
    val score: Int,
    val rank: Int,
    val avatar: String? = null
)

enum class LeaderboardType {
    WEEKLY_XP,
    MONTHLY_XP,
    CURRENT_STREAK,
    TOTAL_XP,
    CONCEPT_CLASS // For child users in same concept
}