package com.caresync.app.data

import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.core.OnlineState
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Date

/** A link code to SHOW the patient. The plain code is never saved anywhere. */
data class LinkCode(val code: String, val expiresAtMillis: Long)

/**
 * Caregiver link codes.
 * - Patient side (CARE-31): createLinkCode() makes a one-time 6-digit code.
 * - Caregiver side (CARE-32): redeemLinkCode() uses the code to send a link request.
 * Generated in the app (no Cloud Function), so it works on Firebase's free plan.
 * Only a SHA-256 hash of the code is stored, in careInvitations/{codeHash}.
 */
object LinkCodeRepository {
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    private val random = SecureRandom()                 // secure random numbers, not guessable like Random()
    private const val CODE_LIFETIME_MS = 15 * 60 * 1000L // 15 minutes

    private const val BAD_CODE = "That code didn't work. It may be wrong, already used, or expired. Ask the patient for a new one."
    private const val TRY_AGAIN = "Something went wrong. Please try again."
    private const val OFFLINE = "Couldn't connect to CareSync. Check your internet and try again."
    // ───────────────────────── PATIENT SIDE (CARE-31) ─────────────────────────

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

    // ──────────────────────── CAREGIVER SIDE (CARE-32) ────────────────────────

    /**
     * Caregiver enters the patient's code. If it's valid, this creates a PENDING link
     * (careRelationships/{patientId}_{caregiverId}) that the patient must approve.
     * Callback: onResult(true, "success message") or onResult(false, "error message").
     *
     * Steps: 1) find the invite  2) read my profile  3) check for an existing link  4) save
     */
    fun redeemLinkCode(code: String, onResult: (Boolean, String) -> Unit) {
        val user = FirebaseAuth.getInstance().currentUser
            ?: return onResult(false, "You're not signed in. Please try again.")
        val email = user.email
            ?: return onResult(false, "Your account has no email. Please sign in again.")

        val inviteId = sha256(code)   // same hash the patient's app saved → same document ID

        // Step 1: find the invite. The rules only allow this if it's unused and not expired,
        // so a wrong/used/expired code fails here (we can't tell which, which is good for security).
        db.collection("careInvitations").document(inviteId).get()
            .addOnSuccessListener { invite ->
                val patientId = invite.getString("patientId")
                when {
                    !invite.exists() || patientId == null -> onResult(false, BAD_CODE)
                    patientId == user.uid -> onResult(false, "You can't link to your own account.")
                    else -> readMyProfile(user.uid, email, patientId, inviteId, onResult)
                }
            }
            .addOnFailureListener { e ->
                // Rules said no (wrong / used / expired code) → bad code message.
                // Anything else (offline, server down) → don't blame the code.
                val denied = (e as? FirebaseFirestoreException)?.code ==
                        FirebaseFirestoreException.Code.PERMISSION_DENIED
                onResult(false, if (denied) BAD_CODE else OFFLINE)
            }
    }

    /** Step 2: get my name exactly as saved in users/{uid}. The rules compare it field by field. */
    private fun readMyProfile(
        uid: String, email: String, patientId: String, inviteId: String,
        onResult: (Boolean, String) -> Unit
    ) {
        db.collection("users").document(uid).get()
            .addOnSuccessListener { me ->
                val name = me.get("name")   // the raw {first, middle, last} map, copied as-is
                if (name == null) {
                    onResult(false, "Your profile is missing. Please contact support.")
                } else {
                    checkExistingLink(uid, email, name, patientId, inviteId, onResult)
                }
            }
            .addOnFailureListener { onResult(false, TRY_AGAIN) }
    }

    /** Step 3: friendly messages if we're already linked or already waiting. */
    private fun checkExistingLink(
        uid: String, email: String, name: Any, patientId: String, inviteId: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val linkRef = db.collection("careRelationships").document("${patientId}_$uid")
        linkRef.get()
            .addOnSuccessListener { link ->
                when (link.getString("status")) {
                    "active" -> onResult(false, "You're already linked to this patient.")
                    "pending" -> onResult(false, "You already sent a request. Ask the patient to approve it in their app.")
                    // No link yet, or an old "revoked" one (reconnect): save the request
                    else -> saveLinkRequest(uid, email, name, patientId, inviteId, onResult)
                }
            }
            .addOnFailureListener { onResult(false, TRY_AGAIN) }
    }

    fun endLink(linkId: String, onResult: (Boolean) -> Unit) {
        //get authenticated uid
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



    /**
     * Step 4: create the pending link AND mark the invite used, in ONE batch.
     * The rules check each half against the other (getAfter), so they must be saved together.
     */
    private fun saveLinkRequest(
        uid: String, email: String, name: Any, patientId: String, inviteId: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val batch = db.batch()

        // Exactly these 7 fields; the rules reject anything extra.
        // set() also wipes approvedAt/revokedAt/revokedBy from an old revoked link (reconnect).
        val linkRequest = hashMapOf(
            "patientId" to patientId,
            "caregiverId" to uid,
            "status" to "pending",
            "inviteId" to inviteId,
            "caregiverName" to name,    // must match users/{uid}.name
            "caregiverEmail" to email,  // must match the signed-in email
            "requestedAt" to FieldValue.serverTimestamp()
        )
        batch.set(db.collection("careRelationships").document("${patientId}_$uid"), linkRequest)

        // Use up the code so nobody else can use it
        batch.update(
            db.collection("careInvitations").document(inviteId),
            mapOf("usedAt" to FieldValue.serverTimestamp(), "usedBy" to uid)
        )

        batch.commit()
            .addOnSuccessListener {
                onResult(true, "Request sent! Ask the patient to approve it in their CareSync app.")
            }
            .addOnFailureListener { onResult(false, "Couldn't send the request. Please try again.") }
    }

    /** "482913" → its SHA-256 hash as 64 hex characters. */
    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }
}