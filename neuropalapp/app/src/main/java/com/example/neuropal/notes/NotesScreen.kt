package com.example.neuropal.notes

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.neuropal.models.Note
import com.example.neuropal.widgets.StickyWidgetManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var notes by remember { mutableStateOf<List<Note>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<Note?>(null) }
    var viewMode by remember { mutableStateOf(ViewMode.GRID) }
    
    val userId = auth.currentUser?.uid ?: return

    // Function to update sticky widget
    fun updateStickyWidget(note: Note) {
        if (note.isSticky) {
            StickyWidgetManager.setStickyNote(context, note)
        } else {
            StickyWidgetManager.clearStickyNote(context)
        }
    }

    LaunchedEffect(Unit) {
        loadNotes(db, userId) { loadedNotes ->
            notes = loadedNotes
            isLoading = false
            
            // Update widget with current sticky note
            val stickyNote = loadedNotes.find { it.isSticky }
            if (stickyNote != null) {
                StickyWidgetManager.setStickyNote(context, stickyNote)
            } else {
                StickyWidgetManager.clearStickyNote(context)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Notes",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            
            Row {
                IconButton(
                    onClick = { viewMode = if (viewMode == ViewMode.GRID) ViewMode.LIST else ViewMode.GRID }
                ) {
                    Icon(
                        imageVector = if (viewMode == ViewMode.GRID) Icons.Default.Widgets else Icons.Default.Edit,
                        contentDescription = "Toggle view"
                    )
                }
                
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Note")
                }
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))

        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (notes.isEmpty()) {
            EmptyNotesState(
                onAddNote = { showAddDialog = true }
            )
        } else {
            when (viewMode) {
                ViewMode.GRID -> {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(2),
                        verticalItemSpacing = 8.dp,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(notes.sortedWith(compareByDescending<Note> { it.isPinned }.thenByDescending { it.updatedAt })) { note ->
                            NoteCard(
                                note = note,
                                onEdit = { editingNote = it },
                                onDelete = { noteToDelete ->
                                    coroutineScope.launch {
                                        deleteNote(db, userId, noteToDelete.id)
                                        notes = notes.filter { it.id != noteToDelete.id }
                                        
                                        // Clear widget if the deleted note was sticky
                                        if (noteToDelete.isSticky) {
                                            StickyWidgetManager.clearStickyNote(context)
                                        }
                                    }
                                },
                                onTogglePin = { noteToPin ->
                                    coroutineScope.launch {
                                        val updatedNote = noteToPin.copy(
                                            isPinned = !noteToPin.isPinned,
                                            updatedAt = System.currentTimeMillis().toString()
                                        )
                                        updateNote(db, userId, updatedNote)
                                        notes = notes.map { if (it.id == noteToPin.id) updatedNote else it }
                                    }
                                },
                                onToggleSticky = { noteToSticky ->
                                    coroutineScope.launch {
                                        // If making this note sticky, first remove sticky from all other notes
                                        if (!noteToSticky.isSticky) {
                                            // Update all other notes to remove sticky status
                                            val updatedNotes = notes.map { note ->
                                                if (note.id != noteToSticky.id && note.isSticky) {
                                                    val unStickyNote = note.copy(
                                                        isSticky = false,
                                                        updatedAt = System.currentTimeMillis().toString()
                                                    )
                                                    updateNote(db, userId, unStickyNote)
                                                    unStickyNote
                                                } else {
                                                    note
                                                }
                                            }
                                            notes = updatedNotes
                                        }
                                        
                                        // Now update the selected note
                                        val updatedNote = noteToSticky.copy(
                                            isSticky = !noteToSticky.isSticky,
                                            updatedAt = System.currentTimeMillis().toString()
                                        )
                                        updateNote(db, userId, updatedNote)
                                        notes = notes.map { if (it.id == noteToSticky.id) updatedNote else it }
                                        
                                        // Update widget with the new sticky note or clear it
                                        updateStickyWidget(updatedNote)
                                    }
                                }
                            )
                        }
                    }
                }
                ViewMode.LIST -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(notes.sortedWith(compareByDescending<Note> { it.isPinned }.thenByDescending { it.updatedAt })) { note ->
                            NoteListItem(
                                note = note,
                                onEdit = { editingNote = it },
                                onDelete = { noteToDelete ->
                                    coroutineScope.launch {
                                        deleteNote(db, userId, noteToDelete.id)
                                        notes = notes.filter { it.id != noteToDelete.id }
                                        
                                        // Clear widget if the deleted note was sticky
                                        if (noteToDelete.isSticky) {
                                            StickyWidgetManager.clearStickyNote(context)
                                        }
                                    }
                                },
                                onTogglePin = { noteToPin ->
                                    coroutineScope.launch {
                                        val updatedNote = noteToPin.copy(
                                            isPinned = !noteToPin.isPinned,
                                            updatedAt = System.currentTimeMillis().toString()
                                        )
                                        updateNote(db, userId, updatedNote)
                                        notes = notes.map { if (it.id == noteToPin.id) updatedNote else it }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Add/Edit Note Dialog
    if (showAddDialog || editingNote != null) {
        AddEditNoteDialog(
            note = editingNote,
            onDismiss = {
                showAddDialog = false
                editingNote = null
            },
            onSave = { note ->
                coroutineScope.launch {
                    if (editingNote != null) {
                        updateNote(db, userId, note)
                        notes = notes.map { if (it.id == note.id) note else it }
                        
                        // Update widget if this is the sticky note
                        if (note.isSticky) {
                            StickyWidgetManager.setStickyNote(context, note)
                        }
                    } else {
                        saveNote(db, userId, note)
                        notes = notes + note
                        
                        // Update widget if this is the sticky note
                        if (note.isSticky) {
                            StickyWidgetManager.setStickyNote(context, note)
                        }
                    }
                    showAddDialog = false
                    editingNote = null
                }
            }
        )
    }
}

@Composable
fun NoteCard(
    note: Note,
    onEdit: (Note) -> Unit,
    onDelete: (Note) -> Unit,
    onTogglePin: (Note) -> Unit,
    onToggleSticky: (Note) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEdit(note) },
        colors = CardDefaults.cardColors(
            containerColor = Color(android.graphics.Color.parseColor(note.color))
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                
                Row {
                    if (note.isPinned) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = "Pinned",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (note.isSticky) {
                        Icon(
                            imageVector = Icons.Default.Widgets,
                            contentDescription = "Sticky Widget",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = note.content,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatDate(note.updatedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                
                Row {
                    IconButton(
                        onClick = { onTogglePin(note) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = "Toggle Pin",
                            modifier = Modifier.size(16.dp),
                            tint = if (note.isPinned) MaterialTheme.colorScheme.primary 
                                  else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                    
                    IconButton(
                        onClick = { onToggleSticky(note) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Widgets,
                            contentDescription = "Toggle Sticky",
                            modifier = Modifier.size(16.dp),
                            tint = if (note.isSticky) MaterialTheme.colorScheme.secondary 
                                  else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                    
                    IconButton(
                        onClick = { onDelete(note) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NoteListItem(
    note: Note,
    onEdit: (Note) -> Unit,
    onDelete: (Note) -> Unit,
    onTogglePin: (Note) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEdit(note) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(android.graphics.Color.parseColor(note.color)))
            )
            
            Spacer(modifier = Modifier.width(12.dp))
            
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = note.content,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Text(
                    text = formatDate(note.updatedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }
            
            Row {
                if (note.isPinned) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = "Pinned",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                if (note.isSticky) {
                    Icon(
                        imageVector = Icons.Default.Widgets,
                        contentDescription = "Sticky Widget",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
                
                IconButton(
                    onClick = { onTogglePin(note) }
                ) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = "Toggle Pin",
                        tint = if (note.isPinned) MaterialTheme.colorScheme.primary 
                              else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                
                IconButton(
                    onClick = { onDelete(note) }
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyNotesState(
    onAddNote: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Text(
            text = "No notes yet",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
        
        Text(
            text = "Tap the + button to create your first note",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        Button(onClick = onAddNote) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Add Note")
        }
    }
}

private enum class ViewMode {
    GRID, LIST
}

private suspend fun loadNotes(
    db: FirebaseFirestore,
    userId: String,
    onResult: (List<Note>) -> Unit
) {
    try {
        val snapshot = db.collection("users").document(userId)
            .collection("notes")
            .get().await()
        
        val notes = snapshot.documents.mapNotNull { doc ->
            Note.fromFirestore(doc.id, doc.data ?: emptyMap())
        }
        
        onResult(notes)
    } catch (e: Exception) {
        onResult(emptyList())
    }
}

private suspend fun saveNote(
    db: FirebaseFirestore,
    userId: String,
    note: Note
) {
    try {
        db.collection("users").document(userId)
            .collection("notes").document(note.id)
            .set(note.toFirestore()).await()
    } catch (e: Exception) {
        // Handle error
    }
}

private suspend fun updateNote(
    db: FirebaseFirestore,
    userId: String,
    note: Note
) {
    try {
        db.collection("users").document(userId)
            .collection("notes").document(note.id)
            .set(note.toFirestore()).await()
    } catch (e: Exception) {
        // Handle error
    }
}

private suspend fun deleteNote(
    db: FirebaseFirestore,
    userId: String,
    noteId: String
) {
    try {
        db.collection("users").document(userId)
            .collection("notes").document(noteId)
            .delete().await()
    } catch (e: Exception) {
        // Handle error
    }
}

private fun formatDate(timestamp: String): String {
    return try {
        val date = Date(timestamp.toLong())
        val formatter = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
        formatter.format(date)
    } catch (e: Exception) {
        "Unknown"
    }
}