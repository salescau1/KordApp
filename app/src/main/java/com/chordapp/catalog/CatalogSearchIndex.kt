package com.chordapp.catalog

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Lightweight, pre-grouped FTS4 search index (`search_index.db`) stored separately
 * from `catalog.db`. Eliminates full-table scans over the 560+ MB `songs` table
 * (which carries full chord/lyric sheets) so offline search stays fast even on
 * older Android devices.
 */
class CatalogSearchIndex(
    context: Context,
    dbName: String = DEFAULT_DB_NAME
) : SQLiteOpenHelper(context.applicationContext, dbName, null, DB_VERSION) {

    private val buildLock = ReentrantLock()

    @Volatile
    private var readyFingerprint: String? = null

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS index_meta (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS song_groups (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                artist TEXT NOT NULL,
                artist_slug TEXT NOT NULL,
                title TEXT NOT NULL,
                title_slug TEXT NOT NULL,
                search_text TEXT NOT NULL,
                version_count INTEGER NOT NULL,
                chord_count INTEGER NOT NULL,
                max_votes INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sg_title_slug ON song_groups (title_slug)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sg_artist_slug ON song_groups (artist_slug)")
        db.execSQL(
            """
            CREATE VIRTUAL TABLE IF NOT EXISTS song_groups_fts USING fts4(
                content="song_groups",
                artist,
                title,
                search_text,
                tokenize=unicode61
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS artist_groups (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                artist TEXT NOT NULL,
                artist_slug TEXT NOT NULL,
                search_text TEXT NOT NULL,
                region TEXT NOT NULL,
                song_count INTEGER NOT NULL,
                total_votes INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_ag_artist_slug ON artist_groups (artist_slug)")
        db.execSQL(
            """
            CREATE VIRTUAL TABLE IF NOT EXISTS artist_groups_fts USING fts4(
                content="artist_groups",
                artist,
                search_text,
                tokenize=unicode61
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS song_groups_fts")
        db.execSQL("DROP TABLE IF EXISTS song_groups")
        db.execSQL("DROP TABLE IF EXISTS artist_groups_fts")
        db.execSQL("DROP TABLE IF EXISTS artist_groups")
        db.execSQL("DROP TABLE IF EXISTS index_meta")
        onCreate(db)
    }

    fun isReady(): Boolean = readyFingerprint != null

    fun invalidate() {
        readyFingerprint = null
        runCatching {
            writableDatabase.execSQL("DELETE FROM index_meta WHERE key = ?", arrayOf(META_FINGERPRINT))
        }
    }

    fun warmUpAsync(sourceDbProvider: () -> SupportSQLiteDatabase) {
        warmUpScope.launch {
            runCatching { ensureBuilt(sourceDbProvider()) }
        }
    }

    fun ensureBuilt(sourceDb: SupportSQLiteDatabase): Boolean {
        val currentFp = readSourceFingerprint(sourceDb)
        if (readyFingerprint == currentFp) return true

        buildLock.withLock {
            if (readyFingerprint == currentFp) return true

            val indexDb = writableDatabase
            val storedFp = readStoredFingerprint(indexDb)
            if (storedFp == currentFp) {
                readyFingerprint = currentFp
                return true
            }

            rebuildInternal(sourceDb, indexDb, currentFp)
            readyFingerprint = currentFp
            return true
        }
    }

    private fun readSourceFingerprint(sourceDb: SupportSQLiteDatabase): String {
        return sourceDb.query("SELECT COUNT(*), COALESCE(MAX(id), 0) FROM songs").use { c ->
            if (c.moveToFirst()) "${c.getLong(0)}_${c.getLong(1)}" else "0_0"
        }
    }

    private fun readStoredFingerprint(indexDb: SQLiteDatabase): String? {
        return indexDb.rawQuery(
            "SELECT value FROM index_meta WHERE key = ? LIMIT 1",
            arrayOf(META_FINGERPRINT)
        ).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }

    private fun rebuildInternal(
        sourceDb: SupportSQLiteDatabase,
        indexDb: SQLiteDatabase,
        fingerprint: String
    ) {
        indexDb.beginTransaction()
        try {
            indexDb.execSQL("DELETE FROM song_groups")
            indexDb.execSQL("DELETE FROM artist_groups")

            val songStmt = indexDb.compileStatement(
                """
                INSERT INTO song_groups (
                    artist, artist_slug, title, title_slug, search_text,
                    version_count, chord_count, max_votes
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()
            )
            sourceDb.query(
                """
                SELECT artist, artist_slug, title, title_slug,
                       COUNT(*) AS version_count,
                       MIN(chord_count) AS chord_count,
                       MAX(COALESCE(votes, 0)) AS max_votes
                FROM songs
                GROUP BY artist_slug, title_slug
                """.trimIndent()
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val artist = cursor.getString(0) ?: ""
                    val artistSlug = cursor.getString(1) ?: ""
                    val title = cursor.getString(2) ?: ""
                    val titleSlug = cursor.getString(3) ?: ""
                    val versionCount = cursor.getInt(4)
                    val chordCount = cursor.getInt(5)
                    val maxVotes = cursor.getInt(6)
                    val searchText = buildSearchText(artist, title, artistSlug, titleSlug)

                    songStmt.clearBindings()
                    songStmt.bindString(1, artist)
                    songStmt.bindString(2, artistSlug)
                    songStmt.bindString(3, title)
                    songStmt.bindString(4, titleSlug)
                    songStmt.bindString(5, searchText)
                    songStmt.bindLong(6, versionCount.toLong())
                    songStmt.bindLong(7, chordCount.toLong())
                    songStmt.bindLong(8, maxVotes.toLong())
                    songStmt.executeInsert()
                }
            }
            songStmt.close()

            val artistStmt = indexDb.compileStatement(
                """
                INSERT INTO artist_groups (
                    artist, artist_slug, search_text, region, song_count, total_votes
                ) VALUES (?, ?, ?, ?, ?, ?)
                """.trimIndent()
            )
            sourceDb.query(
                """
                SELECT artist, artist_slug, MAX(region) AS region,
                       COUNT(DISTINCT title_slug) AS song_count,
                       SUM(COALESCE(votes, 0)) AS total_votes
                FROM songs
                GROUP BY artist_slug
                """.trimIndent()
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val artist = cursor.getString(0) ?: ""
                    val artistSlug = cursor.getString(1) ?: ""
                    val region = cursor.getString(2) ?: "INTL"
                    val songCount = cursor.getInt(3)
                    val totalVotes = cursor.getLong(4)
                    val searchText = buildSearchText(artist, "", artistSlug, "")

                    artistStmt.clearBindings()
                    artistStmt.bindString(1, artist)
                    artistStmt.bindString(2, artistSlug)
                    artistStmt.bindString(3, searchText)
                    artistStmt.bindString(4, region)
                    artistStmt.bindLong(5, songCount.toLong())
                    artistStmt.bindLong(6, totalVotes)
                    artistStmt.executeInsert()
                }
            }
            artistStmt.close()

            indexDb.execSQL("INSERT INTO song_groups_fts(song_groups_fts) VALUES('rebuild')")
            indexDb.execSQL("INSERT INTO artist_groups_fts(artist_groups_fts) VALUES('rebuild')")
            indexDb.execSQL(
                "INSERT OR REPLACE INTO index_meta (key, value) VALUES (?, ?)",
                arrayOf(META_FINGERPRINT, fingerprint)
            )
            indexDb.setTransactionSuccessful()
        } finally {
            indexDb.endTransaction()
        }
    }

    fun searchSongs(query: String, limit: Int = 50): List<CatalogSongGroup> {
        val tokens = extractQueryTokens(query)
        if (tokens.isEmpty() || limit <= 0) return emptyList()

        val db = readableDatabase
        val foldedLower = foldDiacritics(query.trim()).lowercase(Locale.ROOT)
        val slugQuery = catalogSlug(foldedLower)

        // Single-character fast path via B-Tree range scan on slugs
        if (tokens.size == 1 && tokens[0].length == 1) {
            val ch = tokens[0]
            val next = nextLexPrefix(ch)
            return db.rawQuery(
                """
                SELECT artist, artist_slug, title, title_slug, version_count, chord_count
                FROM song_groups
                WHERE (title_slug >= ? AND title_slug < ?)
                   OR (artist_slug >= ? AND artist_slug < ?)
                ORDER BY
                    CASE WHEN title_slug >= ? AND title_slug < ? THEN 1 ELSE 2 END,
                    max_votes DESC,
                    version_count DESC,
                    title ASC
                LIMIT ?
                """.trimIndent(),
                arrayOf(ch, next, ch, next, ch, next, limit.toString())
            ).use { readSongGroups(it) }
        }

        val results = ArrayList<CatalogSongGroup>(limit)
        val seenKeys = HashSet<String>()

        // 1. FTS4 prefix match across artist, title, and slug tokens
        val ftsQuery = tokens.joinToString(" ") { "$it*" }
        val ftsMatches = runCatching {
            db.rawQuery(
                """
                SELECT sg.artist, sg.artist_slug, sg.title, sg.title_slug, sg.version_count, sg.chord_count
                FROM song_groups_fts fts
                JOIN song_groups sg ON sg.id = fts.docid
                WHERE song_groups_fts MATCH ?
                ORDER BY
                    CASE
                        WHEN lower(sg.title) = ? OR ( ? != '' AND sg.title_slug = ? ) THEN 1
                        WHEN lower(sg.artist) = ? OR ( ? != '' AND sg.artist_slug = ? ) THEN 2
                        WHEN ? != '' AND sg.title_slug LIKE ? || '%' THEN 3
                        WHEN ? != '' AND sg.artist_slug LIKE ? || '%' THEN 4
                        ELSE 5
                    END,
                    sg.max_votes DESC,
                    sg.version_count DESC,
                    sg.title ASC
                LIMIT ?
                """.trimIndent(),
                arrayOf(
                    ftsQuery,
                    foldedLower, slugQuery, slugQuery,
                    foldedLower, slugQuery, slugQuery,
                    slugQuery, slugQuery,
                    slugQuery, slugQuery,
                    limit.toString()
                )
            ).use { readSongGroups(it) }
        }.getOrDefault(emptyList())

        for (item in ftsMatches) {
            if (seenKeys.add("${item.artistSlug}/${item.titleSlug}")) {
                results.add(item)
            }
        }

        // 2. Compact substring fallback (e.g. mid-word query like "hemian") only if needed
        if (results.size < limit) {
            val remaining = limit - results.size
            val likeClauses = tokens.joinToString(" AND ") { "search_text LIKE '%' || ? || '%'" }
            val args = ArrayList<String>(tokens.size + 11).apply {
                addAll(tokens)
                add(foldedLower)
                add(slugQuery)
                add(slugQuery)
                add(foldedLower)
                add(slugQuery)
                add(slugQuery)
                add(slugQuery)
                add(slugQuery)
                add(slugQuery)
                add(slugQuery)
                add((remaining + seenKeys.size).toString())
            }
            val fallback = db.rawQuery(
                """
                SELECT artist, artist_slug, title, title_slug, version_count, chord_count
                FROM song_groups
                WHERE $likeClauses
                ORDER BY
                    CASE
                        WHEN lower(title) = ? OR (? != '' AND title_slug = ?) THEN 1
                        WHEN lower(artist) = ? OR (? != '' AND artist_slug = ?) THEN 2
                        WHEN ? != '' AND title_slug LIKE ? || '%' THEN 3
                        WHEN ? != '' AND artist_slug LIKE ? || '%' THEN 4
                        ELSE 5
                    END,
                    max_votes DESC,
                    version_count DESC,
                    title ASC
                LIMIT ?
                """.trimIndent(),
                args.toTypedArray()
            ).use { readSongGroups(it) }

            for (item in fallback) {
                if (seenKeys.add("${item.artistSlug}/${item.titleSlug}")) {
                    results.add(item)
                    if (results.size >= limit) break
                }
            }
        }

        return results
    }

    fun searchArtists(query: String, limit: Int = 5): List<CatalogArtistInfo> {
        val tokens = extractQueryTokens(query)
        if (tokens.isEmpty() || limit <= 0) return emptyList()

        val db = readableDatabase
        val foldedLower = foldDiacritics(query.trim()).lowercase(Locale.ROOT)
        val slugQuery = catalogSlug(foldedLower)

        if (tokens.size == 1 && tokens[0].length == 1) {
            val ch = tokens[0]
            val next = nextLexPrefix(ch)
            return db.rawQuery(
                """
                SELECT artist, artist_slug, region, song_count
                FROM artist_groups
                WHERE artist_slug >= ? AND artist_slug < ?
                ORDER BY total_votes DESC, song_count DESC, artist ASC
                LIMIT ?
                """.trimIndent(),
                arrayOf(ch, next, limit.toString())
            ).use { readArtistGroups(it) }
        }

        val results = ArrayList<CatalogArtistInfo>(limit)
        val seenSlugs = HashSet<String>()

        val ftsQuery = tokens.joinToString(" ") { "$it*" }
        val ftsMatches = runCatching {
            db.rawQuery(
                """
                SELECT ag.artist, ag.artist_slug, ag.region, ag.song_count
                FROM artist_groups_fts fts
                JOIN artist_groups ag ON ag.id = fts.docid
                WHERE artist_groups_fts MATCH ?
                ORDER BY
                    CASE
                        WHEN lower(ag.artist) = ? OR (? != '' AND ag.artist_slug = ?) THEN 1
                        WHEN ? != '' AND ag.artist_slug LIKE ? || '%' THEN 2
                        ELSE 3
                    END,
                    ag.total_votes DESC,
                    ag.song_count DESC,
                    ag.artist ASC
                LIMIT ?
                """.trimIndent(),
                arrayOf(
                    ftsQuery,
                    foldedLower, slugQuery, slugQuery,
                    slugQuery, slugQuery,
                    limit.toString()
                )
            ).use { readArtistGroups(it) }
        }.getOrDefault(emptyList())

        for (item in ftsMatches) {
            if (seenSlugs.add(item.artistSlug)) {
                results.add(item)
            }
        }

        if (results.size < limit) {
            val likeClauses = tokens.joinToString(" AND ") { "search_text LIKE '%' || ? || '%'" }
            val args = ArrayList<String>(tokens.size + 6).apply {
                addAll(tokens)
                add(foldedLower)
                add(slugQuery)
                add(slugQuery)
                add(slugQuery)
                add(slugQuery)
                add((limit + seenSlugs.size).toString())
            }
            val fallback = db.rawQuery(
                """
                SELECT artist, artist_slug, region, song_count
                FROM artist_groups
                WHERE $likeClauses
                ORDER BY
                    CASE
                        WHEN lower(artist) = ? OR (? != '' AND artist_slug = ?) THEN 1
                        WHEN ? != '' AND artist_slug LIKE ? || '%' THEN 2
                        ELSE 3
                    END,
                    total_votes DESC,
                    song_count DESC,
                    artist ASC
                LIMIT ?
                """.trimIndent(),
                args.toTypedArray()
            ).use { readArtistGroups(it) }

            for (item in fallback) {
                if (seenSlugs.add(item.artistSlug)) {
                    results.add(item)
                    if (results.size >= limit) break
                }
            }
        }

        return results
    }

    private fun readSongGroups(cursor: android.database.Cursor): List<CatalogSongGroup> {
        val list = ArrayList<CatalogSongGroup>(cursor.count)
        while (cursor.moveToNext()) {
            list.add(
                CatalogSongGroup(
                    artistName = cursor.getString(0),
                    artistSlug = cursor.getString(1),
                    title = cursor.getString(2),
                    titleSlug = cursor.getString(3),
                    versionCount = cursor.getInt(4),
                    chordCount = cursor.getInt(5)
                )
            )
        }
        return list
    }

    private fun readArtistGroups(cursor: android.database.Cursor): List<CatalogArtistInfo> {
        val list = ArrayList<CatalogArtistInfo>(cursor.count)
        while (cursor.moveToNext()) {
            list.add(
                CatalogArtistInfo(
                    artistName = cursor.getString(0),
                    artistSlug = cursor.getString(1),
                    region = cursor.getString(2),
                    songCount = cursor.getInt(3)
                )
            )
        }
        return list
    }

    companion object {
        private const val DEFAULT_DB_NAME = "search_index.db"
        private const val DB_VERSION = 1
        private const val META_FINGERPRINT = "catalog_fingerprint"

        private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}]+")
        private val warmUpScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var INSTANCE: CatalogSearchIndex? = null

        fun getInstance(context: Context): CatalogSearchIndex {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: CatalogSearchIndex(context.applicationContext).also { INSTANCE = it }
            }
        }

        internal fun buildSearchText(
            artist: String,
            title: String,
            artistSlug: String,
            titleSlug: String
        ): String {
            val base = foldDiacritics("$artist $title").lowercase(Locale.ROOT).trim()
            val slugs = "${artistSlug.replace('-', ' ')} ${titleSlug.replace('-', ' ')}".trim()
            return if (slugs.isNotEmpty() && slugs != base) "$base $slugs" else base
        }

        internal fun extractQueryTokens(query: String): List<String> {
            val cleaned = foldDiacritics(query.trim())
                .lowercase(Locale.ROOT)
                .replace("'", "")
                .replace("’", "")
            return cleaned
                .split(NON_ALNUM_REGEX)
                .filter { it.isNotBlank() }
                .distinct()
                .take(6)
        }

        private fun nextLexPrefix(prefix: String): String {
            if (prefix.isEmpty()) return "\uFFFF"
            val last = prefix.last()
            return prefix.dropLast(1) + (last.code + 1).toChar()
        }
    }
}
