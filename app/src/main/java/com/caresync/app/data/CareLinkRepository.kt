package com.caresync.app.data

import com.caresync.app.data.model.Name
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.toObject

/** A caregiver's link request, as the patient sees it (CARE-97). */
data class LinkRequest(
    val linkId: String,          // careRelationships doc ID: {patientId}_{caregiverId}
    val caregiverName: Name,
    val caregiverEmail: String
)

data class ActiveLink(
    val linkId : String,
    val name : Name,
    val email : String
)
/**
 * Patient side of caregiver links (CARE-97): see pending requests, approve, or decline.
 * Every change here is also checked by the CARE-75 Security Rules.
 */
object CareLinkRepository {
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    /**
     * Gets caregiver requests waiting for this patient's answer.
     * Callback: onResult(list, null) on success, onResult(null, "message") on failure.
     */
    fun getPendingRequests(onResult: (List<LinkRequest>?, String?) -> Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
            ?: return onResult(null, "You're not signed in. Please try again.")

        // Must filter by patientId: the rules only let you read links you're part of
        db.collection("careRelationships")
            .whereEqualTo("patientId", uid)
            .whereEqualTo("status", "pending")
            .get()
            .addOnSuccessListener { snapshot ->
                val requests = snapshot.documents.map { doc ->
                    LinkRequest(
                        linkId = doc.id,
                        caregiverName = doc.get("caregiverName", Name::class.java) ?: Name(),
                        caregiverEmail = doc.getString("caregiverEmail") ?: ""
                    )
                }
                onResult(requests, null)
            }
            .addOnFailureListener {
                onResult(null, "Couldn't load requests. Check your internet and try again.")
            }
    }

    fun getActiveLinks( role : UserRole, onResult:(List<ActiveLink>?, String?)->Unit ){
        val (roleField, otherField) = when (role) {
            UserRole.PATIENT -> "patientId" to "caregiverId"
            UserRole.CAREGIVER -> "caregiverId" to "patientId"
        }
        val uid = FirebaseAuth.getInstance().currentUser?.uid?:return onResult(null, "You're not signed in. Please try again")

        db.collection("careRelationships")
            .whereEqualTo(roleField, uid)
            .whereEqualTo("status", "active")
            .get()
            .addOnSuccessListener { querySnapshot ->
                when (role) {
                    UserRole.PATIENT -> {
                        val requests = querySnapshot.documents.map { relationshipDoc ->
                            ActiveLink(
                                linkId = relationshipDoc.id,
                                name = relationshipDoc.get("caregiverName", Name::class.java) ?: Name(),
                                email = relationshipDoc.getString("caregiverEmail") ?: ""
                            )
                        }
                        onResult(requests,null)
                    }
                    UserRole.CAREGIVER ->{
                        val requests = querySnapshot.documents.mapNotNull { relationshipDoc ->
                            val patientId = relationshipDoc.getString(otherField)
                                ?: return@mapNotNull null
                            db.collection("users").document(patientId).get()
                                .continueWith { task ->
                                    val patientDoc = task.result
                                    ActiveLink(
                                        linkId = relationshipDoc.id,
                                        name = patientDoc.get("name", Name::class.java)?: Name(),
                                        email = patientDoc.getString("email") ?: ""
                                    )
                                }

                        }
                        Tasks.whenAllSuccess<ActiveLink>(requests)
                            .addOnSuccessListener { activeLinks ->
                                onResult(activeLinks, null)
                            }

                    }
                }

            }
            .addOnFailureListener {
                onResult(null,"Failed to retrieve List")
            }
    }

    /** pending → active. Rules: only the patient, and only these 2 fields may change. */
    fun approve(linkId: String, onResult: (Boolean) -> Unit) {
        db.collection("careRelationships").document(linkId)
            .update(
                mapOf(
                    "status" to "active",
                    "approvedAt" to FieldValue.serverTimestamp()
                )
            )
            .addOnSuccessListener { onResult(true) }
            .addOnFailureListener { onResult(false) }
    }

    /** pending → revoked, recording who said no. The caregiver can ask again later with a new code. */
    fun decline(linkId: String, onResult: (Boolean) -> Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return onResult(false)
        db.collection("careRelationships").document(linkId)
            .update(
                mapOf(
                    "status" to "revoked",
                    "revokedAt" to FieldValue.serverTimestamp(),
                    "revokedBy" to uid
                )
            )
            .addOnSuccessListener { onResult(true) }
            .addOnFailureListener { onResult(false) }
    }
}