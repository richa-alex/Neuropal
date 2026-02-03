package com.example.neuropal

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import io.github.boguszpawlowski.composecalendar.Calendar
import io.github.boguszpawlowski.composecalendar.rememberCalendarState
import io.github.boguszpawlowski.composecalendar.day.Day
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.tasks.await

/**
 * Load caregiver information for the current child user
 */
suspend fun loadCaregiverInfo(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onResult: (name: String, phone: String) -> Unit
) {
    try {
        val userId = auth.currentUser?.uid
        if (userId == null) {
            onResult("Not logged in", "Not available")
            return
        }

        // Get child's user document
        val userDoc = db.collection("users").document(userId).get().await()
        val userConcepts = userDoc.get("concepts") as? List<String> ?: emptyList()

        if (userConcepts.isEmpty()) {
            onResult("No caregiver assigned", "Not available")
            return
        }

        // Find caregiver from the first concept
        val conceptId = userConcepts.first()
        val conceptDoc = db.collection("concepts").document(conceptId).get().await()
        val caregiverId = conceptDoc.getString("caregiver_id")

        if (caregiverId == null) {
            onResult("No caregiver found", "Not available")
            return
        }

        // Get caregiver information
        val caregiverDoc = db.collection("users").document(caregiverId).get().await()
        val caregiverName = caregiverDoc.getString("name") ?: "Unknown Caregiver"
        val caregiverPhone = caregiverDoc.getString("phone_number") ?: "Not provided"

        onResult(caregiverName, caregiverPhone)

    } catch (e: Exception) {
        onResult("Error loading caregiver", "Not available")
    }
}

