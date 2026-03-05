package com.example.neuropal

import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class ChatMessage(
    val id: String = "",
    val message: String = "",
    val isFromUser: Boolean = true,
    val timestamp: String = LocalDateTime.now().toString()
)

@Composable
fun SupaAIScreen(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    modifier: Modifier = Modifier
) {
    var messages by remember { mutableStateOf(listOf<ChatMessage>()) }
    var currentMessage by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var userData by remember { mutableStateOf<Map<String, Any>?>(null) }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    // Load user data and add welcome message
    LaunchedEffect(Unit) {
        try {
            val userId = auth.currentUser?.uid ?: ""
            val userDoc = db.collection("users").document(userId).get().await()
            userData = userDoc.data
            
            val name = userDoc.getString("name") ?: "there"
            messages = listOf(
                ChatMessage(
                    id = "welcome",
                    message = "Hey $name! I'm Supa AI. I can help you with your tasks, answer questions, or just chat. What's up?",
                    isFromUser = false,
                    timestamp = LocalDateTime.now().toString()
                )
            )
        } catch (e: Exception) {
            Log.e("SupaAI", "Error loading user data: ${e.message}")
            messages = listOf(
                ChatMessage(
                    id = "welcome",
                    message = "Hey! I'm Supa AI. I can help you with your tasks, answer questions, or just chat. What's up?",
                    isFromUser = false,
                    timestamp = LocalDateTime.now().toString()
                )
            )
        }
    }

    // Auto-scroll to bottom when new messages arrive
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    // Clean up focus when screen is disposed
    DisposableEffect(Unit) {
        onDispose {
            try {
                keyboardController?.hide()
            } catch (e: Exception) {
                Log.w("SupaAI", "Error hiding keyboard on dispose: ${e.message}")
            }
        }
    }

    fun sendMessage() {
        if (currentMessage.trim().isEmpty() || isLoading) return
        
        val messageToSend = currentMessage.trim()
        
        try {
            val userMessage = ChatMessage(
                id = "user_${System.currentTimeMillis()}",
                message = messageToSend,
                isFromUser = true
            )
            
            messages = messages + userMessage
            currentMessage = ""
            
            // Safely hide keyboard
            try {
                keyboardController?.hide()
            } catch (e: Exception) {
                Log.w("SupaAI", "Error hiding keyboard: ${e.message}")
            }
        } catch (e: Exception) {
            Log.e("SupaAI", "Error in sendMessage: ${e.message}")
            return
        }
        
        coroutineScope.launch {
            isLoading = true
            try {
                val response = getSupaAIResponse(messageToSend, auth, db, userData, messages)
                val aiMessage = ChatMessage(
                    id = "ai_${System.currentTimeMillis()}",
                    message = response,
                    isFromUser = false
                )
                messages = messages + aiMessage
            } catch (e: Exception) {
                Log.e("SupaAI", "Error getting AI response: ${e.message}")
                val errorMessage = ChatMessage(
                    id = "error_${System.currentTimeMillis()}",
                    message = "Sorry, I'm having connection issues. Can you try again?",
                    isFromUser = false
                )
                messages = messages + errorMessage
            } finally {
                isLoading = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFFFF3E0))
    ) {
        // Header
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color(0xFF2196F3)
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.supa),
                    contentDescription = "Supa AI",
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .padding(end = 12.dp),
                    contentScale = ContentScale.Crop
                )
                Column {
                    Text(
                        text = "Supa AI",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 24.sp
                        ),
                        color = Color.White
                    )
                    Text(
                        text = "Your friendly AI companion",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }
        }

        // Messages
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(messages) { message ->
                MessageBubble(message = message)
            }
            
            if (isLoading) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Card(
                            modifier = Modifier
                                .padding(start = 8.dp),
                            shape = RoundedCornerShape(
                                topStart = 4.dp,
                                topEnd = 20.dp,
                                bottomStart = 20.dp,
                                bottomEnd = 20.dp
                            ),
                            colors = CardDefaults.cardColors(
                                containerColor = Color.White
                            )
                        ) {
                            TypingIndicator()
                        }
                    }
                }
            }
        }

        // Input area
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(25.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.White
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                OutlinedTextField(
                    value = currentMessage,
                    onValueChange = { currentMessage = it },
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp)
                        .focusRequester(focusRequester),
                    placeholder = {
                        Text(
                            text = "Type your message...",
                            color = Color(0xFF999999)
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        cursorColor = Color(0xFF2196F3)
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = { 
                            try {
                                sendMessage()
                            } catch (e: Exception) {
                                Log.e("SupaAI", "Error sending message: ${e.message}")
                            }
                        }
                    ),
                    maxLines = 3,
                    singleLine = false
                )
                
                IconButton(
                    onClick = { sendMessage() },
                    enabled = currentMessage.trim().isNotEmpty() && !isLoading,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            if (currentMessage.trim().isNotEmpty() && !isLoading) 
                                Color(0xFF2196F3) 
                            else Color(0xFFE0E0E0)
                        )
                ) {
                    Icon(
                        Icons.Default.Send,
                        contentDescription = "Send",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun MessageBubble(message: ChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isFromUser) Arrangement.End else Arrangement.Start
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .padding(
                    start = if (message.isFromUser) 40.dp else 8.dp,
                    end = if (message.isFromUser) 8.dp else 40.dp
                ),
            shape = RoundedCornerShape(
                topStart = if (message.isFromUser) 20.dp else 4.dp,
                topEnd = if (message.isFromUser) 4.dp else 20.dp,
                bottomStart = 20.dp,
                bottomEnd = 20.dp
            ),
            colors = CardDefaults.cardColors(
                containerColor = if (message.isFromUser) 
                    Color(0xFF2196F3) 
                else Color.White
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = message.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (message.isFromUser) Color.White else Color(0xFF333333),
                    lineHeight = 20.sp
                )
                
                Spacer(modifier = Modifier.height(4.dp))
                
                Text(
                    text = try {
                        LocalDateTime.parse(message.timestamp)
                            .format(DateTimeFormatter.ofPattern("HH:mm"))
                    } catch (e: Exception) {
                        "now"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (message.isFromUser) 
                        Color.White.copy(alpha = 0.7f) 
                    else Color(0xFF999999),
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

suspend fun getSupaAIResponse(
    userMessage: String, 
    auth: FirebaseAuth, 
    db: FirebaseFirestore, 
    userData: Map<String, Any>?,
    conversationHistory: List<ChatMessage>
): String {
    return try {
        // Get user's tasks and completions for context
        val userId = auth.currentUser?.uid ?: ""
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        
        val userDoc = db.collection("users").document(userId).get().await()
        val concepts = userDoc.get("concepts") as? List<String> ?: emptyList()
        
        var tasksContext = ""
        var completionsContext = ""
        
        if (concepts.isNotEmpty()) {
            val tasksList = mutableListOf<String>()
            val completionsList = mutableListOf<String>()
            
            for (conceptId in concepts) {
                val tasksSnapshot = db.collection("concepts").document(conceptId)
                    .collection("tasks").get().await()
                
                for (taskDoc in tasksSnapshot.documents) {
                    val repetition = taskDoc.getString("repetition") ?: "none"
                    val customDates = taskDoc.get("custom_dates") as? List<String> ?: emptyList()
                    
                    if (repetition == "daily" || today in customDates) {
                        val title = taskDoc.getString("title") ?: "Unknown Task"
                        val startTime = taskDoc.getString("start_time") ?: ""
                        val endTime = taskDoc.getString("end_time") ?: ""
                        tasksList.add("$title ($startTime - $endTime)")
                        
                        // Check completions for this task
                        val completionsSnapshot = taskDoc.reference.collection("completions")
                            .whereEqualTo("userId", userId).get().await()
                        
                        for (completionDoc in completionsSnapshot.documents) {
                            val completedAt = completionDoc.getString("completed_at") ?: ""
                            if (completedAt.startsWith(today)) {
                                val status = completionDoc.getString("status") ?: "unknown"
                                val completionType = completionDoc.getString("completion_type") ?: "unknown"
                                completionsList.add("$title: $status ($completionType)")
                            }
                        }
                    }
                }
            }
            
            tasksContext = if (tasksList.isNotEmpty()) {
                "Today's tasks: ${tasksList.joinToString(", ")}"
            } else {
                "No tasks scheduled for today"
            }
            
            completionsContext = if (completionsList.isNotEmpty()) {
                "Completed tasks: ${completionsList.joinToString(", ")}"
            } else {
                "No tasks completed yet today"
            }
        }

        // Extract user information
        val name = userData?.get("name") as? String ?: "there"
        val age = userData?.get("age") as? Long ?: 0
        val conditions = userData?.get("conditions") as? List<String> ?: emptyList()
        val interests = userData?.get("interests") as? List<String> ?: emptyList()
        val goals = userData?.get("goals") as? List<String> ?: emptyList()
        
        val userInfo = buildString {
            append("Name: $name")
            if (age > 0) append(", Age: $age")
            if (conditions.isNotEmpty()) append(", Conditions: ${conditions.joinToString(", ")}")
            if (interests.isNotEmpty()) append(", Interests: ${interests.joinToString(", ")}")
            if (goals.isNotEmpty()) append(", Goals: ${goals.joinToString(", ")}")
        }

        val systemPrompt = """
You are Supa AI, a helpful and friendly AI assistant for kids. You should be:
- Kind and supportive without being overly sweet
- Use natural, conversational language 
- Acknowledge their efforts and progress genuinely
- Be understanding and helpful
- Keep responses clear and not too long
- Use emojis sparingly and naturally
- Consider their age, conditions, and interests when responding

IMPORTANT - What You Can Do:
- Answer questions about tasks
- Provide encouragement and support
- Explain task details and schedules
- Give helpful reminders
- Chat about their interests and goals

IMPORTANT - What You CANNOT Do:
- You CANNOT add, edit, or delete tasks
- If they ask to add/modify tasks, say: "I can't change tasks directly, but you can ask your caregiver to help you add or modify tasks in the app!"
- Be friendly but clear about this limitation

About the child:
$userInfo

Tasks context:
$tasksContext
$completionsContext

Respond helpfully and encouragingly. If they ask about tasks, give them useful information. Be genuine and avoid being overly enthusiastic or childish. Consider their specific conditions and interests in your response.
        """.trimIndent()

        callGeminiAPIWithHistory(systemPrompt, conversationHistory, userMessage)
    } catch (e: Exception) {
        Log.e("SupaAI", "Error calling Gemini API: ${e.message}")
        "Sorry, I'm having connection issues right now. Try again in a moment."
    }
}

suspend fun callGeminiAPIWithHistory(systemPrompt: String, conversationHistory: List<ChatMessage>, currentMessage: String): String {
    return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${com.example.neuropal.config.ApiConfig.GEMINI_API_KEY}")
        val connection = url.openConnection() as HttpURLConnection
        
        connection.requestMethod = "POST"
        connection.setRequestProperty("Content-Type", "application/json")
        connection.doOutput = true
        
        // Get last 5 messages (excluding welcome message and current message)
        val recentMessages = conversationHistory
            .filter { it.id != "welcome" } // Exclude welcome message
            .takeLast(5) // Get last 5 messages
        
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
                        put("role", if (message.isFromUser) "user" else "model")
                        put("parts", org.json.JSONArray().apply {
                            put(JSONObject().apply {
                                put("text", message.message)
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

@Composable
fun TypingIndicator() {
    var animationState by remember { mutableStateOf(0) }
    
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(500)
            animationState = (animationState + 1) % 4
        }
    }
    
    Row(
        modifier = Modifier.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { index ->
            val alpha = when {
                animationState == 0 -> if (index == 0) 1f else 0.3f
                animationState == 1 -> if (index == 1) 1f else 0.3f
                animationState == 2 -> if (index == 2) 1f else 0.3f
                else -> 0.3f
            }
            
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        Color(0xFF666666).copy(alpha = alpha),
                        shape = CircleShape
                    )
            )
            
            if (index < 2) {
                Spacer(modifier = Modifier.width(4.dp))
            }
        }
    }
}