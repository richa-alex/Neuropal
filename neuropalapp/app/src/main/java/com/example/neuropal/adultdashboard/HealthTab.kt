package com.example.neuropal.adultuser

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import com.example.neuropal.FirebaseHealthRecord
import com.example.neuropal.deleteOldestHealthRecords
import com.example.neuropal.loadAdultFirebaseRecords
import com.example.neuropal.syncHealthData
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineScope
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.samsung.android.sdk.health.data.HealthDataService
import com.samsung.android.sdk.health.data.HealthDataStore
import com.samsung.android.sdk.health.data.error.HealthDataException
import com.samsung.android.sdk.health.data.error.ResolvablePlatformException
import com.samsung.android.sdk.health.data.permission.AccessType
import com.samsung.android.sdk.health.data.permission.Permission
import com.samsung.android.sdk.health.data.request.DataType
import com.samsung.android.sdk.health.data.request.DataTypes
import com.samsung.android.sdk.health.data.request.LocalDateFilter
import com.samsung.android.sdk.health.data.request.LocalTimeFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.parcelize.RawValue
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.coroutines.cancellation.CancellationException

// Colors from TaskDialog
private val Purple = Color(0xFF6750A4)
private val Surface = Color(0xFFFFFFFF)
private val OnSurface = Color(0xFF1C1B1F)
private val Error = Color(0xFFB3261E)

// Data Models
data class GroupedData(
    val count: Long,
    val startTime: LocalDateTime,
)

data class HeartRateData(
    val averageHeartRate: Double,
    val maxHeartRate: Double,
    val minHeartRate: Double,
    val hourly: ArrayList<GroupedData>
)

data class SleepData(
    val totalSleepTime: Long, // in minutes
    val deepSleepTime: Long,
    val lightSleepTime: Long,
    val remSleepTime: Long,
    val awakeTime: Long
)

data class StepData(
    val count: Long,
    var goal: Int,
    val hourly: ArrayList<GroupedData>
)

data class ComprehensiveHealthData(
    val steps: StepData,
    val heartRate: HeartRateData,
    val sleep: SleepData,
    val lastUpdated: LocalDateTime
)

data class HealthError(
    var error: HealthDataException,
    var code: String,
    var description: String,
    var resolvable: Boolean
)

// Theme Colors
val DarkGrey17 = Color(0xFF17171a)
val DarkGrey21 = Color(0xFF212124)
val DarkGrey2d = Color(0xFF2d2d30)
val Grey97 = Color(0xFF97979c)
val AppleGreen = Color(0xFF0fcf6e)
val AlmostWhite = Color(0xFFfdfdff)
val MiddleGrey3a = Color(0xCC3a3a3d)

// Custom Typography
val HealthTypography = Typography(
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 16.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 30.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 26.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 21.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 17.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 18.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 42.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
        fontWeight = FontWeight.SemiBold
    )
)

// Custom Progress Indicator
@Composable
fun CustomLinearProgressIndicator(
    modifier: Modifier,
    progress: Float,
    roundedCornerSize: Dp,
    backgroundColor: Color,
    progressColor: Color = Purple,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(roundedCornerSize))
            .background(backgroundColor)
    ) {
        Box(
            modifier = Modifier
                .background(progressColor)
                .fillMaxHeight()
                .fillMaxWidth(progress)
        )
    }
}

