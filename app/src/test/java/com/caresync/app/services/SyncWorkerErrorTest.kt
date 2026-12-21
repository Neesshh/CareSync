package com.caresync.app.services

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class SyncWorkerErrorTest {

    @Test
    fun classifyFirestoreCode_transientCodes_returnsTransient() {
        val transientCodes = listOf(
            "UNAVAILABLE",
            "DEADLINE_EXCEEDED",
            "RESOURCE_EXHAUSTED",
            "ABORTED",
            "INTERNAL"
        )

        for (code in transientCodes) {
            assertEquals(SyncErrorKind.TRANSIENT, classifyFirestoreCode(code))
        }
    }

    @Test
    fun classifySyncError_nonFirestoreException_returnsTransient() {
        val ex = IOException("network dropped")
        assertEquals(SyncErrorKind.TRANSIENT, classifySyncError(ex))
    }

    @Test
    fun classifyFirestoreCode_unauthenticated_returnsAuthBlocked() {
        assertEquals(
            SyncErrorKind.AUTH_BLOCKED,
            classifyFirestoreCode("UNAUTHENTICATED")
        )
    }

    @Test
    fun classifyFirestoreCode_permanentCodes_returnsPermanent() {
        val permanentCodes = listOf(
            "PERMISSION_DENIED",
            "INVALID_ARGUMENT"
        )

        for (code in permanentCodes) {
            assertEquals(SyncErrorKind.PERMANENT, classifyFirestoreCode(code))
        }
    }
}
