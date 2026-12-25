package com.fleetpulse.phonegps

import org.junit.Assert.assertEquals
import org.junit.Test

class UploadOutcomeTest {
    @Test
    fun acceptedPointsAndStopRemoveRows() {
        assertEquals(UploadOutcome.REMOVE, UploadOutcome.decide(RowKind.POINT, 202))
        assertEquals(UploadOutcome.REMOVE, UploadOutcome.decide(RowKind.STOP, 204))
    }

    @Test
    fun badDataIsRefused() {
        assertEquals(UploadOutcome.REFUSED, UploadOutcome.decide(RowKind.POINT, 400))
        assertEquals(UploadOutcome.REFUSED, UploadOutcome.decide(RowKind.STOP, 400))
    }

    @Test
    fun revokedTokenClearsQueueAndLink() {
        assertEquals(UploadOutcome.REVOKED, UploadOutcome.decide(RowKind.POINT, 401))
        assertEquals(UploadOutcome.REVOKED, UploadOutcome.decide(RowKind.STOP, 401))
    }

    @Test
    fun transientErrorsRetryLater() {
        for (status in listOf(408, 429, 500, 502, 503)) {
            assertEquals(UploadOutcome.RETRY, UploadOutcome.decide(RowKind.POINT, status))
            assertEquals(UploadOutcome.RETRY, UploadOutcome.decide(RowKind.STOP, status))
        }
    }

    @Test
    fun networkFailureRetriesLater() {
        assertEquals(UploadOutcome.RETRY, UploadOutcome.decide(RowKind.POINT, null))
        assertEquals(UploadOutcome.RETRY, UploadOutcome.decide(RowKind.STOP, null))
    }

    @Test
    fun unexpectedStatusAndMismatchedSuccessRetry() {
        assertEquals(UploadOutcome.RETRY, UploadOutcome.decide(RowKind.POINT, 200))
        assertEquals(UploadOutcome.RETRY, UploadOutcome.decide(RowKind.POINT, 404))
        assertEquals(UploadOutcome.RETRY, UploadOutcome.decide(RowKind.STOP, 202))
        assertEquals(UploadOutcome.RETRY, UploadOutcome.decide(RowKind.POINT, 204))
    }
}
