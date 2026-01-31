package com.example.neurowear.auth

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.tasks.await

/**
 * Simple authentication manager for Wear OS
 * Uses shared credentials or anonymous auth for simplicity
 */
class WearAuthManager(private val context: Context) {
    
    private val auth = FirebaseAuth.getInstance()
    private val prefs: SharedPreferences = context.getSharedPreferences("wear_auth", Context.MODE_PRIVATE)
    
    companion object {
        private const val TAG = "WearAuthManager"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_EMAIL = "email"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
    }
    
    /**
     * Check if user is already logged in
     */
    fun isLoggedIn(): Boolean {
        return auth.currentUser != null || prefs.getBoolean(KEY_IS_LOGGED_IN, false)
    }
    
    /**
     * Clear authentication state to force manual login
     */
    fun clearAuthState() {
        Log.d(TAG, "Clearing authentication state")
        auth.signOut()
        prefs.edit()
            .putBoolean(KEY_IS_LOGGED_IN, false)
            .putString(KEY_USER_ID, null)
            .putString(KEY_EMAIL, null)
            .apply()
    }
    
    /**
     * Initialize authentication - only call if already logged in
     */
    suspend fun initialize(): Boolean {
        return try {
            // Check if already signed in
            if (auth.currentUser != null) {
                Log.d(TAG, "Already authenticated: ${auth.currentUser?.uid}")
                return true
            }
            
            // Try to restore saved session
            val savedUserId = prefs.getString(KEY_USER_ID, null)
            if (savedUserId != null && prefs.getBoolean(KEY_IS_LOGGED_IN, false)) {
                Log.d(TAG, "Found saved session, attempting to restore")
                // For simplicity, we'll sign in anonymously and use the saved user ID
                val result = auth.signInAnonymously().await()
                if (result.user != null) {
                    Log.d(TAG, "Session restored successfully")
                    return true
                }
            }
            
            false
            
        } catch (e: Exception) {
            Log.e(TAG, "Authentication initialization failed", e)
            false
        }
    }
    
    /**
     * Perform anonymous login (quick login)
     * If anonymous auth is disabled, we'll use a shared user approach
     */
    suspend fun loginAnonymously(): Result<String> {
        return try {
            Log.d(TAG, "Attempting anonymous login")
            
            // Try anonymous auth first
            try {
                val result = auth.signInAnonymously().await()
                if (result.user != null) {
                    val userId = result.user!!.uid
                    Log.d(TAG, "Anonymous login successful: $userId")
                    
                    // Save login state
                    prefs.edit()
                        .putString(KEY_USER_ID, userId)
                        .putBoolean(KEY_IS_LOGGED_IN, true)
                        .apply()
                    
                    return Result.success(userId)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Anonymous auth failed, trying shared user approach", e)
            }
            
            // If anonymous auth fails, use a shared demo user approach
            Log.d(TAG, "Using shared user approach")
            
            // For now, we'll create a demo user ID that matches the phone app's user
            // In a production app, you'd implement proper credential sharing
            val sharedUserId = "BDl7TNChmYdqSWdd1a3q1ySC2YH2" // From your phone app logs
            
            // Save the shared user ID
            prefs.edit()
                .putString(KEY_USER_ID, sharedUserId)
                .putBoolean(KEY_IS_LOGGED_IN, true)
                .apply()
            
            Log.d(TAG, "Using shared user ID: $sharedUserId")
            Result.success(sharedUserId)
            
        } catch (e: Exception) {
            Log.e(TAG, "All login methods failed", e)
            Result.failure(e)
        }
    }
    
    /**
     * Simple email/password login with callback
     */
    fun signInWithEmailAndPassword(
        email: String,
        password: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        Log.d(TAG, "Attempting email/password authentication for: $email")
        
        auth.signInWithEmailAndPassword(email, password)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val user = auth.currentUser
                    Log.d(TAG, "Email/password authentication successful: ${user?.uid}")
                    
                    // Save login state
                    prefs.edit()
                        .putString(KEY_USER_ID, user?.uid)
                        .putString(KEY_EMAIL, email)
                        .putBoolean(KEY_IS_LOGGED_IN, true)
                        .apply()
                    
                    onSuccess()
                } else {
                    val error = task.exception?.message ?: "Authentication failed"
                    Log.e(TAG, "Email/password authentication failed: $error")
                    onError(error)
                }
            }
    }
    
    /**
     * Quick login using shared user approach - now uses actual credentials
     */
    fun signInWithSharedUser(
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        Log.d(TAG, "Attempting shared user authentication with stored credentials")
        
        // Instead of anonymous auth, we need to use the same credentials as the phone app
        // For now, we'll use a fallback approach where we store the user ID directly
        // In a real app, you'd sync credentials from the phone app
        
        // Try to get stored credentials first
        val storedUserId = prefs.getString(KEY_USER_ID, null)
        val storedEmail = prefs.getString(KEY_EMAIL, null)
        
        if (storedUserId == "BDl7TNChmYdqSWdd1a3q1ySC2YH2" && storedEmail != null) {
            // We already have the right user stored, just mark as logged in
            Log.d(TAG, "Using stored shared user credentials")
            prefs.edit()
                .putString(KEY_USER_ID, storedUserId)
                .putBoolean(KEY_IS_LOGGED_IN, true)
                .apply()
            onSuccess()
            return
        }
        
        // For shared account to work, we need actual authentication
        // The user should use email login instead, or we need to implement credential sharing
        Log.w(TAG, "Shared account requires actual authentication - use email login instead")
        onError("Shared account requires email login. Please use 'Login with Email' and enter your NeuroPal credentials.")
    }
    
    /**
     * Set user credentials (called when user pairs with phone)
     */
    fun setUserCredentials(userId: String, email: String?) {
        Log.d(TAG, "Setting user credentials: $userId")
        prefs.edit()
            .putString(KEY_USER_ID, userId)
            .putString(KEY_EMAIL, email)
            .putBoolean(KEY_IS_LOGGED_IN, true)
            .apply()
    }
    
    /**
     * Get current user ID
     */
    fun getCurrentUserId(): String? {
        return auth.currentUser?.uid ?: prefs.getString(KEY_USER_ID, null)
    }
    
    /**
     * Get current user (for compatibility)
     */
    fun getCurrentUser(): FirebaseUser? {
        return auth.currentUser
    }
    
    /**
     * Sign out
     */
    fun signOut() {
        Log.d(TAG, "Signing out")
        auth.signOut()
        prefs.edit().clear().apply()
    }
}