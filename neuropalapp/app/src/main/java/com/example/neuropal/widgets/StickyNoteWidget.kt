package com.example.neuropal.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.neuropal.MainActivity
import com.example.neuropal.R

class StickyNoteWidget : AppWidgetProvider() {
    
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        // Update each widget instance
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }
    
    private fun updateAppWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        // Get current sticky note data
        val stickyNote = StickyWidgetManager.getCurrentStickyNote(context)
        
        val title = stickyNote?.title ?: "Quick Note"
        val content = stickyNote?.content ?: "No sticky note selected\nTap to open NeuroPal"
        val color = if (stickyNote != null) {
            android.graphics.Color.parseColor(stickyNote.color)
        } else {
            android.graphics.Color.parseColor("#FFEB3B")
        }
        
        // Create RemoteViews
        val views = RemoteViews(context.packageName, R.layout.sticky_note_widget)
        
        // Set note content
        views.setTextViewText(R.id.widget_title, title)
        views.setTextViewText(R.id.widget_content, content)
        views.setInt(R.id.widget_container, "setBackgroundColor", color)
        
        // Create intent to open the app when widget is tapped
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("open_notes", true)
        }
        
        val pendingIntent = PendingIntent.getActivity(
            context, 
            appWidgetId, 
            intent, 
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        views.setOnClickPendingIntent(R.id.widget_container, pendingIntent)
        
        // Update the widget
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }
    
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        // No need to clean up individual widget preferences anymore
        // since we use a single sticky note for all widgets
    }
    
    companion object {
        /**
         * Update a specific widget with note content
         */
        fun updateWidget(
            context: Context,
            appWidgetId: Int,
            title: String,
            content: String,
            color: Int
        ) {
            // Create RemoteViews
            val views = RemoteViews(context.packageName, R.layout.sticky_note_widget)
            
            // Set note content
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_content, content)
            views.setInt(R.id.widget_container, "setBackgroundColor", color)
            
            // Create intent to open the app when widget is tapped
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                putExtra("open_notes", true)
            }
            
            val pendingIntent = PendingIntent.getActivity(
                context, 
                appWidgetId, 
                intent, 
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            
            views.setOnClickPendingIntent(R.id.widget_container, pendingIntent)
            
            // Update the widget
            val appWidgetManager = AppWidgetManager.getInstance(context)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}