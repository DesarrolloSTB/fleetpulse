package com.fleetpulse.phonegps

// What the uploader does with the rows it just sent, based on the server answer.
enum class UploadOutcome {
    REMOVE,
    HOLD,
    REVOKED,
    RETRY;

    companion object {
        // A null status means the request failed before any HTTP response.
        fun decide(kind: RowKind, status: Int?): UploadOutcome {
            if (status == null) return RETRY
            return when {
                status == 202 && kind == RowKind.POINT -> REMOVE
                status == 204 && kind == RowKind.STOP -> REMOVE
                status == 400 -> HOLD
                status == 401 -> REVOKED
                else -> RETRY
            }
        }
    }
}
