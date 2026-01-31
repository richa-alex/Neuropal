# Design Document: Wear OS Companion App

## Overview

The Wear OS Companion App is a native smartwatch application built using Jetpack Compose for Wear OS, targeting Samsung Galaxy Watch 4 devices running Wear OS 3+. The app provides seamless integration with the existing NeuroPal phone app through the Wear OS Data Layer API, enabling users to view current tasks, complete tasks, and access emergency contacts directly from their wrist.

The design follows Material Design for Wear OS principles, emphasizing large touch targets, clear visual hierarchy, and efficient navigation optimized for small circular displays. The app maintains real-time synchronization with the phone app while providing robust offline functionality and error handling.

## Architecture

### High-Level Architecture

```mermaid
graph TB
    subgraph "Samsung Galaxy Watch 4"
        WA[Wear App]
        WDC[WearDataClient]
        UI[Compose UI Layer]
        NAV[Navigation]
    end
    
    subgraph "Android Phone"
        PA[Phone App]
        PDS[PhoneDataService]
        FS[Firestore]
    end
    
    subgraph "Wear OS Data Layer"
        DL[Data Layer API]
    end
    
    WA --> WDC
    WDC <--> DL
    DL <--> PDS
    PDS --> PA
    PA <--> FS
    
    WA --> UI
    WA --> NAV
```

### Component Architecture

The application follows a layered architecture pattern:

1. **Presentation Layer**: Jetpack Compose UI components optimized for Wear OS
2. **Data Layer**: WearDataClient managing communication with phone app
3. **Navigation Layer**: Wear-specific navigation handling between screens
4. **Domain Layer**: Business logic for task management and emergency contacts

### Technology Stack

- **UI Framework**: Jetpack Compose for Wear OS 1.5.6
- **Communication**: Wear OS Data Layer API (Google Play Services)
- **Navigation**: Wear Compose Navigation 1.5.6
- **Serialization**: Kotlinx Serialization JSON
- **Target Platform**: Wear OS 3+ (API 30+)
- **Language**: Kotlin
- **Build System**: Gradle with Kotlin DSL

## Components and Interfaces

### Core Components

#### 1. WearDataClient
**Purpose**: Manages all communication between watch and phone apps
**Responsibilities**:
- Listen for data changes from phone via `/neuropal_wear_data` path
- Request data from phone via `/request_data` path  
- Send task completions to phone via `/task_complete` path
- Handle connection failures and retry logic
- Deserialize JSON data from phone app

**Interface**:
```kotlin
interface WearDataClient {
    val wearData: StateFlow<WearAppData?>
    val connectionState: StateFlow<ConnectionState>
    
    suspend fun requestDataFromPhone()
    suspend fun completeTask(taskId: String, conceptId: String): Result<Unit>
    fun startListening()
    fun stopListening()
}
```

#### 2. Screen Components

**HomeScreen**: Central navigation hub displaying current task preview and navigation buttons
**CurrentTaskScreen**: Detailed task view with countdown timer and completion functionality  
**EmergencyScreen**: List of emergency contacts with one-tap calling capability

#### 3. Navigation Controller
**Purpose**: Manages screen transitions and back navigation
**Implementation**: Uses Wear Compose Navigation with custom transitions optimized for circular displays

#### 4. Data Models
Shared data models between phone and watch (copied from phone app):
- `CurrentTask`: Task information with timing details
- `EmergencyContact`: Contact information for emergency calling
- `WearAppData`: Complete data payload from phone

### Data Flow Architecture

#### Phone to Watch Communication
1. **Data Request**: Watch sends request via `/request_data` path
2. **Data Gathering**: Phone collects current task and emergency contacts from Firestore
3. **Serialization**: Phone serializes data to JSON using kotlinx.serialization
4. **Data Transmission**: Phone sends data via `/neuropal_wear_data` path
5. **Data Reception**: Watch receives and deserializes data
6. **UI Update**: Watch updates all relevant UI components

#### Watch to Phone Communication  
1. **Task Completion**: User taps "Complete Task" button
2. **Data Preparation**: Watch prepares completion data with taskId, conceptId, timestamp
3. **Transmission**: Watch sends completion via `/task_complete` path
4. **Processing**: Phone receives completion and updates Firestore
5. **Confirmation**: Phone sends updated data back to watch

## Data Models

### WearAppData Structure
```kotlin
@Serializable
data class WearAppData(
    val currentTask: CurrentTask?,
    val emergencyContacts: List<EmergencyContact>,
    val lastUpdated: Long,
    val userId: String
)

@Serializable  
data class CurrentTask(
    val id: String,
    val title: String,
    val description: String,
    val startTime: String,
    val endTime: String,
    val timeRemaining: Long, // seconds
    val isActive: Boolean,
    val conceptId: String
)

@Serializable
data class EmergencyContact(
    val name: String,
    val phoneNumber: String,
    val relationship: String
)
```

