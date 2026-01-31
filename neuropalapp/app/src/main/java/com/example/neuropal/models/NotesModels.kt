package com.example.neuropal.models

import com.squareup.moshi.JsonClass
import java.util.*

@JsonClass(generateAdapter = true)
data class Note(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val content: String,
    val createdAt: String,
    val updatedAt: String,
    val tags: List<String> = emptyList(),
    val isPinned: Boolean = false,
    val isSticky: Boolean = false, // For home screen widget
    val color: String = "#FFEB3B" // Default yellow
) {
    fun toFirestore(): Map<String, Any> {
        return mapOf(
            "title" to title,
            "content" to content,
            "createdAt" to createdAt,
            "updatedAt" to updatedAt,
            "tags" to tags,
            "isPinned" to isPinned,
            "isSticky" to isSticky,
            "color" to color
        )
    }
    
    companion object {
        fun fromFirestore(id: String, data: Map<String, Any>): Note {
            return Note(
                id = id,
                title = data["title"] as? String ?: "",
                content = data["content"] as? String ?: "",
                createdAt = data["createdAt"] as? String ?: "",
                updatedAt = data["updatedAt"] as? String ?: "",
                tags = data["tags"] as? List<String> ?: emptyList(),
                isPinned = data["isPinned"] as? Boolean ?: false,
                isSticky = data["isSticky"] as? Boolean ?: false,
                color = data["color"] as? String ?: "#FFEB3B"
            )
        }
    }
}

@JsonClass(generateAdapter = true)
data class StickyWidget(
    val noteId: String,
    val title: String,
    val content: String,
    val color: String,
    val position: WidgetPosition
)

@JsonClass(generateAdapter = true)
data class WidgetPosition(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float
)