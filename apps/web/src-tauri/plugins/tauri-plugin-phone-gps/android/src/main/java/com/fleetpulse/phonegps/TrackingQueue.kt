package com.fleetpulse.phonegps

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONObject
import java.io.File

private const val TABLE = "queue"
private const val FILE_NAME = "tracking-queue.db"
private const val VERSION = 1

// Offline queue of positions and stop times, kept in capture order until accepted.
class TrackingQueue(context: Context) {
    private val helper = QueueOpenHelper(context.applicationContext)

    @Synchronized
    fun addPoint(session: String, point: Point) {
        write { db ->
            supersedeOlderStops(db, session)
            insert(db, session, RowKind.POINT, point.toJson(), point.recordedAt)
        }
    }

    @Synchronized
    fun addStop(session: String, stoppedAt: String) {
        write { db ->
            supersedeOlderStops(db, session)
            val alreadyQueued = db.rawQuery(
                "SELECT 1 FROM $TABLE WHERE session = ? AND kind = ? LIMIT 1",
                arrayOf(session, RowKind.STOP.name),
            ).use { it.moveToFirst() }
            if (!alreadyQueued) {
                val body = JSONObject().put("stoppedAt", stoppedAt).toString()
                insert(db, session, RowKind.STOP, body, stoppedAt)
            }
        }
    }

    @Synchronized
    fun next(): List<QueueRow> {
        val rows = helper.readableDatabase.rawQuery(
            "SELECT seq, session, kind, body, captured_at FROM $TABLE ORDER BY seq LIMIT ?",
            arrayOf((QueueBatch.MAX_BATCH_SIZE + 1).toString()),
        ).use { cursor ->
            val result = ArrayList<QueueRow>()
            while (cursor.moveToNext()) {
                result.add(
                    QueueRow(
                        seq = cursor.getLong(0),
                        session = cursor.getString(1),
                        kind = RowKind.valueOf(cursor.getString(2)),
                        body = cursor.getString(3),
                        capturedAt = cursor.getString(4),
                    ),
                )
            }
            result
        }
        return QueueBatch.select(rows)
    }

    @Synchronized
    fun remove(seqs: List<Long>) {
        if (seqs.isEmpty()) return
        write { db ->
            val placeholders = seqs.joinToString(",") { "?" }
            db.delete(TABLE, "seq IN ($placeholders)", seqs.map { it.toString() }.toTypedArray())
        }
    }

    @Synchronized
    fun clear() {
        write { db -> db.delete(TABLE, null, null) }
    }

    // A newer tracking session replaces an older queued stop; its points stay.
    private fun supersedeOlderStops(db: SQLiteDatabase, session: String) {
        db.delete(TABLE, "kind = ? AND session <> ?", arrayOf(RowKind.STOP.name, session))
    }

    private fun insert(db: SQLiteDatabase, session: String, kind: RowKind, body: String, capturedAt: String) {
        val values = ContentValues().apply {
            put("session", session)
            put("kind", kind.name)
            put("body", body)
            put("captured_at", capturedAt)
        }
        db.insertOrThrow(TABLE, null, values)
    }

    private fun write(block: (SQLiteDatabase) -> Unit) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            block(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // An absolute path in noBackupFilesDir keeps the queue out of Android backups.
    private class QueueOpenHelper(context: Context) : SQLiteOpenHelper(
        context,
        File(context.noBackupFilesDir, FILE_NAME).path,
        null,
        VERSION,
    ) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE $TABLE (" +
                    "seq INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "session TEXT NOT NULL, " +
                    "kind TEXT NOT NULL, " +
                    "body TEXT NOT NULL, " +
                    "captured_at TEXT NOT NULL)",
            )
        }

        // Version 1 only: never drop queued points that the server has not accepted.
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }
}
