# NeuroPal Wear OS Companion App

## Project Structure

```
app/src/main/java/com/example/neurowear/
├── data/
│   ├── WearModels.kt          # Data models shared with phone app
│   └── WearDataClient.kt      # Interface for phone-watch communication
├── navigation/
│   └── WearNavigation.kt      # Navigation destinations
└── presentation/
    ├── MainActivity.kt        # Main entry point
    └── theme/                 # Wear OS theme configuration
```

## Configuration Changes Made

1. **AndroidManifest.xml**:
   - Added required permissions (CALL_PHONE, INTERNET, WAKE_LOCK, VIBRATE)
   - Changed from standalone to companion app (standalone=false)
   - Removed tile and complication services

2. **build.gradle.kts**:
   - Added kotlinx.serialization plugin
   - Added Wear Compose Navigation dependency
   - Added kotlinx.serialization-json dependency
   - Added coroutines and lifecycle dependencies
   - Removed tile and complication dependencies

3. **Data Models**:
   - Created shared data models (CurrentTask, EmergencyContact, WearAppData)
   - Added connection state management
   - Added UI state models for different screens

4. **Resources**:
   - Updated app name to "NeuroPal"
   - Added companion app specific strings

## Next Steps

The basic project structure is now set up for the NeuroPal Wear OS companion app. The next tasks will involve:

1. Implementing the WearDataClient for communication with phone app
2. Creating the navigation structure
3. Building the UI screens (Home, CurrentTask, Emergency)
4. Adding error handling and offline support