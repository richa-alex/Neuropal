package com.example.neuropal.wear

import android.content.Context
import android.util.Log
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

class EmergencyContactsManager(
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    private val context: Context
) {
    companion object {
        private const val TAG = "EmergencyContactsManager"
    }
    
    suspend fun saveEmergencyContacts(contacts: List<EmergencyContact>): Boolean {
        val userId = auth.currentUser?.uid ?: return false
        
        return try {
            val contactsData = contacts.map { contact ->
                mapOf(
                    "name" to contact.name,
                    "phone" to contact.phoneNumber,
                    "relationship" to contact.relationship
                )
            }
            
            db.collection("users")
                .document(userId)
                .set(
                    mapOf("emergency_contacts" to contactsData),
                    SetOptions.merge()
                )
                .await()
            
            Log.d(TAG, "Emergency contacts saved successfully")
            Toast.makeText(context, "Emergency contacts saved", Toast.LENGTH_SHORT).show()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error saving emergency contacts", e)
            Toast.makeText(context, "Failed to save emergency contacts: ${e.message}", Toast.LENGTH_LONG).show()
            false
        }
    }
    
    suspend fun loadEmergencyContacts(): List<EmergencyContact> {
        val userId = auth.currentUser?.uid ?: return emptyList()
        
        return try {
            val doc = db.collection("users").document(userId).get().await()
            val contactsData = doc.get("emergency_contacts") as? List<Map<String, Any>> ?: emptyList()
            
            contactsData.map { contact ->
                EmergencyContact(
                    name = contact["name"]?.toString() ?: "",
                    phoneNumber = contact["phone"]?.toString() ?: "",
                    relationship = contact["relationship"]?.toString() ?: ""
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading emergency contacts", e)
            emptyList()
        }
    }
}