// Steps Summary Card
@Composable
fun StepsFromTodayCard(
    stepCount: Long,
    stepGoal: Int
) {
    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFD3D3D3)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(0.dp)
    ) {
        val stepProgress = if (stepGoal > 0) (stepCount.toFloat() / stepGoal.toFloat()).coerceIn(0f, 1f) else 0f
        
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(30.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Steps",
                style = HealthTypography.titleSmall,
                color = Purple,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(200.dp)
            ) {
                // Arc meter
                Canvas(modifier = Modifier.size(200.dp)) {
                    val strokeWidth = 20.dp.toPx()
                    val sweepAngle = 240f * stepProgress
                    
                    // Background arc
                    drawArc(
                        color = MiddleGrey3a,
                        startAngle = 150f,
                        sweepAngle = 240f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    
                    // Progress arc
                    drawArc(
                        color = AppleGreen,
                        startAngle = 150f,
                        sweepAngle = sweepAngle,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
                
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "%,d".format(stepCount),
                        style = HealthTypography.labelLarge.copy(fontSize = 36.sp),
                        color = Purple
                    )
                    Text(
                        text = "of %,d".format(stepGoal),
                        style = HealthTypography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }
    }
}

// Heart Rate Card
@Composable
fun HeartRateCard(heartRate: HeartRateData) {
    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFD3D3D3)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(30.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Heart Rate",
                style = HealthTypography.titleSmall,
                color = Purple,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            
            // Arc meter with heart icon
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(200.dp)
            ) {
                // Calculate percentage (assuming 60-100 bpm is normal range)
                val minBpm = 40f
                val maxBpm = 120f
                val currentBpm = heartRate.averageHeartRate.toFloat().coerceIn(minBpm, maxBpm)
                val percentage = ((currentBpm - minBpm) / (maxBpm - minBpm)).coerceIn(0f, 1f)
                
                Canvas(modifier = Modifier.size(200.dp)) {
                    val strokeWidth = 20.dp.toPx()
                    val sweepAngle = 240f * percentage
                    
                    // Background arc
                    drawArc(
                        color = MiddleGrey3a,
                        startAngle = 150f,
                        sweepAngle = 240f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    
                    // Progress arc
                    drawArc(
                        color = Color(0xFFE91E63),
                        startAngle = 150f,
                        sweepAngle = sweepAngle,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    
                    // Inner dashed circle
                    val dashWidth = 4.dp.toPx()
                    val dashGap = 8.dp.toPx()
                    val radius = size.width / 2 - 60.dp.toPx()
                    val circumference = 2 * Math.PI * radius
                    val dashCount = (circumference / (dashWidth + dashGap)).toInt()
                    
                    for (i in 0 until dashCount) {
                        val angle = (360f / dashCount) * i
                        val startAngle = angle - 90f
                        drawArc(
                            color = Color(0xFF80CBC4),
                            startAngle = startAngle,
                            sweepAngle = (dashWidth / (dashWidth + dashGap)) * (360f / dashCount),
                            useCenter = false,
                            style = Stroke(width = 3.dp.toPx())
                        )
                    }
                }
                
                // Heart icon with BPM value
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = "Heart",
                        tint = Color(0xFFE91E63),
                        modifier = Modifier.size(60.dp)
                    )
                    Text(
                        text = "${heartRate.averageHeartRate.toInt()}",
                        style = HealthTypography.labelLarge.copy(fontSize = 36.sp),
                        color = Purple
                    )
                    Text(
                        text = "avg",
                        style = HealthTypography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun HeartRateMetric(label: String, value: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Parse value to separate number and "bpm"
        val parts = value.split(" ")
        val number = parts.getOrNull(0) ?: value
        val unit = parts.getOrNull(1) ?: ""
        
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 4.dp)
        ) {
            Text(
                text = number,
                style = HealthTypography.titleMedium,
                color = Purple
            )
            if (unit.isNotEmpty()) {
                Text(
                    text = unit,
                    style = HealthTypography.labelSmall.copy(fontSize = 10.sp),
                    color = Purple.copy(alpha = 0.7f),
                    modifier = Modifier.padding(start = 2.dp, bottom = 2.dp)
                )
            }
        }
        Text(
            text = label,
            style = HealthTypography.labelSmall,
            color = Color.White
        )
    }
}

// Sleep Card
@Composable
fun SleepCard(sleep: SleepData) {
    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFD3D3D3)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(0.dp)
    ) {
        val maxSleepMinutes = 8 * 60 // 8 hours in minutes
        val sleepProgress = (sleep.totalSleepTime.toFloat() / maxSleepMinutes).coerceIn(0f, 1f)
        
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(30.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Sleep",
                style = HealthTypography.titleSmall,
                color = Purple,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(180.dp)
            ) {
                // Circular meter
                Canvas(modifier = Modifier.size(180.dp)) {
                    val strokeWidth = 18.dp.toPx()
                    val sweepAngle = 360f * sleepProgress
                    
                    // Background circle
                    drawArc(
                        color = MiddleGrey3a,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    
                    // Progress circle
                    drawArc(
                        color = Color(0xFF9C27B0), // Purple for sleep
                        startAngle = -90f,
                        sweepAngle = sweepAngle,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
                
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${sleep.totalSleepTime / 60}h ${sleep.totalSleepTime % 60}m",
                        style = HealthTypography.titleLarge.copy(fontSize = 32.sp),
                        color = Purple
                    )
                    Text(
                        text = "of 8h",
                        style = HealthTypography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }
    }
}

// Comprehensive Health Content
@Composable
fun ComprehensiveHealthContent(
    healthData: ComprehensiveHealthData
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // Steps Card
        Row(modifier = Modifier.fillMaxWidth()) {
            StepsFromTodayCard(healthData.steps.count, healthData.steps.goal)
        }
        Spacer(Modifier.height(20.dp))

        // Heart Rate Card
        HeartRateCard(healthData.heartRate)
        Spacer(Modifier.height(20.dp))

        // Sleep Card
        SleepCard(healthData.sleep)
        Spacer(Modifier.height(20.dp))
    }
}

// Samsung Health SDK Permissions
object Permissions {
    val PERMISSIONS = setOf<Permission>(
        Permission.of(DataTypes.STEPS, AccessType.READ),
        Permission.of(DataTypes.STEPS_GOAL, AccessType.READ),
        Permission.of(DataTypes.HEART_RATE, AccessType.READ),
        Permission.of(DataTypes.SLEEP, AccessType.READ)
    )
}

// Health Data Manager
class HealthDataManager(private val healthDataStore: HealthDataStore) {

    suspend fun arePermissionsGranted(): Boolean {
        return try {
            val grantedPermissions = healthDataStore.getGrantedPermissions(Permissions.PERMISSIONS)
            val hasAllPermissions = grantedPermissions.containsAll(Permissions.PERMISSIONS)
            Log.d("HealthDataManager", "Granted permissions: $grantedPermissions")
            Log.d("HealthDataManager", "Required permissions: ${Permissions.PERMISSIONS}")
            Log.d("HealthDataManager", "Has all permissions: $hasAllPermissions")
            hasAllPermissions
        } catch (e: HealthDataException) {
            Log.e("HealthDataManager", "Error checking permissions: ${e.message}", e)
            false
        }
    }

    suspend fun requestPermissions(activity: Activity): Boolean {
        return try {
            Log.d("HealthDataManager", "Requesting permissions: ${Permissions.PERMISSIONS}")
            val result = healthDataStore.requestPermissions(Permissions.PERMISSIONS, activity)
            val hasAllPermissions = result.containsAll(Permissions.PERMISSIONS)
            Log.d("HealthDataManager", "Permission request result: $result")
            Log.d("HealthDataManager", "Has all permissions after request: $hasAllPermissions")
            hasAllPermissions
        } catch (e: HealthDataException) {
            Log.e("HealthDataManager", "Error requesting permissions: ${e.message}", e)
            false
        }
    }

    suspend fun readStepGoal(): Int {
        return try {
            if (!arePermissionsGranted()) {
                Log.w("HealthDataManager", "Permissions not granted, using default goal")
                return 10000
            }

            val startDate = LocalDate.now()
            val endDate = LocalDate.now().plusDays(1)
            val readRequest = DataType.StepsGoalType.LAST
                .requestBuilder
                .setLocalDateFilter(LocalDateFilter.of(startDate, endDate))
                .build()

            val result = healthDataStore.aggregateData(readRequest)
            var stepGoal = 0
            result.dataList.forEach { data ->
                data.value?.let { stepGoal = it }
            }
            if (stepGoal == 0) stepGoal = 10000 // Default if no goal set
            Log.d("HealthDataManager", "Step goal read: $stepGoal")
            stepGoal
        } catch (e: HealthDataException) {
            Log.e("HealthDataManager", "Error reading step goal: ${e.message}", e)
            if (e.errorCode == 2003) {
                Log.w("HealthDataManager", "Policy error (2003) - permissions may not be properly granted")
            }
            10000 // Default goal
        }
    }

    suspend fun readStepData(): StepData {
        val stepGoal = readStepGoal()

        val startOfDay = LocalDateTime.now().with(LocalTime.MIN)
        val endOfDay = LocalDateTime.now().with(LocalTime.MAX)

        val localTimeFilter = LocalTimeFilter.of(startOfDay, endOfDay)

        val readRequest = DataType.StepsType.TOTAL
            .requestBuilder
            .setLocalTimeFilter(localTimeFilter)
            .build()

        return try {
            val result = healthDataStore.aggregateData(readRequest)
            var latestStepCount = 0L
            result.dataList.forEach { data ->
                Log.d("HealthDataManager", "Step entry: ${data.value}, Start time: ${data.startTime}, End time: ${data.endTime}")
                data.value?.let { latestStepCount = it }
            }
            Log.d("HealthDataManager", "Latest steps: $latestStepCount")
            StepData(latestStepCount, stepGoal, ArrayList())
        } catch (e: HealthDataException) {
            Log.e("HealthDataManager", "Error reading step data: ${e.message}", e)
            StepData(0L, stepGoal, ArrayList())
        }
    }

    suspend fun readHeartRateData(): HeartRateData {
        return try {
            if (!arePermissionsGranted()) {
                Log.w("HealthDataManager", "Permissions not granted, returning default heart rate data")
                return HeartRateData(0.0, 0.0, 0.0, ArrayList())
            }
            
            // Try to get heart rate data from the last 7 days for better chance of finding data
            val startDate = LocalDate.now().minusDays(7)
            val endDate = LocalDate.now().plusDays(1)
            val localDateFilter = LocalDateFilter.of(startDate, endDate)

            Log.d("HealthDataManager", "Querying heart rate from $startDate to $endDate")

            var avgHeartRate = 0.0
            var maxHeartRate = 0.0
            var minHeartRate = 0.0

            // Get max heart rate
            val maxRequest = DataType.HeartRateType.MAX
                .requestBuilder
                .setLocalDateFilter(localDateFilter)
                .build()

            val maxResult = healthDataStore.aggregateData(maxRequest)
            if (maxResult.dataList.isNotEmpty()) {
                maxHeartRate = maxResult.dataList.lastOrNull()?.value?.toDouble() ?: 0.0
                Log.d("HealthDataManager", "Found max heart rate: $maxHeartRate")
            }

            // Get min heart rate
            val minRequest = DataType.HeartRateType.MIN
                .requestBuilder
                .setLocalDateFilter(localDateFilter)
                .build()

            val minResult = healthDataStore.aggregateData(minRequest)
            if (minResult.dataList.isNotEmpty()) {
                minHeartRate = minResult.dataList.lastOrNull()?.value?.toDouble() ?: 0.0
                Log.d("HealthDataManager", "Found min heart rate: $minHeartRate")
            }

            // Calculate average from max/min if we have data
            if (maxHeartRate > 0.0 && minHeartRate > 0.0) {
                avgHeartRate = (maxHeartRate + minHeartRate) / 2.0
            } else if (maxHeartRate > 0.0) {
                // If we only have max, use it as a rough estimate
                avgHeartRate = maxHeartRate * 0.85 // Rough estimate
            } else if (minHeartRate > 0.0) {
                // If we only have min, use it as a rough estimate  
                avgHeartRate = minHeartRate * 1.15 // Rough estimate
            }

            Log.d("HealthDataManager", "Heart Rate -> Max: $maxHeartRate, Min: $minHeartRate, Avg: $avgHeartRate")
            HeartRateData(avgHeartRate, maxHeartRate, minHeartRate, ArrayList())
        } catch (e: HealthDataException) {
            Log.e("HealthDataManager", "Error reading heart rate data: ${e.message}", e)
            HeartRateData(0.0, 0.0, 0.0, ArrayList())
        }
    }

    suspend fun readSleepData(): SleepData {
        return try {
            if (!arePermissionsGranted()) {
                Log.w("HealthDataManager", "Permissions not granted, returning default sleep data")
                return SleepData(0, 0, 0, 0, 0)
            }

            // Get sleep data from the last 2 days, but process it more carefully
            val endDate = LocalDate.now().plusDays(1)
            val startDate = endDate.minusDays(2)
            
            Log.d("HealthDataManager", "Querying sleep data from $startDate to $endDate")
            
            val readRequest = DataType.SleepType.TOTAL_DURATION
                .requestBuilder
                .setLocalDateFilter(LocalDateFilter.of(startDate, endDate))
                .build()
            val result = healthDataStore.aggregateData(readRequest)

            var latestSleepTime: @RawValue Duration = Duration.ZERO
            
            Log.d("HealthDataManager", "Sleep data entries found: ${result.dataList.size}")
            
            // Process sleep data more carefully
            if (result.dataList.isNotEmpty()) {
                // Log all entries to see what we're getting
                result.dataList.forEachIndexed { index, data ->
                    val duration = data.value ?: Duration.ZERO
                    Log.d("HealthDataManager", "Sleep entry $index: ${duration.toMinutes()}min, Start: ${data.startTime}, End: ${data.endTime}")
                    
                    // Only consider reasonable sleep durations (1 hour to 12 hours)
                    if (duration.toMinutes() in 60..720) {
                        latestSleepTime = duration
                        Log.d("HealthDataManager", "Using sleep duration: ${duration.toMinutes()}min")
                    } else {
                        Log.d("HealthDataManager", "Skipping unreasonable sleep duration: ${duration.toMinutes()}min")
                    }
                }
                
                // If no reasonable sleep found, try the most recent entry anyway
                if (latestSleepTime == Duration.ZERO && result.dataList.isNotEmpty()) {
                    result.dataList.lastOrNull()?.value?.let { 
                        if (it.toMinutes() > 0) {
                            latestSleepTime = it
                            Log.d("HealthDataManager", "Using fallback sleep: ${it.toMinutes()}min")
                        }
                    }
                }
            } else {
                Log.d("HealthDataManager", "No sleep data found in the specified range")
            }

            Log.d("HealthDataManager", "Latest sleep session: ${latestSleepTime.toMinutes()}min")
            SleepData(latestSleepTime.toMinutes(), 0, 0, 0, 0)
        } catch (e: HealthDataException) {
            Log.e("HealthDataManager", "Error reading sleep data: ${e.message}", e)
            Log.e("HealthDataManager", "Error code: ${e.errorCode}")
            SleepData(0, 0, 0, 0, 0)
        }
    }

    suspend fun readComprehensiveHealthData(): ComprehensiveHealthData {
        val startTime = LocalDateTime.now()
        val steps = readStepData()
        val heartRate = readHeartRateData()
        val sleep = readSleepData()
        Log.d("HealthDataManager", "Comprehensive data: steps=${steps.count}, heartRate=${heartRate.averageHeartRate}, sleep=${sleep.totalSleepTime}")
        return ComprehensiveHealthData(steps, heartRate, sleep, startTime)
    }
}

// ViewModel
class HealthViewModel(private val healthDataManager: HealthDataManager) {
    private val _state = MutableStateFlow(
        State(
            permissionRequested = false,
            permissionsGranted = false,
            healthData = null,
            refresh = false,
            errorLevel = null,
        )
    )
    val state: StateFlow<State> = _state

    fun checkPermissions() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val permissionsGranted = healthDataManager.arePermissionsGranted()
                Log.d("HealthViewModel", "Permissions granted: $permissionsGranted")
                _state.update { currentState ->
                    currentState.copy(
                        permissionRequested = true,
                        permissionsGranted = permissionsGranted
                    )
                }
                if (permissionsGranted) {
                    readHealthData() // Fetch data immediately if permissions are granted
                }
            } catch (healthDataException: HealthDataException) {
                Log.e("HealthViewModel", "Error checking permissions: ${healthDataException.message}", healthDataException)
                handleHealthDataException(healthDataException)
            }
        }
    }

    fun refresh() {
        _state.update { currentState ->
            currentState.copy(
                refresh = true,
                errorLevel = null // Clear previous errors on refresh
            )
        }
        readHealthData()
    }

    fun readHealthData() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val healthData = healthDataManager.readComprehensiveHealthData()
                Log.d("HealthViewModel", "Health data fetched: steps=${healthData.steps.count}, heartRate=${healthData.heartRate.averageHeartRate}, sleep=${healthData.sleep.totalSleepTime}")
                _state.update { currentState ->
                    currentState.copy(
                        healthData = healthData,
                        errorLevel = null,
                        refresh = false
                    )
                }
            } catch (healthDataException: HealthDataException) {
                Log.e("HealthViewModel", "Error fetching health data: ${healthDataException.message}", healthDataException)
                handleHealthDataException(healthDataException)
            } finally {
                _state.update { currentState ->
                    currentState.copy(refresh = false)
                }
            }
        }
    }

    fun userAcceptedPermissions(agreed: Boolean) {
        Log.d("HealthViewModel", "User accepted permissions: $agreed")
        _state.update { currentState ->
            currentState.copy(
                permissionRequested = false,
                permissionsGranted = agreed
            )
        }
        if (agreed) {
            readHealthData() // Fetch data immediately after permissions are accepted
        }
    }

    fun handleHealthDataException(healthDataException: HealthDataException) {
        val errorMessage = healthDataException.errorMessage
        val errorCode = healthDataException.errorCode ?: 0
        val healthError = HealthError(healthDataException, errorCode.toString(), errorMessage, false)

        if (healthDataException is ResolvablePlatformException && healthDataException.hasResolution) {
            healthError.resolvable = true
        }

        if (errorCode == 2003) {
            Log.w("HealthViewModel", "Policy error (2003) - Samsung Health permissions may not be properly granted")
            Log.w("HealthViewModel", "Please ensure Samsung Health app is installed and permissions are granted")
        }

        _state.update { currentState ->
            currentState.copy(
                errorLevel = healthError,
                refresh = false
            )
        }
    }
}

