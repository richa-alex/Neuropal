package com.example.neuropal

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProfileSetupScreen(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onProfileSetupComplete: (String) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { 11 }) // 11 pages (10 questions + caregiver support for adults)
    var step by remember { mutableStateOf(0) } // 0: Questionnaire, 1: Confirmation, 2: Conditions
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    // Question answers
    var age by remember { mutableStateOf("") } // Changed to String for text input
    var gender by remember { mutableStateOf("") }
    var instructionPreference by remember { mutableStateOf("") }
    var overwhelmed by remember { mutableStateOf("") }
    var visualPreference by remember { mutableStateOf("") }
    var taskPreference by remember { mutableStateOf("") }
    var readingComfort by remember { mutableStateOf("") }
    var independence by remember { mutableStateOf("") }
    var rewardSystem by remember { mutableStateOf("") }
    var interfacePreference by remember { mutableStateOf("") }
    var caregiverSupport by remember { mutableStateOf("") }
    var conditions by remember { mutableStateOf(listOf<String>()) }
    var selectedUiMode by remember { mutableStateOf("") }
    var maxPage = 0

    // Validation errors
    var ageError by remember { mutableStateOf<String?>(null) }
    var genderError by remember { mutableStateOf<String?>(null) }
    var instructionPreferenceError by remember { mutableStateOf<String?>(null) }
    var overwhelmedError by remember { mutableStateOf<String?>(null) }
    var visualPreferenceError by remember { mutableStateOf<String?>(null) }
    var taskPreferenceError by remember { mutableStateOf<String?>(null) }
    var readingComfortError by remember { mutableStateOf<String?>(null) }
    var independenceError by remember { mutableStateOf<String?>(null) }
    var rewardSystemError by remember { mutableStateOf<String?>(null) }
    var interfacePreferenceError by remember { mutableStateOf<String?>(null) }
    var caregiverSupportError by remember { mutableStateOf<String?>(null) }

    // Fetch name from Firestore on load
    LaunchedEffect(Unit) {
        try {
            val userId = auth.currentUser?.uid ?: throw Exception("User not found")
            val doc = db.collection("users").document(userId).get().await()
            name = doc.getString("name") ?: throw Exception("Name not found")
        } catch (e: Exception) {
            error = "Failed to load user data: ${e.message}"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp),
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Logo placeholder
                Image(
                    painter = painterResource(id = R.drawable.brain), // Replace with your logo
                    contentDescription = "App Logo",
                    modifier = Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(12.dp))
                )

                when (step) {
                    0 -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = "User Preferences",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center
                            )

                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.fillMaxWidth()
                            ) { page ->
                                when (page) {
                                    0 -> {
                                        // Age input field
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "What is the user's age?",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            OutlinedTextField(
                                                value = age,
                                                onValueChange = {
                                                    age = it.filter { char -> char.isDigit() }
                                                    ageError = null
                                                },
                                                label = { Text("Enter age (e.g., 25)") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                isError = ageError != null,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            AnimatedVisibility(
                                                visible = ageError != null,
                                                enter = fadeIn(),
                                                exit = fadeOut()
                                            ) {
                                                ageError?.let {
                                                    Text(
                                                        text = it,
                                                        color = MaterialTheme.colorScheme.error,
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    1 -> RadioGroup(
                                        question = "What is the user's gender?",
                                        options = listOf("Male", "Female", "Other"),
                                        selectedOption = gender,
                                        onOptionSelected = { gender = it; genderError = null },
                                        error = genderError
                                    )
                                    2 -> RadioGroup(
                                        question = "How would you describe their preferred way of understanding instructions?",
                                        options = listOf("Short words with icons/visual cues", "Can follow longer sentences and instructions"),
                                        selectedOption = instructionPreference,
                                        onOptionSelected = { instructionPreference = it; instructionPreferenceError = null },
                                        error = instructionPreferenceError
                                    )
                                    3 -> RadioGroup(
                                        question = "Does the user get easily overwhelmed by too many choices or small text?",
                                        options = listOf("Yes", "No"),
                                        selectedOption = overwhelmed,
                                        onOptionSelected = { overwhelmed = it; overwhelmedError = null },
                                        error = overwhelmedError
                                    )
                                    4 -> RadioGroup(
                                        question = "Does the user respond better to bright visuals, emojis, or animated cues?",
                                        options = listOf("Yes", "No"),
                                        selectedOption = visualPreference,
                                        onOptionSelected = { visualPreference = it; visualPreferenceError = null },
                                        error = visualPreferenceError
                                    )
                                    5 -> RadioGroup(
                                        question = "Would they prefer to see tasks as pictures/routine cards (e.g., “Now / Next / Later”)?",
                                        options = listOf("Yes", "No"),
                                        selectedOption = taskPreference,
                                        onOptionSelected = { taskPreference = it; taskPreferenceError = null },
                                        error = taskPreferenceError
                                    )
                                    6 -> RadioGroup(
                                        question = "How comfortable is the user with reading and typing?",
                                        options = listOf("Prefers minimal reading/writing", "Can handle paragraphs, notes, and chatbots"),
                                        selectedOption = readingComfort,
                                        onOptionSelected = { readingComfort = it; readingComfortError = null },
                                        error = readingComfortError
                                    )
                                    7 -> RadioGroup(
                                        question = "Does the user usually manage their routine independently?",
                                        options = listOf("Needs guidance frequently", "Mostly self-managed"),
                                        selectedOption = independence,
                                        onOptionSelected = { independence = it; independenceError = null },
                                        error = independenceError
                                    )
                                    8 -> RadioGroup(
                                        question = "Would they enjoy having a reward system or points for completing tasks?",
                                        options = listOf("Yes (motivated by positive feedback)", "Not necessary"),
                                        selectedOption = rewardSystem,
                                        onOptionSelected = { rewardSystem = it; rewardSystemError = null },
                                        error = rewardSystemError
                                    )
                                    9 -> RadioGroup(
                                        question = "Do you think the user would benefit from a simplified, visually rich interface?",
                                        options = listOf("Definitely", "Probably not"),
                                        selectedOption = interfacePreference,
                                        onOptionSelected = { interfacePreference = it; interfacePreferenceError = null },
                                        error = interfacePreferenceError
                                    )
                                    10 -> RadioGroup(
                                        question = "Would you like caregiver support to manage tasks and routines?",
                                        options = listOf("Yes", "No"),
                                        selectedOption = caregiverSupport,
                                        onOptionSelected = { caregiverSupport = it; caregiverSupportError = null },
                                        error = caregiverSupportError,
                                        visible = age.toIntOrNull()?.let { it >= 18 } ?: false
                                    )
                                }
                            }

                            // Custom Pager Indicator
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                val pageCount = if (age.toIntOrNull()?.let { it >= 18 } == true) 11 else 10
                                repeat(pageCount) { index ->
                                    val color = if (pagerState.currentPage == index) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    }
                                    Box(
                                        modifier = Modifier
                                            .padding(4.dp)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = error != null,
                                enter = fadeIn(),
                                exit = fadeOut()
                            ) {
                                error?.let {
                                    Text(
                                        text = it,
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                if (pagerState.currentPage > 0) {
                                    Button(
                                        onClick = {
                                            coroutineScope.launch {
                                                pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondary
                                        )
                                    ) {
                                        Text("Previous")
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }

                                Button(
                                    onClick = {
                                        if (isLoading) return@Button
                                        error = null

                                        // Validate current question
                                        when (pagerState.currentPage) {
                                            0 -> {
                                                val ageInt = age.toIntOrNull()
                                                if (age.isBlank() || ageInt == null || ageInt < 0 || ageInt > 120) {
                                                    ageError = "Please enter a valid age (0-120)"
                                                    return@Button
                                                }
                                            }
                                            1 -> if (gender.isBlank()) {
                                                genderError = "Please select an option"
                                                return@Button
                                            }
                                            2 -> if (instructionPreference.isBlank()) {
                                                instructionPreferenceError = "Please select an option"
                                                return@Button
                                            }
                                            3 -> if (overwhelmed.isBlank()) {
                                                overwhelmedError = "Please select an option"
                                                return@Button
                                            }
                                            4 -> if (visualPreference.isBlank()) {
                                                visualPreferenceError = "Please select an option"
                                                return@Button
                                            }
                                            5 -> if (taskPreference.isBlank()) {
                                                taskPreferenceError = "Please select an option"
                                                return@Button
                                            }
                                            6 -> if (readingComfort.isBlank()) {
                                                readingComfortError = "Please select an option"
                                                return@Button
                                            }
                                            7 -> if (independence.isBlank()) {
                                                independenceError = "Please select an option"
                                                return@Button
                                            }
                                            8 -> if (rewardSystem.isBlank()) {
                                                rewardSystemError = "Please select an option"
                                                return@Button
                                            }
                                            9 -> if (interfacePreference.isBlank()) {
                                                interfacePreferenceError = "Please select an option"
                                                return@Button
                                            }
                                            10 -> if (age.toIntOrNull()?.let { it >= 18 } == true && caregiverSupport.isBlank()) {
                                                caregiverSupportError = "Please select an option"
                                                return@Button
                                            }
                                        }

                                        maxPage = if (age.toIntOrNull()?.let { it >= 18 } == true) 10 else 9
                                        if (pagerState.currentPage < maxPage) {
                                            coroutineScope.launch {
                                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                            }
                                        } else {
                                            // Final validation
                                            val ageInt = age.toIntOrNull()
                                            if (ageInt == null || ageInt < 0 || ageInt > 120 || gender.isBlank() ||
                                                instructionPreference.isBlank() || overwhelmed.isBlank() || visualPreference.isBlank() ||
                                                taskPreference.isBlank() || readingComfort.isBlank() || independence.isBlank() ||
                                                rewardSystem.isBlank() || interfacePreference.isBlank() ||
                                                (ageInt >= 18 && caregiverSupport.isBlank())
                                            ) {
                                                error = "Please answer all questions"
                                                return@Button
                                            }

                                            // Calculate childlikeScore (only for <18)
                                            var childlikeScore = 0
                                            if (ageInt < 18) childlikeScore++ // Count age <18 as a point
                                            if (instructionPreference == "Short words with icons/visual cues") childlikeScore++
                                            if (overwhelmed == "Yes") childlikeScore++
                                            if (visualPreference == "Yes") childlikeScore++
                                            if (taskPreference == "Yes") childlikeScore++
                                            if (readingComfort == "Prefers minimal reading/writing") childlikeScore++
                                            if (independence == "Needs guidance frequently") childlikeScore++
                                            if (rewardSystem == "Yes (motivated by positive feedback)") childlikeScore++
                                            if (interfacePreference == "Definitely") childlikeScore++

                                            // Determine userType and uiType
                                            val isAdultAge = ageInt >= 18
                                            val userType = if (isAdultAge && caregiverSupport == "No") "adult" else "child"
                                            val uiType = if (isAdultAge) {
                                                "adult"
                                            } else {
                                                if (childlikeScore >= 5) "child" else "adult"
                                            }
                                            selectedUiMode = if (uiType == "child") "Group A: Childlike UI" else "Group B: Adult UI"
                                            step = 1
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(start = 8.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                    ),
                                    enabled = !isLoading
                                ) {
                                    Text(if (pagerState.currentPage < maxPage) "Next" else "Submit")
                                }
                            }
                        }
                    }
                    1 -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = "Selected UI Mode",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = selectedUiMode,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = { step = 2 },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                ),
                                enabled = !isLoading
                            ) {
                                Text("Proceed")
                            }
                        }
                    }
                    2 -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = "Conditions",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center
                            )
                            CheckboxGroup(
                                question = "Which conditions apply? (Optional)",
                                options = listOf("Autism (Level 1&2)", "ADHD+ADD", "SPD", "OCD", "ASD+ADHD", "Anxiety"),
                                selectedOptions = conditions,
                                onOptionSelected = { conditions = it }
                            )
                            AnimatedVisibility(
                                visible = error != null,
                                enter = fadeIn(),
                                exit = fadeOut()
                            ) {
                                error?.let {
                                    Text(
                                        text = it,
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    if (isLoading) return@Button
                                    isLoading = true
                                    coroutineScope.launch {
                                        try {
                                            val userId = auth.currentUser?.uid ?: throw Exception("User not found")
                                            val ageInt = age.toIntOrNull() ?: throw Exception("Invalid age")
                                            val isAdultAge = ageInt >= 18
                                            val userType = if (isAdultAge && caregiverSupport == "No") "adult" else "child"
                                            val uiType = if (isAdultAge) {
                                                "adult"
                                            } else {
                                                // Recalculate childlikeScore for consistency
                                                var childlikeScore = 0
                                                if (ageInt < 18) childlikeScore++
                                                if (instructionPreference == "Short words with icons/visual cues") childlikeScore++
                                                if (overwhelmed == "Yes") childlikeScore++
                                                if (visualPreference == "Yes") childlikeScore++
                                                if (taskPreference == "Yes") childlikeScore++
                                                if (readingComfort == "Prefers minimal reading/writing") childlikeScore++
                                                if (independence == "Needs guidance frequently") childlikeScore++
                                                if (rewardSystem == "Yes (motivated by positive feedback)") childlikeScore++
                                                if (interfacePreference == "Definitely") childlikeScore++
                                                if (childlikeScore >= 5) "child" else "adult"
                                            }
                                            db.collection("users").document(userId).update(
                                                mapOf(
                                                    "age" to ageInt,
                                                    "gender" to gender,
                                                    "ui_mode" to selectedUiMode,
                                                    "ui_type" to uiType,
                                                    "type" to userType,
                                                    "conditions" to conditions,
                                                    "caregiver_support" to (caregiverSupport == "Yes"),
                                                    "points" to 0,
                                                    "avatar" to "child.png", // Use child.png instead of emoji
                                                    "rewards" to mapOf<String, Any>()
                                                )
                                            ).await()
                                            isLoading = false
                                            onProfileSetupComplete(userType)
                                            Toast.makeText(context, "Profile setup completed!", Toast.LENGTH_SHORT).show()
                                        } catch (e: Exception) {
                                            error = "Profile setup failed: ${e.message}"
                                            isLoading = false
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                ),
                                enabled = !isLoading
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Text("Submit")
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RadioGroup(
    question: String,
    options: List<String>,
    selectedOption: String,
    onOptionSelected: (String) -> Unit,
    error: String?,
    visible: Boolean = true
) {
    AnimatedVisibility(visible = visible) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            shape = RoundedCornerShape(12.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = question,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOptionSelected(option) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedOption == option,
                            onClick = { onOptionSelected(option) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = MaterialTheme.colorScheme.primary,
                                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                        Text(
                            text = option,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
                AnimatedVisibility(
                    visible = error != null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    error?.let {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CheckboxGroup(
    question: String,
    options: List<String>,
    selectedOptions: List<String>,
    onOptionSelected: (List<String>) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = question,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            options.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val newSelection = if (option in selectedOptions) {
                                selectedOptions - option
                            } else {
                                selectedOptions + option
                            }
                            onOptionSelected(newSelection)
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = option in selectedOptions,
                        onCheckedChange = {
                            val newSelection = if (it) {
                                selectedOptions + option
                            } else {
                                selectedOptions - option
                            }
                            onOptionSelected(newSelection)
                        },
                        colors = CheckboxDefaults.colors(
                            checkedColor = MaterialTheme.colorScheme.primary,
                            uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                    Text(
                        text = option,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }
    }
}