### Connection State Management
```kotlin
sealed class ConnectionState {
    object Connected : ConnectionState()
    object Disconnected : ConnectionState()
    object Connecting : ConnectionState()
    data class Error(val message: String) : ConnectionState()
}
```

### UI State Models
```kotlin
data class HomeScreenState(
    val currentTask: CurrentTask?,
    val connectionState: ConnectionState,
    val lastUpdated: Long?
)

data class TaskScreenState(
    val task: CurrentTask,
    val timeRemaining: Long,
    val isCompleting: Boolean
)

data class EmergencyScreenState(
    val contacts: List<EmergencyContact>,
    val isLoading: Boolean
)
```

## Correctness Properties

*A property is a characteristic or behavior that should hold true across all valid executions of a system-essentially, a formal statement about what the system should do. Properties serve as the bridge between human-readable specifications and machine-verifiable correctness guarantees.*

<function_calls>
<invoke name="prework">
<parameter name="featureName">wear-companion-app

### Property-Based Testing Properties

Based on the prework analysis and property reflection, the following properties validate the system's correctness:

**Property 1: App launch data request**
*For any* app launch event, the Data_Client should automatically send a data request to the Phone_App via the "/request_data" path
**Validates: Requirements 1.1, 6.1**

**Property 2: JSON data deserialization**
*For any* valid JSON payload received via "/neuropal_wear_data" path, the Data_Client should successfully deserialize it into WearAppData objects
**Validates: Requirements 1.2**

**Property 3: Task completion data transmission**
*For any* task completion action, the Wear_App should send the correct taskId, conceptId, timestamp, and completion source "wear" to the Phone_App via "/task_complete" path
**Validates: Requirements 1.3, 3.4, 7.1, 7.2**

**Property 4: Communication error handling**
*For any* data communication failure, the Wear_App should display appropriate error messages and provide retry mechanisms
**Validates: Requirements 1.4, 7.4, 8.5**

**Property 5: Home screen task preview display**
*For any* valid current task data, the home screen should display the task preview with all required information
**Validates: Requirements 2.1**

**Property 6: Conditional navigation button display**
*For any* app state, the home screen should show the "Current Task" button if and only if a current task exists
**Validates: Requirements 2.2**

**Property 7: Emergency button presence**
*For any* home screen state, the Emergency button should always be present and accessible
**Validates: Requirements 2.3**

**Property 8: Refresh button functionality**
*For any* home screen state, the Refresh button should be present and trigger a data request when tapped
**Validates: Requirements 2.4**

**Property 9: No task message display**
*For any* app state with no current task, the home screen should display an appropriate "no active task" message
**Validates: Requirements 2.5, 3.6**

**Property 10: Task screen information completeness**
*For any* valid current task, the task screen should display title, description, start time, end time, and real-time countdown
**Validates: Requirements 3.1, 3.2**

**Property 11: Timer warning color**
*For any* task with time remaining less than 5 minutes, the Task_Timer should display in red color as a warning
**Validates: Requirements 3.3**

**Property 12: Post-completion behavior**
*For any* successful task completion, the Wear_App should navigate back to home screen and refresh data to show updated state
**Validates: Requirements 3.5, 7.5**

**Property 13: Emergency contacts display completeness**
*For any* list of emergency contacts, the emergency screen should display all contacts with name, relationship, and phone number for each
**Validates: Requirements 4.1, 4.5**

**Property 14: Emergency fallback behavior**
*For any* empty emergency contacts list, the emergency screen should display the default emergency number (911)
**Validates: Requirements 4.2**

**Property 15: Emergency calling functionality**
*For any* emergency contact tap, the Wear_App should initiate ACTION_CALL intent with the correct phone number, falling back to ACTION_DIAL if ACTION_CALL fails
**Validates: Requirements 4.3, 4.4**

**Property 16: Emergency screen styling**
*For any* emergency screen display, red accent colors should be used consistently to indicate urgency
**Validates: Requirements 4.6**

**Property 17: Navigation functionality**
*For any* navigation action between Home, Current Task, and Emergency screens, the navigation should work correctly in both directions
**Validates: Requirements 5.1, 5.2**

**Property 18: Touch target sizing**
*For any* interactive UI element, the touch target should meet minimum size requirements suitable for watch interaction (minimum 44dp)
**Validates: Requirements 5.3**

**Property 19: UI data reactivity**
*For any* data update received from the phone, all relevant UI components should reflect the changes immediately
**Validates: Requirements 6.2**

**Property 20: Automatic data synchronization**
*For any* data change on the phone app, the Wear_App should receive updates automatically via the data layer
**Validates: Requirements 6.4**

**Property 21: Offline behavior**
*For any* offline scenario, the Wear_App should display last known data with appropriate offline indicators
**Validates: Requirements 6.5, 8.1**

**Property 22: Exponential backoff retry**
*For any* sequence of data request failures, the retry mechanism should implement exponential backoff with appropriate delays
**Validates: Requirements 8.2**

