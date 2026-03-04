package com.example.neuropal.appblocking

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.neuropal.models.BlockMode
import com.example.neuropal.models.BlockedApp
import com.example.neuropal.models.InstalledApp
import com.example.neuropal.services.AppBlockingManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * App Blocking Screen
 * 
 * Allows caregivers to block distracting apps for child users.
 * 
 * Block Modes:
 * - BLOCK_INDEFINITELY: App is always blocked
 * - BLOCK_DURING_TASKS: App is blocked only when user has active tasks (time-based)
 * - PAY_AND_UNBLOCK: User can spend time bank minutes to temporarily unblock
 * - UNBLOCK: App is not blocked
 * 
 * How "Block During Tasks" works:
 * 1. TaskMonitoringService runs in background monitoring task schedules
 * 2. Checks every 30 seconds if current time falls within any task's time window
 * 3. For adult users: checks users/{userId}/tasks collection
 * 4. For child users: checks concepts/{conceptId}/tasks collections
 * 5. When active task detected, notifies AppBlockingService via START_TASK intent
 * 6. When no active tasks, notifies via STOP_TASK intent
 * 7. AppBlockingService blocks apps with BLOCK_DURING_TASKS mode when isTaskActive=true
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBlockingScreen(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    isChildUser: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var installedApps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var blockedApps by remember { mutableStateOf<Map<String, BlockedApp>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(true) }
    var timeBank by remember { mutableStateOf(0) }
    var appBlockingManager by remember { mutableStateOf<AppBlockingManager?>(null) }
    var isBlockingActive by remember { mutableStateOf(false) }
    var isRequestingPermissions by remember { mutableStateOf(false) }
    
    val userId = auth.currentUser?.uid ?: return

    // Initialize AppBlockingManager
    LaunchedEffect(context) {
        if (context is androidx.activity.ComponentActivity) {
            appBlockingManager = AppBlockingManager(context)
            isBlockingActive = appBlockingManager?.isAppBlockingActive() == true
        }
    }
    
    // Listen for when user returns from settings (activity resumes)
    LaunchedEffect(Unit) {
        if (context is androidx.activity.ComponentActivity) {
            val lifecycleOwner = context as androidx.lifecycle.LifecycleOwner
            val observer = object : androidx.lifecycle.DefaultLifecycleObserver {
                override fun onResume(owner: androidx.lifecycle.LifecycleOwner) {
                    // Check if permissions were granted when user returns
                    if (isRequestingPermissions) {
                        val newStatus = appBlockingManager?.isAppBlockingActive() == true
                        if (newStatus) {
                            // Permissions granted and service started
                            isBlockingActive = true
                            isRequestingPermissions = false
                            android.widget.Toast.makeText(
                                context,
                                "App blocking is now active!",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            // Check if we need to request the next permission
                            appBlockingManager?.let { manager ->
                                if (!manager.hasOverlayPermission()) {
                                    // Still need overlay permission
                                    android.widget.Toast.makeText(
                                        context,
                                        "Please grant overlay permission to continue",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                } else if (!manager.hasUsageStatsPermission()) {
                                    // Need usage stats permission next
                                    manager.requestUsageStatsPermissionDirect()
                                } else {
                                    // Both permissions granted, try starting service
                                    val success = manager.startAppBlocking()
                                    if (success) {
                                        isBlockingActive = true
                                        isRequestingPermissions = false
                                    }
                                }
                            }
                        }
                    }
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        // Load installed apps
        installedApps = getInstalledApps(context)
        
        // Load blocked apps from Firestore
        try {
            val doc = db.collection("users").document(userId)
                .collection("blocked_apps").get().await()
            
            val blocked = mutableMapOf<String, BlockedApp>()
            doc.documents.forEach { document ->
                val app = BlockedApp(
                    packageName = document.getString("packageName") ?: "",
                    appName = document.getString("appName") ?: "",
                    blockMode = BlockMode.valueOf(document.getString("blockMode") ?: "UNBLOCK"),
                    timesBankCost = document.getLong("timesBankCost")?.toInt() ?: 0
                )
                blocked[app.packageName] = app
            }
            blockedApps = blocked
            
            // Load time bank
            val timeBankDoc = db.collection("users").document(userId)
                .collection("time_bank").document("current").get().await()
            timeBank = timeBankDoc.getLong("totalMinutes")?.toInt() ?: 0
            
        } catch (e: Exception) {
            // Handle error
        }
        isLoading = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // App Blocking Status Card
        AppBlockingStatusCard(
            isActive = isBlockingActive,
            isRequestingPermissions = isRequestingPermissions,
            onToggleBlocking = { enable ->
                if (enable) {
                    isRequestingPermissions = true
                    val success = appBlockingManager?.startAppBlocking() ?: false
                    if (success) {
                        isRequestingPermissions = false
                        isBlockingActive = true
                    } else {
                        // Set a timeout to reset requesting state if user doesn't return
                        coroutineScope.launch {
                            kotlinx.coroutines.delay(30000) // 30 seconds timeout
                            if (isRequestingPermissions) {
                                isRequestingPermissions = false
                            }
                        }
                    }
                } else {
                    appBlockingManager?.stopAppBlocking()
                    isBlockingActive = false
                }
            }
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Header with time bank info
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "App Blocking",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Payment,
                        contentDescription = "Time Bank"
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Time Bank: $timeBank minutes",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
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
        } else {
            LazyColumn {
                items(installedApps) { app ->
                    AppBlockingItem(
                        app = app,
                        blockedApp = blockedApps[app.packageName],
                        isChildUser = isChildUser,
                        timeBank = timeBank,
                        onBlockModeChanged = { packageName, blockMode, cost ->
                            coroutineScope.launch {
                                updateAppBlockMode(
                                    db = db,
                                    userId = userId,
                                    packageName = packageName,
                                    appName = app.appName,
                                    blockMode = blockMode,
                                    cost = cost
                                )
                                
                                // Update local state
                                val updatedBlocked = blockedApps.toMutableMap()
                                if (blockMode == BlockMode.UNBLOCK) {
                                    updatedBlocked.remove(packageName)
                                } else {
                                    updatedBlocked[packageName] = BlockedApp(
                                        packageName = packageName,
                                        appName = app.appName,
                                        blockMode = blockMode,
                                        timesBankCost = cost
                                    )
                                }
                                blockedApps = updatedBlocked
                                
                                // Update time bank if pay and unblock was used
                                if (blockMode == BlockMode.PAY_AND_UNBLOCK && cost > 0) {
                                    timeBank = maxOf(0, timeBank - cost)
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun AppBlockingItem(
    app: InstalledApp,
    blockedApp: BlockedApp?,
    isChildUser: Boolean,
    timeBank: Int,
    onBlockModeChanged: (String, BlockMode, Int) -> Unit
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    val currentBlockMode = blockedApp?.blockMode ?: BlockMode.UNBLOCK

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        onClick = { if (!isChildUser) expanded = !expanded }
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    // App icon
                    val appIcon = remember(app.packageName) {
                        try {
                            val drawable = context.packageManager.getApplicationIcon(app.packageName)
                            drawable.toBitmap(48, 48).asImageBitmap()
                        } catch (e: Exception) {
                            null
                        }
                    }
                    
                    if (appIcon != null) {
                        Image(
                            bitmap = appIcon,
                            contentDescription = app.appName,
                            modifier = Modifier.size(32.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Block,
                            contentDescription = app.appName,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    
                    Spacer(modifier = Modifier.width(12.dp))
                    
                    Column {
                        Text(
                            text = app.appName,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = getBlockModeText(currentBlockMode),
                            style = MaterialTheme.typography.bodySmall,
                            color = getBlockModeColor(currentBlockMode)
                        )
                    }
                }
                
                Icon(
                    imageVector = getBlockModeIcon(currentBlockMode),
                    contentDescription = null,
                    tint = getBlockModeColor(currentBlockMode)
                )
            }
            
            // Dropdown for block mode selection (only for non-child users)
            if (expanded && !isChildUser) {
                Spacer(modifier = Modifier.height(8.dp))
                
                BlockMode.values().forEach { mode ->
                    val cost = when (mode) {
                        BlockMode.PAY_AND_UNBLOCK -> 15 // 15 minutes cost
                        else -> 0
                    }
                    
                    val enabled = when (mode) {
                        BlockMode.PAY_AND_UNBLOCK -> timeBank >= cost
                        else -> true
                    }
                    
                    TextButton(
                        onClick = { onBlockModeChanged(app.packageName, mode, cost) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = getBlockModeText(mode) + 
                                    if (mode == BlockMode.PAY_AND_UNBLOCK) " ($cost min)" else "",
                                color = if (enabled) MaterialTheme.colorScheme.primary 
                                       else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                            if (currentBlockMode == mode) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun getInstalledApps(context: Context): List<InstalledApp> {
    val packageManager = context.packageManager
    val packages = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
    
    return packages
        .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 } // Only user apps
        .filter { isDistractingApp(it.packageName) } // Filter to common distracting apps
        .map { appInfo ->
            InstalledApp(
                packageName = appInfo.packageName,
                appName = packageManager.getApplicationLabel(appInfo).toString()
            )
        }
        .sortedBy { it.appName }
}

private fun isDistractingApp(packageName: String): Boolean {
    val distractingApps = listOf(
        "com.instagram.android",
        "com.google.android.youtube",
        "com.facebook.katana",
        "com.twitter.android",
        "com.snapchat.android",
        "com.tiktok.android",
        "com.whatsapp",
        "com.spotify.music",
        "com.netflix.mediaclient",
        "com.reddit.frontpage",
        "com.discord",
        "com.pinterest",
        "com.linkedin.android"
    )
    
    return distractingApps.any { packageName.contains(it, ignoreCase = true) } ||
           packageName.contains("game", ignoreCase = true) ||
           packageName.contains("social", ignoreCase = true)
}

private suspend fun updateAppBlockMode(
    db: FirebaseFirestore,
    userId: String,
    packageName: String,
    appName: String,
    blockMode: BlockMode,
    cost: Int
) {
    try {
        if (blockMode == BlockMode.UNBLOCK) {
            // Remove from blocked apps
            db.collection("users").document(userId)
                .collection("blocked_apps").document(packageName)
                .delete().await()
        } else {
            // Add/update blocked app
            val blockedApp = mapOf(
                "packageName" to packageName,
                "appName" to appName,
                "blockMode" to blockMode.name,
                "timesBankCost" to cost
            )
            
            db.collection("users").document(userId)
                .collection("blocked_apps").document(packageName)
                .set(blockedApp).await()
        }
        
        // Update time bank if cost was incurred
        if (cost > 0) {
            val timeBankRef = db.collection("users").document(userId)
                .collection("time_bank").document("current")
            
            db.runTransaction { transaction ->
                val snapshot = transaction.get(timeBankRef)
                val currentMinutes = snapshot.getLong("totalMinutes") ?: 0
                val newTotal = maxOf(0, currentMinutes - cost)
                
                transaction.set(timeBankRef, mapOf(
                    "totalMinutes" to newTotal,
                    "spentToday" to (snapshot.getLong("spentToday") ?: 0) + cost,
                    "lastUpdated" to System.currentTimeMillis().toString()
                ))
            }.await()
        }
        
    } catch (e: Exception) {
        // Handle error
    }
}

private fun getBlockModeText(mode: BlockMode): String {
    return when (mode) {
        BlockMode.BLOCK_DURING_TASKS -> "Block during tasks"
        BlockMode.BLOCK_INDEFINITELY -> "Block indefinitely"
        BlockMode.UNBLOCK -> "Unblocked"
        BlockMode.PAY_AND_UNBLOCK -> "Pay to unblock"
    }
}

private fun getBlockModeColor(mode: BlockMode): androidx.compose.ui.graphics.Color {
    return when (mode) {
        BlockMode.BLOCK_DURING_TASKS -> androidx.compose.ui.graphics.Color(0xFFFF9800)
        BlockMode.BLOCK_INDEFINITELY -> androidx.compose.ui.graphics.Color(0xFFF44336)
        BlockMode.UNBLOCK -> androidx.compose.ui.graphics.Color(0xFF4CAF50)
        BlockMode.PAY_AND_UNBLOCK -> androidx.compose.ui.graphics.Color(0xFF2196F3)
    }
}

private fun getBlockModeIcon(mode: BlockMode): androidx.compose.ui.graphics.vector.ImageVector {
    return when (mode) {
        BlockMode.BLOCK_DURING_TASKS -> Icons.Default.Lock
        BlockMode.BLOCK_INDEFINITELY -> Icons.Default.Block
        BlockMode.UNBLOCK -> Icons.Default.CheckCircle
        BlockMode.PAY_AND_UNBLOCK -> Icons.Default.Payment
    }
}

@Composable
fun AppBlockingStatusCard(
    isActive: Boolean,
    isRequestingPermissions: Boolean = false,
    onToggleBlocking: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isActive -> MaterialTheme.colorScheme.primaryContainer
                isRequestingPermissions -> MaterialTheme.colorScheme.secondaryContainer
                else -> MaterialTheme.colorScheme.errorContainer
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when {
                        isRequestingPermissions -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        isActive -> {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = when {
                                isRequestingPermissions -> "Setting up App Blocking..."
                                isActive -> "App Blocking Active"
                                else -> "App Blocking Inactive"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                isRequestingPermissions -> "Please grant the required permissions"
                                isActive -> "Blocked apps will be prevented from opening"
                                else -> "Tap to enable and grant permissions"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                
                Switch(
                    checked = isActive,
                    onCheckedChange = onToggleBlocking,
                    enabled = !isRequestingPermissions
                )
            }
            
            if (!isActive && !isRequestingPermissions) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Required permissions:\n• Usage Access - to monitor app launches\n• Display over other apps - to show blocking screen",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            
            if (isRequestingPermissions) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Follow the prompts to grant permissions. You'll be taken to Android settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}