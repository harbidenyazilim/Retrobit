package com.retrobit.app.data.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.retrobit.app.data.LibraryGame

class RetrobitDatabase(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "retrobit.db"
        private const val DATABASE_VERSION = 2

        const val TABLE_GAMES = "library_games"
        const val COL_ID = "id"
        const val COL_TITLE = "title"
        const val COL_CONSOLE_ID = "console_id"
        const val COL_FILE_PATH = "file_path"
        const val COL_FILE_NAME = "file_name"
        const val COL_ADDED_AT = "added_at"
        const val COL_LAST_PLAYED_AT = "last_played_at"
        const val COL_PLAY_COUNT = "play_count"
        const val COL_CATALOG_ID = "catalog_id"
        const val COL_COVER_URL = "cover_url"
        const val COL_PENDING_ENTRY = "pending_entry"
        const val COL_UNPACKED_PATH = "unpacked_path"
        const val COL_PLAY_SECONDS = "play_seconds"

        const val TABLE_FAVORITES = "favorites"
        const val COL_FAV_KEY = "key"
        const val COL_FAV_ADDED_AT = "added_at"
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_GAMES (
                $COL_ID TEXT PRIMARY KEY,
                $COL_TITLE TEXT NOT NULL,
                $COL_CONSOLE_ID TEXT NOT NULL,
                $COL_FILE_PATH TEXT NOT NULL UNIQUE,
                $COL_FILE_NAME TEXT NOT NULL,
                $COL_ADDED_AT INTEGER NOT NULL,
                $COL_LAST_PLAYED_AT INTEGER NOT NULL DEFAULT 0,
                $COL_PLAY_COUNT INTEGER NOT NULL DEFAULT 0,
                $COL_CATALOG_ID TEXT,
                $COL_COVER_URL TEXT,
                $COL_PENDING_ENTRY TEXT,
                $COL_UNPACKED_PATH TEXT,
                $COL_PLAY_SECONDS INTEGER NOT NULL DEFAULT 0
            );
            """.trimIndent()
        )

        db.execSQL("CREATE INDEX IF NOT EXISTS idx_games_console ON $TABLE_GAMES ($COL_CONSOLE_ID);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_games_filepath ON $TABLE_GAMES ($COL_FILE_PATH);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_games_last_played ON $TABLE_GAMES ($COL_LAST_PLAYED_AT);")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_FAVORITES (
                $COL_FAV_KEY TEXT PRIMARY KEY,
                $COL_FAV_ADDED_AT INTEGER NOT NULL
            );
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(
                "ALTER TABLE $TABLE_GAMES ADD COLUMN $COL_PLAY_SECONDS INTEGER NOT NULL DEFAULT 0"
            )
        }
    }

    fun getAllGames(): List<LibraryGame> {
        val list = mutableListOf<LibraryGame>()
        val db = readableDatabase
        val cursor = db.query(
            TABLE_GAMES,
            null, null, null, null, null,
            "$COL_ADDED_AT DESC"
        )
        cursor.use { c ->
            val idIdx = c.getColumnIndexOrThrow(COL_ID)
            val titleIdx = c.getColumnIndexOrThrow(COL_TITLE)
            val consoleIdx = c.getColumnIndexOrThrow(COL_CONSOLE_ID)
            val pathIdx = c.getColumnIndexOrThrow(COL_FILE_PATH)
            val nameIdx = c.getColumnIndexOrThrow(COL_FILE_NAME)
            val addedIdx = c.getColumnIndexOrThrow(COL_ADDED_AT)
            val playedIdx = c.getColumnIndexOrThrow(COL_LAST_PLAYED_AT)
            val countIdx = c.getColumnIndexOrThrow(COL_PLAY_COUNT)
            val catIdx = c.getColumnIndexOrThrow(COL_CATALOG_ID)
            val coverIdx = c.getColumnIndexOrThrow(COL_COVER_URL)
            val entryIdx = c.getColumnIndexOrThrow(COL_PENDING_ENTRY)
            val unpackedIdx = c.getColumnIndexOrThrow(COL_UNPACKED_PATH)
            val secondsIdx = c.getColumnIndexOrThrow(COL_PLAY_SECONDS)

            while (c.moveToNext()) {
                list += LibraryGame(
                    id = c.getString(idIdx),
                    title = c.getString(titleIdx),
                    consoleId = c.getString(consoleIdx),
                    filePath = c.getString(pathIdx),
                    fileName = c.getString(nameIdx),
                    addedAt = c.getLong(addedIdx),
                    lastPlayedAt = c.getLong(playedIdx),
                    playCount = c.getInt(countIdx),
                    catalogId = c.getString(catIdx),
                    coverUrl = c.getString(coverIdx),
                    pendingEntry = c.getString(entryIdx),
                    unpackedPath = c.getString(unpackedIdx),
                    playSeconds = c.getLong(secondsIdx)
                )
            }
        }
        return list
    }

    fun insertGames(games: List<LibraryGame>): List<LibraryGame> {
        if (games.isEmpty()) return emptyList()
        val db = writableDatabase
        val inserted = mutableListOf<LibraryGame>()
        db.beginTransaction()
        try {
            db.compileStatement(
                """INSERT OR IGNORE INTO $TABLE_GAMES (
                    $COL_ID, $COL_TITLE, $COL_CONSOLE_ID, $COL_FILE_PATH, $COL_FILE_NAME,
                    $COL_ADDED_AT, $COL_LAST_PLAYED_AT, $COL_PLAY_COUNT, $COL_CATALOG_ID,
                    $COL_COVER_URL, $COL_PENDING_ENTRY, $COL_UNPACKED_PATH, $COL_PLAY_SECONDS
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"""
            ).use { stmt ->
                for (game in games) {
                    stmt.clearBindings()
                    stmt.bindString(1, game.id)
                    stmt.bindString(2, game.title)
                    stmt.bindString(3, game.consoleId)
                    stmt.bindString(4, game.filePath)
                    stmt.bindString(5, game.fileName)
                    stmt.bindLong(6, game.addedAt)
                    stmt.bindLong(7, game.lastPlayedAt)
                    stmt.bindLong(8, game.playCount.toLong())
                    game.catalogId?.let { stmt.bindString(9, it) }
                    game.coverUrl?.let { stmt.bindString(10, it) }
                    game.pendingEntry?.let { stmt.bindString(11, it) }
                    game.unpackedPath?.let { stmt.bindString(12, it) }
                    stmt.bindLong(13, game.playSeconds)
                    if (stmt.executeInsert() != -1L) inserted += game
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return inserted
    }

    fun deleteGame(id: String): Boolean {
        val db = writableDatabase
        return db.delete(TABLE_GAMES, "$COL_ID = ?", arrayOf(id)) > 0
    }

    fun deleteCloudGames(ids: List<String>) {
        val db = writableDatabase
        val prefix = LibraryGame.CLOUD_ROM_PREFIX
        db.beginTransaction()
        try {
            for (batch in ids.chunked(500)) {
                val placeholders = batch.joinToString(",") { "?" }
                db.delete(
                    TABLE_GAMES,
                    "substr($COL_PENDING_ENTRY, 1, ?) = ? AND $COL_ID IN ($placeholders)",
                    (listOf(prefix.length.toString(), prefix) + batch).toTypedArray()
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun deleteLibrarySelection(consoleId: String?) {
        if (consoleId != null) {
            writableDatabase.delete(TABLE_GAMES, "$COL_CONSOLE_ID = ?", arrayOf(consoleId))
        } else {
            val prefix = LibraryGame.CLOUD_ROM_PREFIX
            writableDatabase.delete(TABLE_GAMES, "substr($COL_PENDING_ENTRY, 1, ?) = ?",
                arrayOf(prefix.length.toString(), prefix))
        }
    }

    fun clearAllGames() {
        val db = writableDatabase
        db.delete(TABLE_GAMES, null, null)
    }

    /** Moves a merged console's rows under the surviving id; favorites and saves key off game ids. */
    fun remapConsole(from: String, to: String): Int {
        val cv = ContentValues().apply { put(COL_CONSOLE_ID, to) }
        return writableDatabase.update(TABLE_GAMES, cv, "$COL_CONSOLE_ID = ?", arrayOf(from))
    }

    fun markPlayed(id: String, timestamp: Long) {
        val db = writableDatabase
        db.execSQL(
            "UPDATE $TABLE_GAMES SET $COL_LAST_PLAYED_AT = ?, $COL_PLAY_COUNT = $COL_PLAY_COUNT + 1 WHERE $COL_ID = ?",
            arrayOf(timestamp, id)
        )
    }

    fun addPlayTime(id: String, seconds: Long) {
        if (seconds <= 0L) return
        val db = writableDatabase
        db.execSQL(
            "UPDATE $TABLE_GAMES SET $COL_PLAY_SECONDS = $COL_PLAY_SECONDS + ? WHERE $COL_ID = ?",
            arrayOf(seconds, id)
        )
    }

    fun markUnpacked(id: String, unpackedPath: String) {
        val db = writableDatabase
        val cv = ContentValues().apply { put(COL_UNPACKED_PATH, unpackedPath) }
        db.update(TABLE_GAMES, cv, "$COL_ID = ?", arrayOf(id))
    }

    fun updateTitles(titles: Map<String, String>) {
        if (titles.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            titles.forEach { (id, title) ->
                val cv = ContentValues().apply { put(COL_TITLE, title) }
                db.update(TABLE_GAMES, cv, "$COL_ID = ?", arrayOf(id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateGameStorage(id: String, filePath: String, pendingEntry: String?) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put(COL_FILE_PATH, filePath)
            if (pendingEntry != null) put(COL_PENDING_ENTRY, pendingEntry) else putNull(COL_PENDING_ENTRY)
            putNull(COL_UNPACKED_PATH)
        }
        db.update(TABLE_GAMES, cv, "$COL_ID = ?", arrayOf(id))
    }

    fun getAllFavorites(): Set<String> {
        val set = mutableSetOf<String>()
        val db = readableDatabase
        val cursor = db.query(TABLE_FAVORITES, arrayOf(COL_FAV_KEY), null, null, null, null, null)
        cursor.use { c ->
            val idx = c.getColumnIndexOrThrow(COL_FAV_KEY)
            while (c.moveToNext()) {
                set += c.getString(idx)
            }
        }
        return set
    }

    fun toggleFavorite(key: String): Boolean {
        val db = writableDatabase
        val exists = isFavorite(key)
        if (exists) {
            db.delete(TABLE_FAVORITES, "$COL_FAV_KEY = ?", arrayOf(key))
            return false
        } else {
            val cv = ContentValues().apply {
                put(COL_FAV_KEY, key)
                put(COL_FAV_ADDED_AT, System.currentTimeMillis())
            }
            db.insertWithOnConflict(TABLE_FAVORITES, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            return true
        }
    }

    fun insertFavorites(keys: Collection<String>) {
        if (keys.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            for (k in keys) {
                val cv = ContentValues().apply {
                    put(COL_FAV_KEY, k)
                    put(COL_FAV_ADDED_AT, now)
                }
                db.insertWithOnConflict(TABLE_FAVORITES, null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun isFavorite(key: String): Boolean {
        val db = readableDatabase
        val cursor = db.query(
            TABLE_FAVORITES,
            arrayOf(COL_FAV_KEY),
            "$COL_FAV_KEY = ?",
            arrayOf(key),
            null, null, null
        )
        return cursor.use { it.moveToFirst() }
    }
}
