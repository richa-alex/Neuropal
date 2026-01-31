package com.example.neuropal.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import com.example.neuropal.models.Note

object StickyWidgetManager {
    private const val PREFS_NAME = "sticky_widget_prefs"
    private const val KEY_CURRENT_NOTE_ID = "current_note_id"
    private const val KEY_CURRENT_TITLE = "current_title"
    private const val KEY_CURRENT_CONTENT = "current_content"
    private const val KEY_CURRENT_COLOR = "current_color"
    
    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    
    /**
     * Save the current sticky note data
     */
    fun saveStickyNote(context: Context, note: Note?) {
        val prefs = getPrefs(context)
        val editor = prefs.edit()
        
        if (note != null && note.isSticky) {
            editor.putString(KEY_CURRENT_NOTE_ID, note.id)
            editor.putString(KEY_CURRENT_TITLE, note.title)
            editor.putString(KEY_CURRENT_CONTENT, note.content)
            editor.putString(KEY_CURRENT_COLOR, note.color)
        } else {
            // Clear sticky note data
            editor.remove(KEY_CURRENT_NOTE_ID)
            editor.remove(KEY_CURRENT_TITLE)
            editor.remove(KEY_CURRENT_CONTENT)
            editor.remove(KEY_CURRENT_COLOR)
        }
        
        editor.apply()
    }
    
    /**
     * Get the current sticky note data
     */
    fun getCurrentStickyNote(context: Context): StickyNoteData? {
        val prefs = getPrefs(context)
        val noteId = prefs.getString(KEY_CURRENT_NOTE_ID, null)
        
        return if (noteId != null) {
            StickyNoteData(
                noteId = noteId,
                title = prefs.getString(KEY_CURRENT_TITLE, "Quick Note") ?: "Quick Note",
                content = prefs.getString(KEY_CURRENT_CONTENT, "No content") ?: "No content",
                color = prefs.getString(KEY_CURRENT_COLOR, "#FFEB3B") ?: "#FFEB3B"
            )
        } else {
            null
        }
    }
    
    /**
     * Update all sticky note widgets
     */
    fun updateAllWidgets(context: Context) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val widgetComponent = ComponentName(context, StickyNoteWidget::class.java)
        val appWidgetIds = appWidgetManager.getAppWidgetIds(widgetComponent)
        
        if (appWidgetIds.isNotEmpty()) {
            val stickyNote = getCurrentStickyNote(context)
            
            for (appWidgetId in appWidgetIds) {
                if (stickyNote != null) {
                    StickyNoteWidget.updateWidget(
                        context = context,
                        appWidgetId = appWidgetId,
                        title = stickyNote.title,
                        content = stickyNote.content,
                        color = android.graphics.Color.parseColor(stickyNote.color)
                    )
                } else {
                    StickyNoteWidget.updateWidget(
                        context = context,
                        appWidgetId = appWidgetId,
                        title = "Quick Note",
                        content = "No sticky note selected\nTap to open NeuroPal",
                        color = android.graphics.Color.parseColor("#FFEB3B")
                    )
                }
            }
        }
    }
    
    /**
     * Set a note as the sticky widget note
     */
    fun setStickyNote(context: Context, note: Note) {
        saveStickyNote(context, note)
        updateAllWidgets(context)
    }
    
    /**
     * Clear the sticky widget note
     */
    fun clearStickyNote(context: Context) {
        saveStickyNote(context, null)
        updateAllWidgets(context)
    }
}

data class StickyNoteData(
    val noteId: String,
    val title: String,
    val content: String,
    val color: String
)