@Composable
fun SettingsScreen(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("") }
    var email by remember { mutableStateOf(auth.currentUser?.email ?: "") }
    var password by remember { mutableStateOf("") }
    var conceptCode by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var tasks by remember { mutableStateOf(listOf<Map<String, Any>>()) }
    val userId = auth.currentUser?.uid ?: return
    val calendarState = rememberCalendarState()
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
    var showTaskDialog by remember { mutableStateOf(false) }
    var dateTasksWithCompletion by remember { mutableStateOf(listOf<Map<String, Any>>()) }
    var profileExpanded by remember { mutableStateOf(false) }
    var securityExpanded by remember { mutableStateOf(false) }
    var emergencyExpanded by remember { mutableStateOf(false) }
    var calendarExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        db.collection("users").document(userId).get()
            .addOnSuccessListener { doc ->
                name = doc.getString("name") ?: ""
                age = doc.getLong("age")?.toString() ?: ""
                gender = doc.getString("gender") ?: ""
            }
        loadAllTasks(auth, db) { taskList ->
            tasks = taskList
        }
    }

    LaunchedEffect(selectedDate, showTaskDialog) {
        if (showTaskDialog && selectedDate != null) {
            val tasksWithCompletion = mutableListOf<Map<String, Any>>()
            for (task in tasks) {
                val conceptId = task["conceptId"] as String
                val taskId = task["taskId"] as String
                db.collection("concepts")
                    .document(conceptId)
                    .collection("tasks")
                    .document(taskId)
                    .collection("completions")
                    .document(userId)
                    .get()
                    .addOnCompleteListener { completionTask ->
                        val completionStatus = if (completionTask.isSuccessful && completionTask.result.exists() &&
                            completionTask.result.getString("status") == "done" &&
                            completionTask.result.getString("completed_at")?.startsWith(selectedDate.toString()) == true) {
                            mapOf(
                                "status" to "done",
                                "completion_type" to (completionTask.result.getString("completion_type") ?: "unknown"),
                                "completed_at" to (completionTask.result.getString("completed_at") ?: "")
                            )
                        } else {
                            mapOf("status" to "not_done")
                        }
                        tasksWithCompletion.add(task + mapOf("completion" to completionStatus))
                        if (tasksWithCompletion.size == tasks.size) {
                            dateTasksWithCompletion = tasksWithCompletion.filter { task ->
                                val customDates = task["custom_dates"] as? List<String> ?: emptyList()
                                task["repetition"] == "daily" || selectedDate.toString() in customDates
                            }
                        }
                    }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "Settings",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(16.dp))

        // Profile Dropdown
        ExpandableCard(
            title = "Profile",
            isExpanded = profileExpanded,
            onToggle = { profileExpanded = !profileExpanded }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
            ) {
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = age,
                    onValueChange = { age = it },
                    label = { Text("Age") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = gender,
                    onValueChange = { gender = it },
                    label = { Text("Gender") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (isLoading) return@Button
                        isLoading = true
                        if (age.toIntOrNull() == null && age.isNotBlank()) {
                            Toast.makeText(context, "Invalid age", Toast.LENGTH_SHORT).show()
                            isLoading = false
                            return@Button
                        }
                        val updates = hashMapOf<String, Any>(
                            "name" to name,
                            "age" to (age.toIntOrNull() ?: 0),
                            "gender" to gender
                        )
                        db.collection("users").document(userId)
                            .set(updates, SetOptions.merge())
                            .addOnCompleteListener { task ->
                                isLoading = false
                                if (task.isSuccessful) {
                                    Log.d("SettingsScreen", "Profile updated: $userId")
                                    Toast.makeText(context, "Profile updated", Toast.LENGTH_SHORT).show()
                                } else {
                                    Log.e("SettingsScreen", "Profile update failed: ${task.exception?.message}")
                                    Toast.makeText(context, "Profile update failed: ${task.exception?.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    } else {
                        Text("Save Profile")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Security Dropdown
        ExpandableCard(
            title = "Security",
            isExpanded = securityExpanded,
            onToggle = { securityExpanded = !securityExpanded }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
            ) {
                TextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("New Password (leave blank to keep current)") },
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = conceptCode,
                    onValueChange = { conceptCode = it },
                    label = { Text("Join Concept Code") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (isLoading) return@Button
                        isLoading = true
                        val updates = hashMapOf<String, Any>("name" to name)
                        if (email.isNotBlank() && email != auth.currentUser?.email) {
                            auth.currentUser?.updateEmail(email)?.addOnCompleteListener { emailTask ->
                                if (emailTask.isSuccessful) {
                                    updates["email"] = email
                                    updateUser(updates, password, conceptCode, userId, db, context) { isLoading = false }
                                } else {
                                    isLoading = false
                                    Log.e("SettingsScreen", "Email update failed: ${emailTask.exception?.message}")
                                    Toast.makeText(context, "Email update failed: ${emailTask.exception?.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        } else {
                            updateUser(updates, password, conceptCode, userId, db, context) { isLoading = false }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    } else {
                        Text("Save Security Changes")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (isLoading) return@Button
                        isLoading = true
                        db.collection("users").document(userId).delete()
                            .addOnSuccessListener {
                                auth.currentUser?.delete()?.addOnCompleteListener { deleteTask ->
                                    isLoading = false
                                    if (deleteTask.isSuccessful) {
                                        Log.d("SettingsScreen", "Account deleted for user: $userId")
                                        Toast.makeText(context, "Account deleted", Toast.LENGTH_SHORT).show()
                                        onLogout()
                                    } else {
                                        Log.e("SettingsScreen", "Account deletion failed: ${deleteTask.exception?.message}")
                                        Toast.makeText(context, "Delete failed: ${deleteTask.exception?.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                            .addOnFailureListener {
                                isLoading = false
                                Log.e("SettingsScreen", "Delete failed: ${it.message}")
                                Toast.makeText(context, "Delete failed: ${it.message}", Toast.LENGTH_LONG).show()
                            }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete Account")
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Emergency Contact Dropdown
        ExpandableCard(
            title = "Emergency Contact",
            isExpanded = emergencyExpanded,
            onToggle = { emergencyExpanded = !emergencyExpanded }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
            ) {
                var caregiverName by remember { mutableStateOf("Loading...") }
                var caregiverPhone by remember { mutableStateOf("Loading...") }
                var isLoadingCaregiver by remember { mutableStateOf(true) }
                
                LaunchedEffect(Unit) {
                    loadCaregiverInfo(auth, db) { name, phone ->
                        caregiverName = name
                        caregiverPhone = phone
                        isLoadingCaregiver = false
                    }
                }
                
                if (isLoadingCaregiver) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Loading caregiver information...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    // Caregiver Name Field (Read-only)
                    TextField(
                        value = caregiverName,
                        onValueChange = { }, // Read-only
                        label = { Text("Caregiver Name") },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = false,
                        colors = TextFieldDefaults.colors(
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledTextColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    // Phone Number Field (Read-only)
                    TextField(
                        value = if (caregiverPhone.isNotBlank() && caregiverPhone != "Not provided") {
                            caregiverPhone
                        } else {
                            "No phone number set"
                        },
                        onValueChange = { }, // Read-only
                        label = { Text("Emergency Phone") },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = false,
                        colors = TextFieldDefaults.colors(
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledTextColor = if (caregiverPhone.isNotBlank() && caregiverPhone != "Not provided") {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    // Info text
                    Text(
                        text = "This person will be contacted in case of emergencies. Contact your caregiver to update this information.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Calendar Dropdown
        ExpandableCard(
            title = "Calendar",
            isExpanded = calendarExpanded,
            onToggle = { calendarExpanded = !calendarExpanded }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
            ) {
                Text(
                    "Task Calendar",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Calendar(
                    calendarState = calendarState,
                    modifier = Modifier.fillMaxWidth(),
                    dayContent = { day ->
                        val taskCount = tasks.count { task ->
                            val customDates = task["custom_dates"] as? List<String> ?: emptyList()
                            task["repetition"] == "daily" || day.date.toString() in customDates
                        }
                        Day(
                            day = day,
                            taskCount = taskCount,
                            onClick = {
                                selectedDate = day.date
                                showTaskDialog = true
                                Log.d("SettingsScreen", "Clicked date: ${day.date}, showing $taskCount tasks")
                            }
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Logout Button (styled like dropdown)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    if (isLoading) return@clickable
                    isLoading = true
                    logout(context, auth)
                    Log.d("SettingsScreen", "User logged out: $userId")
                    Toast.makeText(context, "Logged out successfully", Toast.LENGTH_SHORT).show()
                    isLoading = false
                    onLogout()
                },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Log Out",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Log Out",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showTaskDialog && selectedDate != null) {
        AlertDialog(
            onDismissRequest = { showTaskDialog = false },
            title = {
                Text(
                    "Tasks for ${selectedDate!!.format(DateTimeFormatter.ISO_LOCAL_DATE)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (dateTasksWithCompletion.isEmpty()) {
                        Text(
                            "No tasks for this date",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    } else {
                        dateTasksWithCompletion.forEach { task ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp)
                                ) {
                                    Text(
                                        task["title"] as? String ?: "Untitled",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        task["description"] as? String ?: "No description",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        "Repetition: ${task["repetition"] as? String ?: "none"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val customDates = task["custom_dates"] as? List<String> ?: emptyList()
                                    if (customDates.isNotEmpty()) {
                                        Text(
                                            "Custom Dates: ${customDates.joinToString(", ")}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    val completion = task["completion"] as Map<String, Any>
                                    val status = completion["status"] as String
                                    if (status == "done") {
                                        Text(
                                            "Completed: ${completion["completion_type"]} on ${completion["completed_at"]}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    } else {
                                        Text(
                                            "Not completed",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showTaskDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
fun ExpandableCard(
    title: String,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle() }
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                    contentDescription = if (isExpanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            AnimatedVisibility(visible = isExpanded) {
                content()
            }
        }
    }
}

@Composable
fun Day(
    day: Day,
    taskCount: Int,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .background(
                if (taskCount > 0) MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f)
                else MaterialTheme.colorScheme.surface
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = day.date.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodySmall,
            color = if (taskCount > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
        )
        if (taskCount > 0) {
            Text(
                text = taskCount.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.align(Alignment.TopEnd)
            )
        }
    }
}

fun updateUser(
    updates: Map<String, Any>,
    password: String,
    conceptCode: String,
    userId: String,
    db: FirebaseFirestore,
    context: android.content.Context,
    onComplete: () -> Unit
) {
    if (password.isNotBlank()) {
        FirebaseAuth.getInstance().currentUser?.updatePassword(password)?.addOnCompleteListener { passwordTask ->
            if (!passwordTask.isSuccessful) {
                Log.e("SettingsScreen", "Password update failed: ${passwordTask.exception?.message}")
                Toast.makeText(context, "Password update failed: ${passwordTask.exception?.message}", Toast.LENGTH_LONG).show()
                onComplete()
                return@addOnCompleteListener
            }
            db.collection("users").document(userId).set(updates, SetOptions.merge())
                .addOnCompleteListener { updateTask ->
                    if (updateTask.isSuccessful) {
                        if (conceptCode.isNotBlank()) {
                            joinConcept(conceptCode, userId, db, context) {
                                Log.d("SettingsScreen", "Changes saved with concept join: $userId")
                                Toast.makeText(context, "Changes saved", Toast.LENGTH_SHORT).show()
                                onComplete()
                            }
                        } else {
                            Log.d("SettingsScreen", "Changes saved: $userId")
                            Toast.makeText(context, "Changes saved", Toast.LENGTH_SHORT).show()
                            onComplete()
                        }
                    } else {
                        Log.e("SettingsScreen", "Update failed: ${updateTask.exception?.message}")
                        Toast.makeText(context, "Update failed: ${updateTask.exception?.message}", Toast.LENGTH_LONG).show()
                        onComplete()
                    }
                }
        }
    } else {
        db.collection("users").document(userId).set(updates, SetOptions.merge())
            .addOnCompleteListener { updateTask ->
                if (updateTask.isSuccessful) {
                    if (conceptCode.isNotBlank()) {
                        joinConcept(conceptCode, userId, db, context) {
                            Log.d("SettingsScreen", "Changes saved with concept join: $userId")
                            Toast.makeText(context, "Changes saved", Toast.LENGTH_SHORT).show()
                            onComplete()
                        }
                    } else {
                        Log.d("SettingsScreen", "Changes saved: $userId")
                        Toast.makeText(context, "Changes saved", Toast.LENGTH_SHORT).show()
                        onComplete()
                    }
                } else {
                    Log.e("SettingsScreen", "Update failed: ${updateTask.exception?.message}")
                    Toast.makeText(context, "Update failed: ${updateTask.exception?.message}", Toast.LENGTH_LONG).show()
                    onComplete()
                }
            }
    }
}

fun loadAllTasks(auth: FirebaseAuth, db: FirebaseFirestore, onTasksLoaded: (List<Map<String, Any>>) -> Unit) {
    val userId = auth.currentUser?.uid ?: return onTasksLoaded(emptyList())
    db.collection("users").document(userId).get()
        .addOnCompleteListener { docTask ->
            if (docTask.isSuccessful && docTask.result.exists()) {
                val concepts = docTask.result.get("concepts") as? List<String> ?: emptyList()
                val taskList = mutableListOf<Map<String, Any>>()
                if (concepts.isEmpty()) {
                    onTasksLoaded(emptyList())
                    return@addOnCompleteListener
                }
                var remaining = concepts.size
                for (conceptId in concepts) {
                    db.collection("concepts").document(conceptId).collection("tasks")
                        .get()
                        .addOnCompleteListener { taskDocs ->
                            if (taskDocs.isSuccessful) {
                                for (taskDoc in taskDocs.result) {
                                    taskList.add(
                                        mapOf(
                                            "conceptId" to conceptId,
                                            "taskId" to taskDoc.id,
                                            "title" to (taskDoc.getString("title") ?: ""),
                                            "description" to (taskDoc.getString("description") ?: ""),
                                            "repetition" to (taskDoc.getString("repetition") ?: "none"),
                                            "custom_dates" to (taskDoc.get("custom_dates") as? List<String> ?: emptyList())
                                        )
                                    )
                                }
                            } else {
                                Log.e("SettingsScreen", "Task fetch failed: ${taskDocs.exception?.message}")
                            }
                            remaining--
                            if (remaining == 0) {
                                Log.d("SettingsScreen", "Loaded ${taskList.size} tasks")
                                onTasksLoaded(taskList)
                            }
                        }
                }
            } else {
                Log.e("SettingsScreen", "User fetch failed: ${docTask.exception?.message}")
                onTasksLoaded(emptyList())
            }
        }
}

fun joinConcept(code: String, userId: String, db: FirebaseFirestore, context: android.content.Context, onSuccess: () -> Unit) {
    if (code.isBlank()) {
        Log.w("SettingsScreen", "Concept code is empty")
        Toast.makeText(context, "Concept code cannot be empty", Toast.LENGTH_SHORT).show()
        return
    }
    db.collection("concepts")
        .whereEqualTo("code", code)
        .get()
        .addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val documents = task.result
                if (!documents.isEmpty) {
                    val conceptId = documents.documents[0].id
                    db.collection("users").document(userId)
                        .set(mapOf("concepts" to com.google.firebase.firestore.FieldValue.arrayUnion(conceptId)), SetOptions.merge())
                        .addOnCompleteListener { updateTask ->
                            if (updateTask.isSuccessful) {
                                Log.d("SettingsScreen", "Joined concept: $conceptId for user: $userId")
                                Toast.makeText(context, "Joined concept", Toast.LENGTH_SHORT).show()
                                onSuccess()
                            } else {
                                Log.e("SettingsScreen", "Failed to join concept: ${updateTask.exception?.message}")
                                Toast.makeText(context, "Failed to join concept: ${updateTask.exception?.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                } else {
                    Log.w("SettingsScreen", "Invalid concept code: $code")
                    Toast.makeText(context, "Invalid concept code", Toast.LENGTH_SHORT).show()
                }
            } else {
                Log.e("SettingsScreen", "Error checking code: ${task.exception?.message}")
                Toast.makeText(context, "Error checking code: ${task.exception?.message}", Toast.LENGTH_LONG).show()
            }
        }
}