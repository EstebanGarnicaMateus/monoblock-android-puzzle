package com.studio.monoblock.core.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.studio.monoblock.core.engine.GameMode
import java.time.LocalDate
import java.time.ZoneOffset

data class SavedSession(
    val mode: GameMode,
    val boardMask: ULong,
    val cellStyles: ByteArray, // 64 bytes: 0..6 estilo de color
    val trayPieceIds: IntArray, // 3 ints (-1 si vacío)
    val rngSnapshot: LongArray, // 4 longs
    val initialRngSnapshot: LongArray, // 4 longs para replay verifier
    val score: Int,
    val scoreBeforeRevive: Int?,
    val comboStreak: Int,
    val streakWindow: Int,
    val maxCombo: Int,
    val movesCount: Int,
    val elapsedMs: Long,
    val reviveUsed: Boolean,
    val challengeDateUtc: String,
    val replayBytes: ByteArray,
    val updatedAtMs: Long
)

data class LeaderboardEntry(
    val id: Long,
    val mode: GameMode,
    val challengeDateUtc: String,
    val alias: String,
    val score: Int,
    val elapsedMs: Long,
    val movesCount: Int,
    val maxCombo: Int,
    val replaySha256: String,
    val verified: Boolean,
    val isCurrentUser: Boolean,
    val createdAtMs: Long
)

data class WidgetSummary(
    val classicBest: Int,
    val estimatedClassicRank: Int,
    val dailyCompletedToday: Boolean,
    val dailyBestMs: Long?,
    val dailyDateUtc: String,
    val globalTopClassic: Int
)

class MonoblockDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    companion object {
        private const val DB_NAME = "monoblock.db"
        private const val DB_VERSION = 1

        private const val TABLE_SESSIONS = "active_sessions"
        private const val TABLE_LEADERBOARD = "leaderboard_entries"
        private const val TABLE_META = "local_meta"