data class State(
    val permissionRequested: Boolean,
    val permissionsGranted: Boolean,
    val healthData: ComprehensiveHealthData?,
    val refresh: Boolean,
    val errorLevel: HealthError?,
)

// Main Health Tab Screen
@Composable
fun HealthTab(
    context: Context
) {
    val auth = FirebaseAuth.getInstance()
    val db = FirebaseFirestore.getInstance()
    val coroutineScope = rememberCoroutineScope()
    val prefs = context.getSharedPreferences("neuropal_prefs", Context.MODE_PRIVATE)
    
    var healthDataStore by remember { mutableStateOf<HealthDataStore?>(null) }
    var healthDataManager by remember { mutableStateOf<HealthDataManager?>(null) }
    var viewModel by remember { mutableStateOf<HealthViewModel?>(null) }
    var selectedTab by remember { mutableStateOf(0) }
    var syncEnabled by remember { mutableStateOf(prefs.getBoolean("health_sync_enabled", false)) }
    var lastSyncTime by remember { 
        mutableStateOf(
            prefs.getString("last_health_sync", null)?.let { 
                try { LocalDateTime.parse(it) } catch (e: Exception) { null }
            }
        )
    }
    var firebaseRecords by remember { mutableStateOf<List<FirebaseHealthRecord>>(emptyList()) }
    var isLoadingRecords by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        try {
            healthDataStore = HealthDataService.getStore(context)
            healthDataManager = HealthDataManager(healthDataStore!!)
            viewModel = HealthViewModel(healthDataManager!!)
            viewModel!!.checkPermissions()
            
            // Load Firebase records
            loadAdultFirebaseRecords(auth, db) { records ->
                firebaseRecords = records
            }
        } catch (e: Exception) {
            Log.e("HealthTab", "Failed to initialize Samsung Health SDK: ${e.message}", e)
        }
    }

    // Auto sync effect
    LaunchedEffect(syncEnabled) {
        if (syncEnabled && healthDataManager != null) {
            while (syncEnabled) {
                syncHealthData(healthDataManager!!, auth, db, prefs) { newSyncTime, dataSynced ->
                    lastSyncTime = newSyncTime
                    if (dataSynced) {
                        coroutineScope.launch {
                            loadAdultFirebaseRecords(auth, db) { records ->
                                firebaseRecords = records
                            }
                        }
                    }
                }
                delay(10 * 60 * 1000)
            }
        }
    }

    viewModel?.let { vm ->
        val state by vm.state.collectAsStateWithLifecycle()
        val refreshState = state.refresh
        var errorDescription = ""
        var errorCode = ""

        state.errorLevel?.let { healthError ->
            errorDescription = healthError.description
            errorCode = healthError.code
            if (healthError.resolvable) {
                LaunchedEffect(healthError) {
                    (healthError.error as? ResolvablePlatformException)?.resolve(context as Activity)
                }
            }
        }

        if (state.permissionRequested && !state.permissionsGranted) {
            LaunchedEffect(Unit) {
                try {
                    val result = healthDataManager!!.requestPermissions(context as Activity)
                    vm.userAcceptedPermissions(result)
                } catch (healthDataException: HealthDataException) {
                    Log.e("HealthTab", "Permission request failed: ${healthDataException.message}", healthDataException)
                    vm.handleHealthDataException(healthDataException)
                } catch (cancellationException: CancellationException) {
                    Log.i("HealthTab", "Permission request cancelled: ${cancellationException.message}")
                }
            }
        }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(16.dp)
            ) {
                // Header with title, sync time, and history icon
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (selectedTab == 0) "Today" else "History",
                            style = MaterialTheme.typography.titleLarge,
                            color = Purple
                        )
                        if (selectedTab == 0 && lastSyncTime != null) {
                            Text(
                                text = "• ${lastSyncTime!!.format(DateTimeFormatter.ofPattern("HH:mm"))}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Purple.copy(alpha = 0.7f)
                            )
                        }
                    }
                    
                    IconButton(
                        onClick = { selectedTab = if (selectedTab == 0) 1 else 0 }
                    ) {
                        Icon(
                            imageVector = if (selectedTab == 0) Icons.Default.CalendarToday else Icons.Default.AccessTime,
                            contentDescription = if (selectedTab == 0) "View History" else "View Today",
                            tint = Purple,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Sync controls
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Auto Sync",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (syncEnabled) "Syncing every 10 minutes" else "Sync disabled",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = syncEnabled,
                        onCheckedChange = { 
                            val newState = it && state.permissionsGranted
                            syncEnabled = newState
                            prefs.edit().putBoolean("health_sync_enabled", newState).apply()
                        },
                        enabled = state.permissionsGranted
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            when (selectedTab) {
                0 -> HealthMainScreen(
                    healthData = state.healthData,
                    refreshState = refreshState,
                    permissionsGranted = state.permissionsGranted,
                    errorCode = errorCode,
                    errorDescription = errorDescription,
                    permissionsInvoked = {
                        CoroutineScope(Dispatchers.IO).launch {
                            try {
                                val result = healthDataManager!!.requestPermissions(context as Activity)
                                vm.userAcceptedPermissions(result)
                            } catch (healthDataException: HealthDataException) {
                                Log.e("HealthTab", "Permission request failed: ${healthDataException.message}", healthDataException)
                                vm.handleHealthDataException(healthDataException)
                            } catch (cancellationException: CancellationException) {
                                Log.i("HealthTab", "Permission request cancelled: ${cancellationException.message}")
                            }
                        }
                    },
                    refresh = { vm.refresh() }
                )
                1 -> HealthHistoryScreen(
                    records = firebaseRecords,
                    isLoading = isLoadingRecords,
                    onRefresh = {
                        isLoadingRecords = true
                        loadAdultFirebaseRecords(auth, db) { records ->
                            firebaseRecords = records
                            isLoadingRecords = false
                        }
                    },
                    onDeleteOldest = {
                        isLoadingRecords = true
                        deleteOldestHealthRecords(auth, db, 10) { success ->
                            if (success) {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        message = "Successfully deleted oldest 10 records",
                                        duration = SnackbarDuration.Short
                                    )
                                }
                                loadAdultFirebaseRecords(auth, db) { records ->
                                    firebaseRecords = records
                                    isLoadingRecords = false
                                }
                            } else {
                                isLoadingRecords = false
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        message = "Failed to delete records. Check logs.",
                                        duration = SnackbarDuration.Long
                                    )
                                }
                            }
                        }
                    }
                )
            }
            }
        }
    } ?: run {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
    }
}

