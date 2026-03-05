package com.example.neuropal.adultdashboard

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.neuropal.adultuser.Task
import com.example.neuropal.config.ApiConfig
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val Purple = Color(0xFF6750A4)
private val Surface = Color(0xFFFFFFFF)
private val OnSurface = Color(0xFF1C1B1F)
private val Error = Color(0xFFB3261E)

data class TaskFeedback(
    val currentStatus: String,
    val suggestions: String
)

data class TaskSuggestion(
    val taskId: String,
    val taskTitle: String,
    val currentTime: String,
    val newTime: String,
    val suggestion: String,
    val reason: String
)

data class AITaskChange(
    val action: String,
    val taskId: String?,
    val title: String,
    val description: String,
    val startTime: String,
    val endTime: String,
    val reason: String
)

data class AIPlan(
    val planSummary: String,
    val changes: List<AITaskChange>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupaTab(
    auth: FirebaseAuth,
    tasks: List<Task>,
    onTasksUpdated: () -> Unit
) {
    var selectedFunction by remember { mutableStateOf(0) }
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        SnackbarHost(hostState = snackbarHostState)
        
        Text(
            text = "Supa AI Assistant",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Bold,
                color = Purple
            ),
            modifier = Modifier.padding(bottom = 16.dp)
        )

        // Function selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            IconButton(
                onClick = { selectedFunction = 0 },
                modifier = Modifier
                    .size(48.dp)
                    .then(
                        if (selectedFunction == 0) Modifier.background(
                            Purple.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(12.dp)
                        ) else Modifier
                    )
            ) {
                Icon(
                    Icons.Default.Assessment,
                    contentDescription = "Feedback",
                    tint = if (selectedFunction == 0) Purple else MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = { selectedFunction = 1 },
                modifier = Modifier
                    .size(48.dp)
                    .then(
                        if (selectedFunction == 1) Modifier.background(
                            Purple.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(12.dp)
                        ) else Modifier
                    )
            ) {
                Icon(
                    Icons.Default.Chat,
                    contentDescription = "Chat",
                    tint = if (selectedFunction == 1) Purple else MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = { selectedFunction = 2 },
                modifier = Modifier
                    .size(48.dp)
                    .then(
                        if (selectedFunction == 2) Modifier.background(
                            Purple.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(12.dp)
                        ) else Modifier
                    )
            ) {
                Icon(
                    Icons.Default.ManageAccounts,
                    contentDescription = "Manager",
                    tint = if (selectedFunction == 2) Purple else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        when (selectedFunction) {
            0 -> TaskFeedbackSection(auth, tasks, snackbarHostState, coroutineScope)
            1 -> ChatBotSection(auth, tasks, snackbarHostState, coroutineScope)
            2 -> TaskManagerSection(auth, tasks, onTasksUpdated, snackbarHostState, coroutineScope)
        }
    }
}

@Composable
fun TaskFeedbackSection(
    auth: FirebaseAuth,
    tasks: List<Task>,
    snackbarHostState: SnackbarHostState,
    coroutineScope: kotlinx.coroutines.CoroutineScope
) {
    var feedback by remember { mutableStateOf<TaskFeedback?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    Column {
        Button(
            onClick = {
                coroutineScope.launch {
                    isLoading = true
                    try {
                        feedback = getTaskFeedback(auth, tasks)
                    } catch (e: Exception) {
                        snackbarHostState.showSnackbar("Error getting feedback: ${e.message}")
                    } finally {
                        isLoading = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Purple)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = Color.White
                )
            } else {
                Text("Get Task Feedback")
            }
        }

        feedback?.let {
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                colors = CardDefaults.cardColors(containerColor = Surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Text(
                        text = "Current Status",
                        style = MaterialTheme.typography.titleMedium,
                        color = Purple,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = it.currentStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Text(
                        text = "Suggestions",
                        style = MaterialTheme.typography.titleMedium,
                        color = Purple,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = it.suggestions,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }
    }
}

data class ChatMessage(
    val text: String,
    val isUser: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

@Composable
fun ChatBotSection(
    auth: FirebaseAuth,
    tasks: List<Task>,
    snackbarHostState: SnackbarHostState,
    coroutineScope: kotlinx.coroutines.CoroutineScope
) {
    var query by remember { mutableStateOf("") }
    var messages by remember { mutableStateOf(listOf<ChatMessage>()) }
    var isLoading by remember { mutableStateOf(false) }

    Column {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            reverseLayout = true
        ) {
            items(messages.reversed()) { message ->
                ChatMessageBubble(message)
            }
        }
        
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Ask about your tasks...") },
                modifier = Modifier.weight(1f),
                maxLines = 3
            )
            
            Spacer(modifier = Modifier.width(8.dp))
            
            IconButton(
                onClick = {
                    if (query.isNotBlank()) {
                        val userMessage = ChatMessage(query, true)
                        messages = messages + userMessage
                        val currentQuery = query
                        query = ""
                        
                        coroutineScope.launch {
                            isLoading = true
                            try {
                                val response = getChatResponse(auth, tasks, currentQuery, messages)
                                val aiMessage = ChatMessage(response, false)
                                messages = messages + aiMessage
                            } catch (e: Exception) {
                                snackbarHostState.showSnackbar("Error: ${e.message}")
                            } finally {
                                isLoading = false
                            }
                        }
                    }
                },
                enabled = query.isNotBlank() && !isLoading
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Purple
                    )
                } else {
                    Icon(
                        Icons.Default.Send,
                        contentDescription = "Send",
                        tint = Purple
                    )
                }
            }
        }
    }
}

@Composable
fun ChatMessageBubble(message: ChatMessage) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start
    ) {
        Card(
            modifier = Modifier.widthIn(max = 280.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (message.isUser) Purple else MaterialTheme.colorScheme.surfaceVariant
            ),
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (message.isUser) 16.dp else 4.dp,
                bottomEnd = if (message.isUser) 4.dp else 16.dp
            )
        ) {
            Text(
                text = message.text,
                modifier = Modifier.padding(12.dp),
                color = if (message.isUser) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
fun TaskManagerSection(
    auth: FirebaseAuth,
    tasks: List<Task>,
    onTasksUpdated: () -> Unit,
    snackbarHostState: SnackbarHostState,
    coroutineScope: kotlinx.coroutines.CoroutineScope
) {
    var plan by remember { mutableStateOf<AIPlan?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var userNotes by remember { mutableStateOf("") }
    var selectedChanges by remember { mutableStateOf(setOf<Int>()) }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState())
    ) {
        OutlinedTextField(
            value = userNotes,
            onValueChange = { userNotes = it },
            label = { Text("Additional notes (optional)") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Button(
            onClick = {
                coroutineScope.launch {
                    isLoading = true
                    try {
                        plan = getAIPlan(auth, tasks, userNotes)
                    } catch (e: Exception) {
                        snackbarHostState.showSnackbar("Error generating plan: ${e.message}")
                    } finally {
                        isLoading = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Purple)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = Color.White
                )
            } else {
                Text("Generate AI Plan")
            }
        }

        plan?.let { aiPlan ->
            Spacer(modifier = Modifier.height(16.dp))
            
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "Plan Summary",
                        style = MaterialTheme.typography.titleMedium,
                        color = Purple,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = aiPlan.planSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                    
                    Text(
                        text = "Proposed Changes",
                        style = MaterialTheme.typography.titleMedium,
                        color = Purple,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    
                    LazyColumn(
                        modifier = Modifier.height(200.dp)
                    ) {
                        items(aiPlan.changes.size) { index ->
                            TaskChangeCard(
                                change = aiPlan.changes[index],
                                isSelected = selectedChanges.contains(index),
                                onSelectionChange = { selected ->
                                    selectedChanges = if (selected) {
                                        selectedChanges + index
                                    } else {
                                        selectedChanges - index
                                    }
                                }
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                selectedChanges = aiPlan.changes.indices.toSet()
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Purple.copy(alpha = 0.7f))
                        ) {
                            Text("Select All")
                        }
                        
                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    try {
                                        val selectedChangesList = selectedChanges.map { aiPlan.changes[it] }
                                        acceptAIPlan(auth, selectedChangesList)
                                        onTasksUpdated()
                                        plan = null
                                        selectedChanges = setOf()
                                        snackbarHostState.showSnackbar("Selected changes applied!")
                                    } catch (e: Exception) {
                                        snackbarHostState.showSnackbar("Error applying changes: ${e.message}")
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            enabled = selectedChanges.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = Purple)
                        ) {
                            Text("Accept")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TaskChangeCard(
    change: AITaskChange,
    isSelected: Boolean,
    onSelectionChange: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) Purple.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = onSelectionChange,
                colors = CheckboxDefaults.colors(checkedColor = Purple)
            )
            
            Spacer(modifier = Modifier.width(8.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        when (change.action) {
                            "add" -> Icons.Default.Add
                            "update" -> Icons.Default.Edit
                            else -> Icons.Default.Info
                        },
                        contentDescription = change.action,
                        tint = Purple,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${change.action.uppercase()}: ${change.title}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                
                if (change.description.isNotBlank()) {
                    Text(
                        text = change.description,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                
                Text(
                    text = "${change.startTime} - ${change.endTime}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                
                Text(
                    text = change.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

// API Functions
suspend fun getTaskFeedback(auth: FirebaseAuth, tasks: List<Task>): TaskFeedback {
    val completedTasks = tasks.filter { it.isCompletedForDate(LocalDate.now()) }
    val pendingTasks = tasks.filter { !it.isCompletedForDate(LocalDate.now()) }
    val completionRate = if (tasks.isNotEmpty()) (completedTasks.size.toFloat() / tasks.size * 100) else 0f
    
    val tasksWithDates = tasks.joinToString(", ") { task ->
        "${task.title} (completed on: ${task.completedDates.joinToString(", ")})"
    }
    
    val prompt = """
        Analyze the performance. Tasks with completion dates: $tasksWithDates.
        Completed today: ${completedTasks.joinToString(", ") { it.title }}. 
        Pending today: ${pendingTasks.joinToString(", ") { it.title }}. 
        Completion rate: ${"%.2f".format(completionRate)}%. 
        Provide constructive feedback on performance in SHORT BULLET POINTS.
        
        Return the response strictly as JSON with the following structure:
        {
          "Current_status": "<3-4 short bullet points about current status, each point on a new line starting with •>",
          "Suggestions": "<3-4 short bullet points about suggestions/improvements, each point on a new line starting with •>"
        }
        
        IMPORTANT: 
        - Keep each bullet point to ONE short sentence (max 10-12 words)
        - Use bullet points (•) at the start of each line
        - Be direct and concise
        - No long paragraphs
        
        Return ONLY valid JSON.
    """.trimIndent()
    
    return callGeminiAPI(prompt, TaskFeedback::class.java)
}

suspend fun getChatResponse(auth: FirebaseAuth, tasks: List<Task>, query: String, conversationHistory: List<ChatMessage>): String {
    val tasksData = tasks.joinToString("\n") { task ->
        "Task: ${task.title}, Time: ${task.startTime} - ${task.endTime}, " +
        "Daily: ${task.isDaily}, Priority: ${task.priority}, " +
        "Completed dates: ${task.completedDates.joinToString(", ")}, " +
        "Completed today: ${task.isCompletedForDate(LocalDate.now())}"
    }
    
    val systemPrompt = """
        You are Supa AI Chat, an assistant for task management queries and information.
        
        IMPORTANT - Your Role & Limitations:
        - You are the CHAT feature - you answer questions and provide information about tasks
        - You CANNOT add, edit, or delete tasks directly
        - You are part of a 3-feature system:
          1. Task Feedback (left icon) - Analyzes performance and gives suggestions
          2. Chat (middle icon - YOU) - Answers questions about tasks
          3. Task Manager (right icon) - AI-powered task planning and modifications
        
        When users ask to ADD, EDIT, DELETE, or MODIFY tasks:
        - Politely redirect them to use the "Task Manager" feature (right icon)
        - Say something like: "I can't add/modify tasks directly, but you can use the Task Manager feature (tap the right icon) to let AI help you plan and add tasks!"
        
        When users ask for FEEDBACK or ANALYSIS:
        - Redirect them to the "Task Feedback" feature (left icon)
        - Say: "For detailed performance analysis, check out the Task Feedback feature (tap the left icon)!"
        
        Your Tasks Data:
        $tasksData
        
        What you CAN do:
        - Answer questions about existing tasks (times, descriptions, completion status)
        - Explain task details
        - Provide information about schedules
        - Give quick tips or reminders
        
        Provide concise, natural, human-like responses in a single paragraph.
        Keep the tone friendly, supportive, and clear.
        Always redirect task modifications to Task Manager and analysis to Task Feedback.
    """.trimIndent()
    
    return callGeminiAPIWithHistory(systemPrompt, conversationHistory, query)
}

suspend fun getAIPlan(auth: FirebaseAuth, tasks: List<Task>, userNotes: String): AIPlan {
    val tasksData = tasks.joinToString("\n") { task ->
        "Task ID: ${task.id}, Title: ${task.title}, Desc: ${task.description}, " +
        "Time: ${task.startTime} - ${task.endTime}, Daily: ${task.isDaily}, Priority: ${task.priority}, " +
        "Completed dates: ${task.completedDates.joinToString(", ")}, " +
        "Completed today: ${task.isCompletedForDate(LocalDate.now())}"
    }
    
    val prompt = """
        You are Supa AI, tasked with generating a full timetable and rewriting tasks.
        Use the task completion history and patterns to decide what to keep unchanged, what to update, and what new tasks to add.
        Respect HH:MM time format. Keep plan reasonable and non-overlapping if possible.
        
        Existing tasks with completion history:
        $tasksData
        
        User additional notes: ${userNotes.ifBlank { "<none>" }}
        If user notes says add a specific tasks, or specific number of tasks then strictly follow that. 
        
        Return ONLY strict JSON with this structure:
        {
          "plan_summary": "<1-2 sentences summary>",
          "changes": [
            {
              "action": "update|add|unchanged",
              "task_id": "<existing task id or empty for add>",
              "title": "<title>",
              "description": "<short description>",
              "start_time": "HH:MM",
              "end_time": "HH:MM",
              "reason": "<why this action>"
            }
          ]
        }
    """.trimIndent()
    
    return callGeminiAPI(prompt, AIPlan::class.java)
}

suspend fun acceptAIPlan(auth: FirebaseAuth, changes: List<AITaskChange>) {
    val db = FirebaseFirestore.getInstance()
    val userId = auth.currentUser?.uid ?: throw Exception("User not authenticated")
    
    for (change in changes) {
        when (change.action.lowercase()) {
            "update" -> {
                if (change.taskId != null) {
                    val updateData = mutableMapOf<String, Any>()
                    if (change.title.isNotBlank()) updateData["title"] = change.title
                    if (change.description.isNotBlank()) updateData["description"] = change.description
                    if (change.startTime.isNotBlank()) updateData["startTime"] = change.startTime
                    if (change.endTime.isNotBlank()) updateData["endTime"] = change.endTime
                    
                    if (updateData.isNotEmpty()) {
                        db.collection("users").document(userId)
                            .collection("tasks").document(change.taskId)
                            .update(updateData).await()
                    }
                }
            }
            "add" -> {
                if (change.title.isNotBlank() && change.startTime.isNotBlank() && change.endTime.isNotBlank()) {
                    val newTask = mapOf(
                        "title" to change.title,
                        "description" to change.description,
                        "startTime" to change.startTime,
                        "endTime" to change.endTime,
                        "isDaily" to true,
                        "priority" to 1,
                        "completed" to false,
                        "completedDates" to emptyList<String>()
                    )
                    db.collection("users").document(userId)
                        .collection("tasks").add(newTask).await()
                }
            }
        }
    }
}

// Gemini API calls
suspend fun callGeminiAPIWithHistory(systemPrompt: String, conversationHistory: List<ChatMessage>, currentMessage: String): String {
    return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${ApiConfig.GEMINI_API_KEY}")
        val connection = url.openConnection() as HttpURLConnection
        
        connection.requestMethod = "POST"
        connection.setRequestProperty("Content-Type", "application/json")
        connection.doOutput = true
        
        // Get last 5 messages
        val recentMessages = conversationHistory.takeLast(5)
        
        val payload = JSONObject().apply {
            // Add system instruction
            put("system_instruction", JSONObject().apply {
                put("parts", org.json.JSONArray().apply {
                    put(JSONObject().apply {
                        put("text", systemPrompt)
                    })
                })
            })
            
            // Add conversation history
            put("contents", org.json.JSONArray().apply {
                // Add recent conversation history
                recentMessages.forEach { message ->
                    put(JSONObject().apply {
                        put("role", if (message.isUser) "user" else "model")
                        put("parts", org.json.JSONArray().apply {
                            put(JSONObject().apply {
                                put("text", message.text)
                            })
                        })
                    })
                }
                
                // Add current user message
                put(JSONObject().apply {
                    put("role", "user")
                    put("parts", org.json.JSONArray().apply {
                        put(JSONObject().apply {
                            put("text", currentMessage)
                        })
                    })
                })
            })
        }
        
        OutputStreamWriter(connection.outputStream).use { writer ->
            writer.write(payload.toString())
            writer.flush()
        }
        
        val responseCode = connection.responseCode
        if (responseCode == HttpURLConnection.HTTP_OK) {
            val response = connection.inputStream.bufferedReader().readText()
            val jsonResponse = JSONObject(response)
            jsonResponse.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
                .trim()
        } else {
            throw Exception("API call failed with code: $responseCode")
        }
    }
}

suspend fun <T> callGeminiAPI(prompt: String, responseClass: Class<T>): T {
    return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${ApiConfig.GEMINI_API_KEY}")
        val connection = url.openConnection() as HttpURLConnection
        
        connection.requestMethod = "POST"
        connection.setRequestProperty("Content-Type", "application/json")
        connection.doOutput = true
        
        val payload = JSONObject().apply {
            put("contents", org.json.JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", org.json.JSONArray().apply {
                        put(JSONObject().apply {
                            put("text", prompt)
                        })
                    })
                })
            })
        }
        
        OutputStreamWriter(connection.outputStream).use { writer ->
            writer.write(payload.toString())
            writer.flush()
        }
        
        val responseCode = connection.responseCode
        if (responseCode == HttpURLConnection.HTTP_OK) {
            val response = connection.inputStream.bufferedReader().readText()
            val jsonResponse = JSONObject(response)
            val text = jsonResponse.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
                .trim()
            
            // Clean up markdown
            val cleanText = text.replace(Regex("^```(?:json)?\\s*"), "")
                .replace(Regex("\\s*```$"), "")
            
            when (responseClass) {
                TaskFeedback::class.java -> {
                    val json = JSONObject(cleanText)
                    TaskFeedback(
                        currentStatus = json.getString("Current_status"),
                        suggestions = json.getString("Suggestions")
                    ) as T
                }
                AIPlan::class.java -> {
                    val json = JSONObject(cleanText)
                    val changesArray = json.getJSONArray("changes")
                    val changes = mutableListOf<AITaskChange>()
                    
                    for (i in 0 until changesArray.length()) {
                        val changeJson = changesArray.getJSONObject(i)
                        changes.add(
                            AITaskChange(
                                action = changeJson.getString("action"),
                                taskId = changeJson.optString("task_id").takeIf { it.isNotBlank() },
                                title = changeJson.getString("title"),
                                description = changeJson.optString("description", ""),
                                startTime = changeJson.getString("start_time"),
                                endTime = changeJson.getString("end_time"),
                                reason = changeJson.getString("reason")
                            )
                        )
                    }
                    
                    AIPlan(
                        planSummary = json.getString("plan_summary"),
                        changes = changes
                    ) as T
                }
                else -> throw IllegalArgumentException("Unsupported response class")
            }
        } else {
            throw Exception("API call failed with code: $responseCode")
        }
    }
}

suspend fun callGeminiAPIText(prompt: String): String {
    return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${com.example.neuropal.config.ApiConfig.GEMINI_API_KEY}")
        val connection = url.openConnection() as HttpURLConnection
        
        connection.requestMethod = "POST"
        connection.setRequestProperty("Content-Type", "application/json")
        connection.doOutput = true
        
        val payload = JSONObject().apply {
            put("contents", org.json.JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", org.json.JSONArray().apply {
                        put(JSONObject().apply {
                            put("text", prompt)
                        })
                    })
                })
            })
        }
        
        OutputStreamWriter(connection.outputStream).use { writer ->
            writer.write(payload.toString())
            writer.flush()
        }
        
        val responseCode = connection.responseCode
        if (responseCode == HttpURLConnection.HTTP_OK) {
            val response = connection.inputStream.bufferedReader().readText()
            val jsonResponse = JSONObject(response)
            jsonResponse.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
                .trim()
        } else {
            throw Exception("API call failed with code: $responseCode")
        }
    }
}