        fun todayUtcIso(): String = LocalDate.now(ZoneOffset.UTC).toString()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_SESSIONS (
                mode TEXT PRIMARY KEY,
                board_mask INTEGER NOT NULL,
                cell_styles BLOB NOT NULL,
                tray_ids TEXT NOT NULL,
                rng_state TEXT NOT NULL,
                initial_rng_state TEXT NOT NULL,
                score INTEGER NOT NULL,
                score_before_revive INTEGER,
                combo_streak INTEGER NOT NULL,
                streak_window INTEGER NOT NULL,
                max_combo INTEGER NOT NULL,
                moves_count INTEGER NOT NULL,
                elapsed_ms INTEGER NOT NULL,
                revive_used INTEGER NOT NULL,
                challenge_date_utc TEXT NOT NULL,
                replay_bytes BLOB NOT NULL,
                updated_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_LEADERBOARD (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                mode TEXT NOT NULL,
                challenge_date_utc TEXT NOT NULL,
                alias TEXT NOT NULL,
                score INTEGER NOT NULL,
                elapsed_ms INTEGER NOT NULL,
                moves_count INTEGER NOT NULL,
                max_combo INTEGER NOT NULL,
                replay_sha256 TEXT NOT NULL,
                verified INTEGER NOT NULL,
                is_current_user INTEGER NOT NULL,
                created_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_META (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            )
            """.trimIndent()
        )
        seedBenchmarkLeaderboard(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Migraciones futuras seguras
    }

    private fun seedBenchmarkLeaderboard(db: SQLiteDatabase) {
        val now = System.currentTimeMillis()
        val today = todayUtcIso()
        val classics = listOf(
            Triple("Kuro_8x8", 18420, 14),
            Triple("NoraMinimal", 14210, 11),
            Triple("Solis_Grid", 11850, 9),
            Triple("MarmolPro", 9340, 8),
            Triple("LanaLoop", 6720, 7),
            Triple("SlimeZen", 4180, 5),
            Triple("OkabeFan", 2250, 4)
        )
        for ((alias, score, combo) in classics) {
            db.insert(TABLE_LEADERBOARD, null, ContentValues().apply {
                put("mode", GameMode.CLASSIC.id)
                put("challenge_date_utc", "global")
                put("alias", alias)
                put("score", score)
                put("elapsed_ms", 0L)
                put("moves_count", score / 28)
                put("max_combo", combo)
                put("replay_sha256", "demo_${alias.lowercase()}_v1")
                put("verified", 1)
                put("is_current_user", 0)
                put("created_at_ms", now - score * 100L)
            })
        }
        val dailies = listOf(
            Triple("Veloce_UTC", 64_200L, 44),
            Triple("Kuro_8x8", 79_800L, 51),
            Triple("NoraMinimal", 94_500L, 58),
            Triple("MarmolPro", 118_300L, 67),
            Triple("LanaLoop", 142_900L, 74)
        )
        for ((alias, elapsed, moves) in dailies) {
            db.insert(TABLE_LEADERBOARD, null, ContentValues().apply {
                put("mode", GameMode.DAILY.id)
                put("challenge_date_utc", today)
                put("alias", alias)
                put("score", 3045)
                put("elapsed_ms", elapsed)
                put("moves_count", moves)
                put("max_combo", 5)
                put("replay_sha256", "demo_daily_${alias.lowercase()}")
                put("verified", 1)
                put("is_current_user", 0)
                put("created_at_ms", now - elapsed)
            })
        }
    }

    @Synchronized
    fun saveSession(session: SavedSession) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("mode", session.mode.id)
                put("board_mask", session.boardMask.toLong())
                put("cell_styles", session.cellStyles)
                put("tray_ids", session.trayPieceIds.joinToString(","))
                put("rng_state", session.rngSnapshot.joinToString(","))
                put("initial_rng_state", session.initialRngSnapshot.joinToString(","))
                put("score", session.score)
                if (session.scoreBeforeRevive != null) {
                    put("score_before_revive", session.scoreBeforeRevive)
                } else {
                    putNull("score_before_revive")
                }
                put("combo_streak", session.comboStreak)
                put("streak_window", session.streakWindow)
                put("max_combo", session.maxCombo)
                put("moves_count", session.movesCount)
                put("elapsed_ms", session.elapsedMs)
                put("revive_used", if (session.reviveUsed) 1 else 0)
                put("challenge_date_utc", session.challengeDateUtc)
                put("replay_bytes", session.replayBytes)
                put("updated_at_ms", session.updatedAtMs)
            }
            db.insertWithOnConflict(TABLE_SESSIONS, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun loadSession(mode: GameMode): SavedSession? {
        val db = readableDatabase
        db.query(TABLE_SESSIONS, null, "mode = ?", arrayOf(mode.id), null, null, null).use { c ->
            if (!c.moveToFirst()) return null
            val trayStr = c.getString(c.getColumnIndexOrThrow("tray_ids"))
            val rngStr = c.getString(c.getColumnIndexOrThrow("rng_state"))
            val initRngStr = c.getString(c.getColumnIndexOrThrow("initial_rng_state"))
            val sbrIdx = c.getColumnIndexOrThrow("score_before_revive")
            return SavedSession(
                mode = mode,
                boardMask = c.getLong(c.getColumnIndexOrThrow("board_mask")).toULong(),
                cellStyles = c.getBlob(c.getColumnIndexOrThrow("cell_styles")),
                trayPieceIds = trayStr.split(",").map { it.toInt() }.toIntArray(),
                rngSnapshot = rngStr.split(",").map { it.toLong() }.toLongArray(),
                initialRngSnapshot = initRngStr.split(",").map { it.toLong() }.toLongArray(),
                score = c.getInt(c.getColumnIndexOrThrow("score")),
                scoreBeforeRevive = if (c.isNull(sbrIdx)) null else c.getInt(sbrIdx),
                comboStreak = c.getInt(c.getColumnIndexOrThrow("combo_streak")),
                streakWindow = c.getInt(c.getColumnIndexOrThrow("streak_window")),
                maxCombo = c.getInt(c.getColumnIndexOrThrow("max_combo")),
                movesCount = c.getInt(c.getColumnIndexOrThrow("moves_count")),
                elapsedMs = c.getLong(c.getColumnIndexOrThrow("elapsed_ms")),
                reviveUsed = c.getInt(c.getColumnIndexOrThrow("revive_used")) == 1,
                challengeDateUtc = c.getString(c.getColumnIndexOrThrow("challenge_date_utc")),
                replayBytes = c.getBlob(c.getColumnIndexOrThrow("replay_bytes")),
                updatedAtMs = c.getLong(c.getColumnIndexOrThrow("updated_at_ms"))
            )
        }
    }

    @Synchronized
    fun clearSession(mode: GameMode) {
        writableDatabase.delete(TABLE_SESSIONS, "mode = ?", arrayOf(mode.id))
    }

    @Synchronized
    fun getClassicBest(): Int {
        readableDatabase.query(TABLE_META, arrayOf("value"), "key = ?", arrayOf("classic_best"), null, null, null).use {
            return if (it.moveToFirst()) it.getString(0).toIntOrNull() ?: 0 else 0
        }
    }

    @Synchronized
    fun updateClassicBestIfHigher(score: Int) {
        val current = getClassicBest()
        if (score > current) {
            writableDatabase.insertWithOnConflict(
                TABLE_META,
                null,
                ContentValues().apply {
                    put("key", "classic_best")
                    put("value", score.toString())
                },
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    @Synchronized
    fun recordLeaderboardEntry(entry: LeaderboardEntry) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (entry.mode == GameMode.CLASSIC) {
                db.insert(TABLE_LEADERBOARD, null, ContentValues().apply {
                    put("mode", entry.mode.id)
                    put("challenge_date_utc", "global")
                    put("alias", entry.alias)
                    put("score", entry.score)
                    put("elapsed_ms", entry.elapsedMs)
                    put("moves_count", entry.movesCount)
                    put("max_combo", entry.maxCombo)
                    put("replay_sha256", entry.replaySha256)
                    put("verified", if (entry.verified) 1 else 0)
                    put("is_current_user", if (entry.isCurrentUser) 1 else 0)
                    put("created_at_ms", entry.createdAtMs)
                })
            } else {
                // En Reto Diario conserva la mejor marca (menor tiempo) del usuario hoy
                db.query(
                    TABLE_LEADERBOARD,
                    arrayOf("id", "elapsed_ms"),
                    "mode = ? AND challenge_date_utc = ? AND is_current_user = 1",
                    arrayOf(GameMode.DAILY.id, entry.challengeDateUtc),
                    null, null, null
                ).use { c ->
                    if (c.moveToFirst()) {
                        val existingId = c.getLong(0)
                        val existingMs = c.getLong(1)
                        if (entry.elapsedMs < existingMs) {
                            db.delete(TABLE_LEADERBOARD, "id = ?", arrayOf(existingId.toString()))
                        } else {
                            db.setTransactionSuccessful()
                            return
                        }
                    }
                }
                db.insert(TABLE_LEADERBOARD, null, ContentValues().apply {
                    put("mode", entry.mode.id)
                    put("challenge_date_utc", entry.challengeDateUtc)
                    put("alias", entry.alias)
                    put("score", entry.score)
                    put("elapsed_ms", entry.elapsedMs)
                    put("moves_count", entry.movesCount)
                    put("max_combo", entry.maxCombo)
                    put("replay_sha256", entry.replaySha256)
                    put("verified", if (entry.verified) 1 else 0)
                    put("is_current_user", if (entry.isCurrentUser) 1 else 0)
                    put("created_at_ms", entry.createdAtMs)
                })
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun getLeaderboard(mode: GameMode, dateUtc: String = todayUtcIso()): List<LeaderboardEntry> {
        val db = readableDatabase
        val selection = if (mode == GameMode.CLASSIC) {
            "mode = ?"
        } else {
            "mode = ? AND challenge_date_utc = ?"
        }
        val args = if (mode == GameMode.CLASSIC) {
            arrayOf(mode.id)
        } else {
            arrayOf(mode.id, dateUtc)
        }
        val orderBy = if (mode == GameMode.CLASSIC) {
            "score DESC, created_at_ms ASC"
        } else {
            "elapsed_ms ASC, moves_count ASC"
        }
        val list = mutableListOf<LeaderboardEntry>()
        db.query(TABLE_LEADERBOARD, null, selection, args, null, null, orderBy, "30").use { c ->
            while (c.moveToNext()) {
                list.add(
                    LeaderboardEntry(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        mode = mode,
                        challengeDateUtc = c.getString(c.getColumnIndexOrThrow("challenge_date_utc")),
                        alias = c.getString(c.getColumnIndexOrThrow("alias")),
                        score = c.getInt(c.getColumnIndexOrThrow("score")),
                        elapsedMs = c.getLong(c.getColumnIndexOrThrow("elapsed_ms")),
                        movesCount = c.getInt(c.getColumnIndexOrThrow("moves_count")),
                        maxCombo = c.getInt(c.getColumnIndexOrThrow("max_combo")),
                        replaySha256 = c.getString(c.getColumnIndexOrThrow("replay_sha256")),
                        verified = c.getInt(c.getColumnIndexOrThrow("verified")) == 1,
                        isCurrentUser = c.getInt(c.getColumnIndexOrThrow("is_current_user")) == 1,
                        createdAtMs = c.getLong(c.getColumnIndexOrThrow("created_at_ms"))
                    )
                )
            }
        }
        return list
    }

    @Synchronized
    fun getWidgetSummary(): WidgetSummary {
        val today = todayUtcIso()
        val classicBest = getClassicBest()
        val classicBoard = getLeaderboard(GameMode.CLASSIC)
        val topClassic = classicBoard.maxOfOrNull { it.score } ?: 0
        val betterCount = classicBoard.count { it.score > classicBest }
        val dailyBoard = getLeaderboard(GameMode.DAILY, today)
        val myDaily = dailyBoard.firstOrNull { it.isCurrentUser }
        return WidgetSummary(
            classicBest = classicBest,
            estimatedClassicRank = betterCount + 1,
            dailyCompletedToday = myDaily != null,
            dailyBestMs = myDaily?.elapsedMs,
            dailyDateUtc = today,
            globalTopClassic = topClassic
        )
    }

    @Synchronized
    fun deleteUserData() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_SESSIONS, null, null)
            db.delete(TABLE_META, null, null)
            db.delete(TABLE_LEADERBOARD, "is_current_user = 1", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