// Main Screen
@Composable
fun HealthMainScreen(
    healthData: ComprehensiveHealthData?,
    refreshState: Boolean,
    permissionsGranted: Boolean,
    errorCode: String,
    errorDescription: String,
    permissionsInvoked: () -> Unit,
    refresh: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        if (refreshState) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            if (!permissionsGranted) {
                Button(
                    onClick = { permissionsInvoked() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Purple,
                        contentColor = Color.White
                    )
                ) {
                    Text("Connect Health Data")
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
        ) {
            item {
                Spacer(Modifier.height(16.dp))
            }
            item {
                if (permissionsGranted && errorDescription == "" && healthData != null && healthData.steps.count > 0) {
                    ComprehensiveHealthContent(healthData)
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(30.dp, 60.dp, 30.dp, 20.dp)
                    ) {
                        val errorMessage = when {
                            !permissionsGranted -> "\n\n📱 Permission Issue\n\nPlease grant permission to access Samsung Health data.\n\nTap 'Connect Health Data' button above."
                            errorCode == "2003" -> "\n\n🔒 Permission Policy Error\n\nSamsung Health permissions not properly granted.\n\nFix:\n1. Open Samsung Health app\n2. Go to Settings → Permissions\n3. Enable all required permissions\n4. Restart this app"
                            errorCode == "3000" || errorCode == "3001" -> "\n\n📱 Samsung Health Not Available\n\nSamsung Health app may not be installed or updated.\n\nFix:\n1. Install/Update Samsung Health from Galaxy Store\n2. Open Samsung Health and complete setup\n3. Return to this app"
                            errorCode == "1000" -> "\n\n🌐 Connection Error\n\nSamsung Health service is unavailable.\n\nFix:\n1. Check your internet connection\n2. Ensure Samsung Health is running\n3. Try again later"
                            errorDescription.isNotEmpty() -> "\n\n⚠️ Error Occurred\n\n$errorDescription\n\nError Code: $errorCode\n\nTry:\n1. Restart Samsung Health app\n2. Check app permissions\n3. Restart your device"
                            healthData == null || healthData.steps.count == 0L -> "\n\n📊 No Health Data\n\nNo data available from Samsung Health.\n\nFix:\n1. Open Samsung Health app\n2. Ensure data is being tracked\n3. Wait a few minutes for data to sync\n4. Tap refresh button"
                            else -> "\n\n❓ Unknown Error\n\nSomething unexpected happened.\n\nTry:\n1. Restart the app\n2. Check Samsung Health is working\n3. Contact support if issue persists"
                        }
                        Text(
                            buildAnnotatedString {
                                withStyle(style = SpanStyle(fontSize = 26.sp)) {
                                    append("Oops! Something went wrong\n")
                                }
                                withStyle(SpanStyle()) {
                                    append("Please check your health data permissions")
                                }
                                withStyle(SpanStyle(fontSize = 15.sp, color = Color.Black)) {
                                    append(errorMessage)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            style = HealthTypography.labelSmall,
                            color = Color.Black
                        )
                    }
                }
            }
        }
    }
}