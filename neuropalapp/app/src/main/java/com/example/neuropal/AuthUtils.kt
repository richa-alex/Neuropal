package com.example.neuropal

import android.content.Context
import com.google.firebase.auth.FirebaseAuth

fun logout(context: Context, auth: FirebaseAuth) {
    val sharedPrefs = context.getSharedPreferences("neuropal_login_prefs", Context.MODE_PRIVATE)
    sharedPrefs.edit().clear().apply()
    auth.signOut()
}