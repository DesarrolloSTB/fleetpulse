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
    fun aRefusedSosDoesNotStopThePositionsBehindIt() {
        assertEquals(UploadOutcome.REMOVE, UploadOutcome.decide(RowKind.SOS, 202))
        assertEquals(UploadOutcome.REVOKED, UploadOutcome.decide(RowKind.SOS, 401))
        for (status in listOf(400, 404)) assertEquals(UploadOutcome.REFUSED, UploadOutcome.decide(RowKind.SOS, status))
        for (status in listOf(null, 429, 503)) assertEquals(UploadOutcome.RETRY, UploadOutcome.decide(RowKind.SOS, status))
    }

    @Test
    fun anAnswerOfTheDriverWaitsForTheInternetAndNeverStopsThePositions() {
        assertEquals(UploadOutcome.REMOVE, UploadOutcome.decide(RowKind.ABOARD, 204))
        for (status in listOf(400, 404)) assertEquals(UploadOutcome.REFUSED, UploadOutcome.decide(RowKind.ABOARD, status))
        for (status in listOf(null, 202, 503)) assertEquals(UploadOutcome.RETRY, UploadOutcome.decide(RowKind.ABOARD, status))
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