**Property 23: Invalid data handling**
*For any* invalid or malformed data received, the Wear_App should handle it gracefully without crashing
**Validates: Requirements 8.3**

**Property 24: Phone app absence handling**
*For any* scenario where the phone app is not installed, the Wear_App should display appropriate guidance messages
**Validates: Requirements 8.4**

**Property 25: Background sync optimization**
*For any* app state transition to background, the Data_Client should reduce sync frequency appropriately
**Validates: Requirements 9.2**

**Property 26: Ambient mode behavior**
*For any* transition to ambient mode, the Wear_App should reduce update frequency and dim the display
**Validates: Requirements 9.5**

**Property 27: Permission management**
*For any* app initialization, the Wear_App should request all required permissions (CALL_PHONE, INTERNET, WAKE_LOCK, VIBRATE) and gracefully handle denials by disabling affected features
**Validates: Requirements 10.1, 10.2, 10.3, 10.4, 10.5**

## Error Handling

### Error Categories and Responses

#### Communication Errors
- **Connection Lost**: Display offline indicator, show last known data, implement automatic reconnection
- **Data Request Timeout**: Show loading state with timeout message, provide manual retry option
- **Invalid Response**: Log error, show generic error message, attempt data refresh

#### Data Errors  
- **Malformed JSON**: Handle gracefully, show error message, request fresh data
- **Missing Required Fields**: Use default values where possible, show partial data with warnings
- **Outdated Data**: Display timestamp of last update, provide refresh option

#### Permission Errors
- **CALL_PHONE Denied**: Disable emergency calling, show explanation and settings link
- **INTERNET Denied**: Show offline mode message, disable data sync features
- **WAKE_LOCK Denied**: Disable background timer updates, show battery optimization warning

#### UI Errors
- **Navigation Failures**: Implement fallback navigation, ensure home screen is always accessible
- **Rendering Errors**: Use error boundaries, show fallback UI components
- **Touch Target Issues**: Implement minimum size enforcement, provide haptic feedback

### Retry Mechanisms

#### Exponential Backoff Strategy
```kotlin
class RetryStrategy {
    private val baseDelay = 1000L // 1 second
    private val maxDelay = 30000L // 30 seconds
    private val maxRetries = 5
    
    fun calculateDelay(attemptNumber: Int): Long {
        return minOf(baseDelay * (2.0.pow(attemptNumber)).toLong(), maxDelay)
    }
}
```

#### Circuit Breaker Pattern
- **Closed State**: Normal operation, requests pass through
- **Open State**: Fast-fail mode after consecutive failures
- **Half-Open State**: Limited requests to test recovery

## Testing Strategy

### Dual Testing Approach

The testing strategy employs both unit tests and property-based tests to ensure comprehensive coverage:

#### Unit Tests
Unit tests focus on specific examples, edge cases, and integration points:
- **Screen Navigation**: Test specific navigation paths and back button behavior
- **Data Serialization**: Test specific JSON payloads and edge cases
- **Error Conditions**: Test specific error scenarios and recovery mechanisms
- **UI Components**: Test individual component rendering and interaction
- **Permission Handling**: Test specific permission grant/denial scenarios

#### Property-Based Tests
Property-based tests verify universal properties across all inputs using **Kotest Property Testing** framework:
- **Minimum 100 iterations** per property test to ensure comprehensive input coverage
- **Custom generators** for WearAppData, CurrentTask, and EmergencyContact objects
- **Randomized test data** to discover edge cases not covered by unit tests
- **Tag format**: **Feature: wear-companion-app, Property {number}: {property_text}**

#### Testing Framework Configuration
```kotlin
// build.gradle.kts (wear module)
dependencies {
    testImplementation("io.kotest:kotest-runner-junit5:5.8.0")
    testImplementation("io.kotest:kotest-assertions-core:5.8.0")
    testImplementation("io.kotest:kotest-property:5.8.0")
    testImplementation("io.mockk:mockk:1.13.8")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.7.3")
}
```

#### Property Test Implementation Pattern
```kotlin
class WearDataClientPropertyTest : StringSpec({
    "Feature: wear-companion-app, Property 2: JSON data deserialization" {
        checkAll<WearAppData> { wearData ->
            val json = Json.encodeToString(wearData)
            val deserialized = Json.decodeFromString<WearAppData>(json)
            deserialized shouldBe wearData
        }
    }
})
```

### Test Coverage Requirements
- **Unit Test Coverage**: Minimum 80% line coverage for all components
- **Property Test Coverage**: All 27 correctness properties must have corresponding property tests
- **Integration Test Coverage**: End-to-end scenarios for critical user flows
- **Performance Test Coverage**: Battery usage, memory consumption, and response times

### Continuous Integration
- **Automated Testing**: All tests run on every commit and pull request
- **Device Testing**: Tests run on Samsung Galaxy Watch 4 emulator
- **Regression Testing**: Full test suite runs nightly with extended property test iterations
- **Performance Monitoring**: Automated performance benchmarks track resource usage trends