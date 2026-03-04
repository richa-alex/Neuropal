package com.example.neuropal

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.time.LocalDateTime
import java.time.LocalTime

@Composable
fun TaskDetailScreen(
    conceptId: String,
    taskId: String,
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var task by remember { mutableStateOf<Map<String, Any>?>(null) }
    var status by remember { mutableStateOf("pending") }
    var isLoading by remember { mutableStateOf(true) }
    val taskComposition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.task_animation))
    val breakComposition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.break_animation))

    LaunchedEffect(Unit) {
        db.collection("concepts").document(conceptId).collection("tasks").document(taskId).get()
            .addOnCompleteListener { doc ->
                isLoading = false
                if (doc.isSuccessful && doc.result.exists()) {
                    task = doc.result.data
                    db.collection("concepts").document(conceptId).collection("tasks").document(taskId)
                        .collection("completions").document(auth.currentUser?.uid ?: "").get()
                        .addOnCompleteListener { completion ->
                            status = completion.result.getString("status") ?: "pending"
                        }
                } else {
                    Log.e("TaskDetailScreen", "Task fetch failed: ${doc.exception?.message}")
                    Toast.makeText(context, "Task not found", Toast.LENGTH_SHORT).show()
                }
            }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
        } else {
            task?.let {
                val isBreak = it["is_break"] == true
                LottieAnimation(
                    composition = if (isBreak) breakComposition else taskComposition,
                    iterations = LottieConstants.IterateForever,
                    modifier = Modifier.size(150.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    it["title"] as String,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    it["description"] as String,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Start: ${it["start_time"]}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    "End: ${it["end_time"]}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Status: ${status.replaceFirstChar { it.uppercase() }}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
                Spacer(modifier = Modifier.height(16.dp))
                if (status != "done") {
                    Button(
                        onClick = {
                            val userId = auth.currentUser?.uid ?: return@Button
                            
                            // Calculate completion type based on current time
                            val currentTime = LocalTime.now()
                            val taskStartTime = LocalTime.parse(it["start_time"].toString())
                            val taskEndTime = LocalTime.parse(it["end_time"].toString())
                            
                            val completionType = when {
                                currentTime.isBefore(taskStartTime) -> "early"
                                currentTime.isAfter(taskEndTime) -> "late"
                                else -> "ontime"
                            }
                            
                            db.collection("concepts").document(conceptId).collection("tasks").document(taskId)
                                .collection("completions").document(userId).set(
                                    mapOf(
                                        "userId" to userId,
                                        "status" to "done",
                                        "completed_at" to LocalDateTime.now().toString(),
                                        "completion_type" to completionType,
                                        "completed_via" to "manual"
                                    )
                                ).addOnCompleteListener { completionResult ->
                                    if (completionResult.isSuccessful) {
                                        // Award points based on completion type
                                        val pointsEarned = when (completionType) {
                                            "early" -> 50
                                            "ontime" -> 30
                                            "late" -> 10
                                            else -> 20
                                        }
                                        
                                        // Update user points
                                        db.collection("users").document(userId).get()
                                            .addOnSuccessListener { userDoc ->
                                                val currentPoints = userDoc.getLong("points")?.toInt() ?: 0
                                                val newPoints = currentPoints + pointsEarned
                                                
                                                db.collection("users").document(userId)
                                                    .update("points", newPoints)
                                                    .addOnSuccessListener {
                                                        Toast.makeText(context, "Task completed! +$pointsEarned points", Toast.LENGTH_SHORT).show()
                                                        status = "done"
                                                        
                                                        // Notify task monitoring service to re-check active tasks
                                                        com.example.neuropal.utils.TaskMonitoringUtils.triggerTaskCheck(context)
                                                    }
                                                    .addOnFailureListener { e ->
                                                        Log.e("TaskDetailScreen", "Points update failed: ${e.message}")
                                                        Toast.makeText(context, "Task completed but points update failed", Toast.LENGTH_SHORT).show()
                                                        status = "done"
                                                    }
                                            }
                                            .addOnFailureListener { e ->
                                                Log.e("TaskDetailScreen", "User fetch failed: ${e.message}")
                                                Toast.makeText(context, "Task completed but points update failed", Toast.LENGTH_SHORT).show()
                                                status = "done"
                                            }
                                    } else {
                                        Log.e("TaskDetailScreen", "Completion failed: ${completionResult.exception?.message}")
                                        Toast.makeText(context, "Failed to mark task: ${completionResult.exception?.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        Text("Mark Done")
                    }
                }
            } ?: Text(
                "Task not found",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Text("Back")
        }
    }
}