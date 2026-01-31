package com.example.neuropal.models

import com.squareup.moshi.JsonClass
import java.util.*

@JsonClass(generateAdapter = true)
data class CommunityTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String,
    val category: String,
    val difficulty: TaskDifficulty,
    val xpReward: Int,
    val timeEstimate: String, // e.g., "15 min", "30 min"
    val isActive: Boolean = true,
    val completionCount: Int = 0,
    val createdAt: String = System.currentTimeMillis().toString()
) {
    fun toFirestore(): Map<String, Any> {
        return mapOf(
            "title" to title,
            "description" to description,
            "category" to category,
            "difficulty" to difficulty.name,
            "xpReward" to xpReward,
            "timeEstimate" to timeEstimate,
            "isActive" to isActive,
            "completionCount" to completionCount,
            "createdAt" to createdAt
        )
    }
    
    companion object {
        fun fromFirestore(id: String, data: Map<String, Any>): CommunityTask {
            return CommunityTask(
                id = id,
                title = data["title"] as? String ?: "",
                description = data["description"] as? String ?: "",
                category = data["category"] as? String ?: "",
                difficulty = TaskDifficulty.valueOf(data["difficulty"] as? String ?: "EASY"),
                xpReward = (data["xpReward"] as? Long)?.toInt() ?: 0,
                timeEstimate = data["timeEstimate"] as? String ?: "",
                isActive = data["isActive"] as? Boolean ?: true,
                completionCount = (data["completionCount"] as? Long)?.toInt() ?: 0,
                createdAt = data["createdAt"] as? String ?: ""
            )
        }
        
        // Hardcoded community tasks
        fun getHardcodedTasks(): List<CommunityTask> {
            return listOf(
                CommunityTask(
                    id = "community_1",
                    title = "Share a Productivity Tip",
                    description = "Share one productivity technique that works for you in the community",
                    category = "Knowledge Sharing",
                    difficulty = TaskDifficulty.EASY,
                    xpReward = 25,
                    timeEstimate = "10 min"
                ),
                CommunityTask(
                    id = "community_2",
                    title = "Help Someone Today",
                    description = "Offer assistance to a friend, family member, or colleague",
                    category = "Kindness",
                    difficulty = TaskDifficulty.EASY,
                    xpReward = 30,
                    timeEstimate = "15 min"
                ),
                CommunityTask(
                    id = "community_3",
                    title = "Practice Mindfulness",
                    description = "Spend 10 minutes in meditation or mindful breathing",
                    category = "Wellness",
                    difficulty = TaskDifficulty.EASY,
                    xpReward = 20,
                    timeEstimate = "10 min"
                ),
                CommunityTask(
                    id = "community_4",
                    title = "Learn Something New",
                    description = "Spend 30 minutes learning a new skill or reading about a topic of interest",
                    category = "Learning",
                    difficulty = TaskDifficulty.MEDIUM,
                    xpReward = 40,
                    timeEstimate = "30 min"
                ),
                CommunityTask(
                    id = "community_5",
                    title = "Digital Detox Hour",
                    description = "Spend one hour without any digital devices or social media",
                    category = "Wellness",
                    difficulty = TaskDifficulty.MEDIUM,
                    xpReward = 35,
                    timeEstimate = "60 min"
                ),
                CommunityTask(
                    id = "community_6",
                    title = "Creative Expression",
                    description = "Create something artistic - draw, write, compose, or craft for 20 minutes",
                    category = "Creativity",
                    difficulty = TaskDifficulty.EASY,
                    xpReward = 25,
                    timeEstimate = "20 min"
                ),
                CommunityTask(
                    id = "community_7",
                    title = "Physical Activity",
                    description = "Engage in 30 minutes of physical exercise or outdoor activity",
                    category = "Health",
                    difficulty = TaskDifficulty.MEDIUM,
                    xpReward = 35,
                    timeEstimate = "30 min"
                ),
                CommunityTask(
                    id = "community_8",
                    title = "Gratitude Practice",
                    description = "Write down 5 things you're grateful for and reflect on why",
                    category = "Wellness",
                    difficulty = TaskDifficulty.EASY,
                    xpReward = 20,
                    timeEstimate = "10 min"
                ),
                CommunityTask(
                    id = "community_9",
                    title = "Organize Your Space",
                    description = "Declutter and organize one area of your living or working space",
                    category = "Productivity",
                    difficulty = TaskDifficulty.MEDIUM,
                    xpReward = 30,
                    timeEstimate = "25 min"
                ),
                CommunityTask(
                    id = "community_10",
                    title = "Connect with Nature",
                    description = "Spend time outdoors, observe nature, or tend to plants",
                    category = "Wellness",
                    difficulty = TaskDifficulty.EASY,
                    xpReward = 25,
                    timeEstimate = "20 min"
                ),
                CommunityTask(
                    id = "community_11",
                    title = "Random Act of Kindness",
                    description = "Perform an unexpected kind gesture for someone",
                    category = "Kindness",
                    difficulty = TaskDifficulty.EASY,
                    xpReward = 40,
                    timeEstimate = "15 min"
                ),
                CommunityTask(
                    id = "community_12",
                    title = "Skill Practice Session",
                    description = "Practice a skill you're developing for 45 minutes",
                    category = "Learning",
                    difficulty = TaskDifficulty.HARD,
                    xpReward = 50,
                    timeEstimate = "45 min"
                )
            )
        }
    }
}

enum class TaskDifficulty {
    EASY, MEDIUM, HARD
}

@JsonClass(generateAdapter = true)
data class CommunityTaskCompletion(
    val userId: String,
    val taskId: String,
    val completedAt: String,
    val proof: String? = null, // Optional proof/note from user
    val xpEarned: Int
) {
    fun toFirestore(): Map<String, Any> {
        return mapOf(
            "userId" to userId,
            "taskId" to taskId,
            "completedAt" to completedAt,
            "proof" to (proof ?: ""),
            "xpEarned" to xpEarned
        )
    }
}

@JsonClass(generateAdapter = true)
data class DailyCommunityTasks(
    val date: String, // YYYY-MM-DD format
    val selectedTasks: List<String>, // Task IDs
    val lastUpdated: String
) {
    fun toFirestore(): Map<String, Any> {
        return mapOf(
            "date" to date,
            "selectedTasks" to selectedTasks,
            "lastUpdated" to lastUpdated
        )
    }
    
    companion object {
        fun fromFirestore(data: Map<String, Any>): DailyCommunityTasks {
            return DailyCommunityTasks(
                date = data["date"] as? String ?: "",
                selectedTasks = data["selectedTasks"] as? List<String> ?: emptyList(),
                lastUpdated = data["lastUpdated"] as? String ?: ""
            )
        }
    }
}