package com.fleetpulse.phonegps

// What the uploader does with the rows it just sent, based on the server answer.
enum class UploadOutcome {
    REMOVE,
    REFUSED,
    REVOKED,
    RETRY;

    companion object {
        // A null status means the request failed before any HTTP response.
        fun decide(kind: RowKind, status: Int?): UploadOutcome {
            if (status == null) return RETRY
            return when {
                status == 202 && (kind == RowKind.POINT || kind == RowKind.SOS) -> REMOVE
                status == 204 && (kind == RowKind.STOP || kind == RowKind.ABOARD) -> REMOVE
                status == 400 -> REFUSED
                // A server without this path must not stop the positions behind the SOS or the answer.
                status == 404 && (kind == RowKind.SOS || kind == RowKind.ABOARD) -> REFUSED
                status == 401 -> REVOKED
                else -> RETRY
            }
        }
    }
}
