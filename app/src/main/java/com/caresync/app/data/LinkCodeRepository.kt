package com.caresync.app.data

package com.caresync.app.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Date

/** A link code to SHOW the patient. The plain code is never saved anywhere. */
data class LinkCode(val code: String, val expiresAtMillis: Long)

/**
 * Creates one-time 6-digit caregiver link codes (CARE-31).
 * Generated in the app (no Cloud Function), so it works on Firebase's free plan.
 * Only a SHA-256 hash of the code is stored, in careInvitations/{codeHash}.
 */
object LinkCodeRepository {
    private val db = FirebaseFirestore.getInstance()
    private val random = SecureRandom()                 // secure random numbers, not guessable like Random()
    private const val CODE_LIFETIME_MS = 15 * 60 * 1000L // 15 minutes

    /**
     * Makes a new code and saves its hash. Any older unused codes for this patient are
     * marked used first, so only one code works at a time.
     * Callback: onResult(code, null) on success, onResult(null, "message") on failure.
     */
    fun createLinkCode(onResult: (LinkCode?, String?) -> Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
            ?: return onResult(null, "You're not signed in. Please try again.")

        val code = "%06d".format(random.nextInt(1_000_000))   // 000000–999999, always 6 digits
        val codeHash = sha256(code)
        val expiresAtMillis = System.currentTimeMillis() + CODE_LIFETIME_MS

        // Step 1: find this patient's codes that haven't been used yet
        db.collection("careInvitations")
            .whereEqualTo("patientId", uid)
            .whereEqualTo("usedAt", null)
            .get()
            .addOnSuccessListener { oldCodes ->
                // A batch saves several changes together: all succeed or none do
                val batch = db.batch()

                // Step 2: expire the old codes
                for (doc in oldCodes.documents) {
                    batch.update(doc.reference, "usedAt", FieldValue.serverTimestamp())
                }

                // Step 3: save the new invitation (hash only, never the plain code)
                val invitation = hashMapOf(
                    "patientId" to uid,
                    "codeHash" to codeHash,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "expiresAt" to Timestamp(Date(expiresAtMillis)),
                    "usedAt" to null      // must be included: the Security Rules check it's null
                )
                batch.set(db.collection("careInvitations").document(codeHash), invitation)

                batch.commit()
                    .addOnSuccessListener { onResult(LinkCode(code, expiresAtMillis), null) }
                    .addOnFailureListener { onResult(null, "Couldn't create a code. Please try again.") }
            }
            .addOnFailureListener { onResult(null, "Couldn't create a code. Please try again.") }
    }

    /** "482913" → its SHA-256 hash as 64 hex characters. */
    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }
}