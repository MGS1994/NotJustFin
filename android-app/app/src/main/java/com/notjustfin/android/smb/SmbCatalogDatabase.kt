package com.notjustfin.android.smb

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.notjustfin.android.data.PersonInfo
import java.util.UUID

data class IndexedSmbFolder(
    val id: String = UUID.randomUUID().toString(),
    val shareId: String,
    val folderPath: String,
    val mediaKind: String = "AUTO", // "MOVIE", "TV", or "AUTO"
    val lastScannedMs: Long = 0L
)

data class SmbMediaRecord(
    val id: String,
    val shareId: String,
    val relativePath: String,
    val fileName: String,
    val title: String,
    val mediaType: String, // "Movie" or "Episode"
    val seriesKey: String? = null,
    val seriesTitle: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val year: Int? = null,
    val overview: String? = null,
    val rating: Float? = null,
    val genres: List<String> = emptyList(),
    val cast: List<PersonInfo> = emptyList(),
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val logoUrl: String? = null,
    val resolution: String? = null,
    val hdrFormat: String? = null,
    val audioFormat: String? = null,
    val tmdbId: Int? = null,
    val matchSource: String = "FILENAME", // "NFO", "TMDB", "FILENAME"
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val watched: Boolean = false,
    val favorite: Boolean = false,
    val lastPlayedMs: Long = 0L,
    val updatedMs: Long = System.currentTimeMillis()
) {
    val playedPercentage: Double
        get() = if (durationMs > 0L) ((positionMs.toDouble() / durationMs.toDouble()) * 100.0).coerceIn(0.0, 100.0) else 0.0
}

data class OfflineDownloadRecord(
    val itemId: String,
    val origin: String, // "JELLYFIN" or "SMB"
    val title: String,
    val mediaType: String, // "Movie" or "Episode"
    val seriesName: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val overview: String? = null,
    val year: Int? = null,
    val resolutionLabel: String? = null,
    val hdrLabel: String? = null,
    val audioLabel: String? = null,
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val logoUrl: String = "",
    val localVideoPath: String = "",
    val localSubtitlePath: String? = null,
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val status: String = STATUS_QUEUED, // QUEUED, DOWNLOADING, COMPLETED, FAILED
    val errorMessage: String? = null,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val createdMs: Long = System.currentTimeMillis(),
    val extraSubtitlesCsv: String = "",
    val isWatched: Boolean = false
) {
    val progressFraction: Float
        get() = when {
            status == STATUS_COMPLETED -> 1f
            totalBytes > 0L -> (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    fun allSubtitlePaths(): List<String> {
        val extras = extraSubtitlesCsv.split('\n').map { it.trim() }.filter { it.isNotBlank() }
        return (listOfNotNull(localSubtitlePath?.takeIf { it.isNotBlank() }) + extras).distinct()
    }

    companion object {
        const val STATUS_QUEUED = "QUEUED"
        const val STATUS_DOWNLOADING = "DOWNLOADING"
        const val STATUS_PAUSED = "PAUSED"
        const val STATUS_WAITING_WIFI = "WAITING_WIFI"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_FAILED = "FAILED"
    }
}

/**
 * Zero-annotation-processor on-device SQLite store for Nova-style SMB indexed folders,
 * scraped movie/TV metadata, cached artwork paths, and local resume/watched/favorites state.
 */
class SmbCatalogDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val gson = Gson()

    init {
        runCatching { setWriteAheadLoggingEnabled(true) }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE indexed_folders (
                id TEXT PRIMARY KEY,
                share_id TEXT NOT NULL,
                folder_path TEXT NOT NULL,
                media_kind TEXT NOT NULL,
                last_scanned_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE smb_media_items (
                id TEXT PRIMARY KEY,
                share_id TEXT NOT NULL,
                relative_path TEXT NOT NULL,
                file_name TEXT NOT NULL,
                title TEXT NOT NULL,
                media_type TEXT NOT NULL,
                series_key TEXT,
                series_title TEXT,
                season_number INTEGER,
                episode_number INTEGER,
                year INTEGER,
                overview TEXT,
                rating REAL,
                genres_csv TEXT NOT NULL DEFAULT '',
                cast_json TEXT NOT NULL DEFAULT '[]',
                poster_url TEXT,
                backdrop_url TEXT,
                logo_url TEXT,
                resolution TEXT,
                hdr_format TEXT,
                audio_format TEXT,
                tmdb_id INTEGER,
                match_source TEXT NOT NULL DEFAULT 'FILENAME',
                position_ms INTEGER NOT NULL DEFAULT 0,
                duration_ms INTEGER NOT NULL DEFAULT 0,
                watched INTEGER NOT NULL DEFAULT 0,
                favorite INTEGER NOT NULL DEFAULT 0,
                last_played_ms INTEGER NOT NULL DEFAULT 0,
                updated_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_smb_media_share ON smb_media_items(share_id)")
        db.execSQL("CREATE INDEX idx_smb_media_series ON smb_media_items(series_key)")
        db.execSQL("CREATE INDEX idx_smb_media_title ON smb_media_items(title)")
        db.execSQL("CREATE INDEX idx_smb_media_series_title ON smb_media_items(series_title)")
        createOfflineDownloadsTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching {
                db.execSQL("ALTER TABLE smb_media_items ADD COLUMN logo_url TEXT")
            }
        }
        if (oldVersion < 3) {
            runCatching { db.execSQL("ALTER TABLE smb_media_items ADD COLUMN hdr_format TEXT") }
            runCatching { db.execSQL("ALTER TABLE smb_media_items ADD COLUMN audio_format TEXT") }
        }
        if (oldVersion < 4) {
            createOfflineDownloadsTable(db)
        }
        if (oldVersion < 5) {
            runCatching { db.execSQL("CREATE INDEX IF NOT EXISTS idx_smb_media_title ON smb_media_items(title)") }
            runCatching { db.execSQL("CREATE INDEX IF NOT EXISTS idx_smb_media_series_title ON smb_media_items(series_title)") }
        }
        if (oldVersion < 6) {
            runCatching { db.execSQL("ALTER TABLE offline_downloads ADD COLUMN extra_subtitles_csv TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE offline_downloads ADD COLUMN is_watched INTEGER NOT NULL DEFAULT 0") }
        }
    }

    private fun createOfflineDownloadsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS offline_downloads (
                item_id TEXT PRIMARY KEY,
                origin TEXT NOT NULL,
                title TEXT NOT NULL,
                media_type TEXT NOT NULL,
                series_name TEXT,
                season_number INTEGER,
                episode_number INTEGER,
                overview TEXT,
                year INTEGER,
                resolution_label TEXT,
                hdr_label TEXT,
                audio_label TEXT,
                poster_url TEXT NOT NULL DEFAULT '',
                backdrop_url TEXT NOT NULL DEFAULT '',
                logo_url TEXT NOT NULL DEFAULT '',
                local_video_path TEXT NOT NULL DEFAULT '',
                local_subtitle_path TEXT,
                total_bytes INTEGER NOT NULL DEFAULT 0,
                downloaded_bytes INTEGER NOT NULL DEFAULT 0,
                status TEXT NOT NULL DEFAULT 'QUEUED',
                error_message TEXT,
                duration_ms INTEGER NOT NULL DEFAULT 0,
                position_ms INTEGER NOT NULL DEFAULT 0,
                created_ms INTEGER NOT NULL DEFAULT 0,
                extra_subtitles_csv TEXT NOT NULL DEFAULT '',
                is_watched INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
    }

    // --- Indexed Folders ---

    @Synchronized
    fun getIndexedFolders(): List<IndexedSmbFolder> {
        val list = mutableListOf<IndexedSmbFolder>()
        readableDatabase.rawQuery("SELECT id, share_id, folder_path, media_kind, last_scanned_ms FROM indexed_folders ORDER BY folder_path ASC", null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    IndexedSmbFolder(
                        id = c.getString(0),
                        shareId = c.getString(1),
                        folderPath = c.getString(2),
                        mediaKind = c.getString(3),
                        lastScannedMs = c.getLong(4)
                    )
                )
            }
        }
        return list
    }

    @Synchronized
    fun upsertIndexedFolder(folder: IndexedSmbFolder) {
        val existing = getIndexedFolders().firstOrNull {
            it.shareId == folder.shareId && it.folderPath.equals(folder.folderPath, ignoreCase = true)
        }
        val values = ContentValues().apply {
            put("id", existing?.id ?: folder.id)
            put("share_id", folder.shareId)
            put("folder_path", folder.folderPath)
            put("media_kind", folder.mediaKind)
            put("last_scanned_ms", folder.lastScannedMs)
        }
        writableDatabase.insertWithOnConflict("indexed_folders", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun removeIndexedFolder(folderId: String) {
        writableDatabase.delete("indexed_folders", "id = ?", arrayOf(folderId))
    }

    // --- Scraped SMB Media Items ---

    @Synchronized
    fun getAllMediaItems(): List<SmbMediaRecord> {
        val list = mutableListOf<SmbMediaRecord>()
        readableDatabase.rawQuery(
            "SELECT * FROM smb_media_items ORDER BY updated_ms DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(readRecord(c))
            }
        }
        return list
    }

    @Synchronized
    fun searchMediaItems(query: String, limit: Int = 20): List<SmbMediaRecord> {
        val cleaned = query.trim().replace("%", "").replace("_", "")
        if (cleaned.isBlank()) return emptyList()
        val pattern = "%$cleaned%"
        val safeLimit = limit.coerceIn(1, 50)
        val list = mutableListOf<SmbMediaRecord>()
        readableDatabase.rawQuery(
            """
            SELECT * FROM smb_media_items
            WHERE title LIKE ? COLLATE NOCASE
               OR series_title LIKE ? COLLATE NOCASE
               OR genres_csv LIKE ? COLLATE NOCASE
            ORDER BY last_played_ms DESC, updated_ms DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(pattern, pattern, pattern, safeLimit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(readRecord(c))
            }
        }
        return list
    }

    @Synchronized
    fun getMediaById(id: String): SmbMediaRecord? {
        readableDatabase.rawQuery(
            "SELECT * FROM smb_media_items WHERE id = ? LIMIT 1",
            arrayOf(id)
        ).use { c ->
            return if (c.moveToFirst()) readRecord(c) else null
        }
    }

    @Synchronized
    fun upsertMediaItem(record: SmbMediaRecord) {
        // Preserve existing user watch progress / favorite state if re-scraping the same file
        val existing = getMediaById(record.id)
        val merged = if (existing != null) {
            record.copy(
                positionMs = maxOf(record.positionMs, existing.positionMs),
                durationMs = if (record.durationMs > 0L) record.durationMs else existing.durationMs,
                watched = existing.watched || record.watched,
                favorite = existing.favorite || record.favorite,
                lastPlayedMs = maxOf(record.lastPlayedMs, existing.lastPlayedMs)
            )
        } else {
            record
        }
        writeRecord(merged)
    }

    @Synchronized
    fun replaceMetadata(record: SmbMediaRecord) {
        writeRecord(record)
    }

    @Synchronized
    fun updatePlaybackProgress(
        itemId: String,
        positionMs: Long,
        durationMs: Long,
        markWatchedIfComplete: Boolean = true
    ) {
        val existing = getMediaById(itemId) ?: return
        val effectiveDuration = if (durationMs > 0L) durationMs else existing.durationMs
        val isComplete = markWatchedIfComplete &&
            effectiveDuration > 30_000L &&
            positionMs >= (effectiveDuration * 0.90).toLong()
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("position_ms", if (isComplete) 0L else positionMs.coerceAtLeast(0L))
            put("duration_ms", effectiveDuration)
            put("watched", if (isComplete || existing.watched) 1 else 0)
            put("last_played_ms", now)
            put("updated_ms", now)
        }
        writableDatabase.update("smb_media_items", values, "id = ?", arrayOf(itemId))
    }

    @Synchronized
    fun setWatched(itemId: String, watched: Boolean) {
        val values = ContentValues().apply {
            put("watched", if (watched) 1 else 0)
            if (watched) put("position_ms", 0L)
            put("updated_ms", System.currentTimeMillis())
        }
        writableDatabase.update("smb_media_items", values, "id = ?", arrayOf(itemId))
    }

    @Synchronized
    fun setFavorite(itemId: String, favorite: Boolean) {
        val values = ContentValues().apply {
            put("favorite", if (favorite) 1 else 0)
            put("updated_ms", System.currentTimeMillis())
        }
        writableDatabase.update("smb_media_items", values, "id = ?", arrayOf(itemId))
    }

    @Synchronized
    fun setSeriesFavorite(seriesKey: String, favorite: Boolean) {
        val values = ContentValues().apply {
            put("favorite", if (favorite) 1 else 0)
            put("updated_ms", System.currentTimeMillis())
        }
        writableDatabase.update("smb_media_items", values, "series_key = ?", arrayOf(seriesKey))
    }

    @Synchronized
    fun updateLogoUrl(itemId: String, logoUrl: String) {
        val values = ContentValues().apply {
            put("logo_url", logoUrl)
        }
        writableDatabase.update("smb_media_items", values, "id = ?", arrayOf(itemId))
    }

    @Synchronized
    fun updateSeriesLogoUrl(seriesKey: String, logoUrl: String) {
        val values = ContentValues().apply {
            put("logo_url", logoUrl)
        }
        writableDatabase.update("smb_media_items", values, "series_key = ?", arrayOf(seriesKey))
    }

    @Synchronized
    fun updateTechSpecs(
        itemId: String,
        resolution: String?,
        hdrFormat: String?,
        audioFormat: String?
    ) {
        val values = ContentValues().apply {
            if (!resolution.isNullOrBlank()) put("resolution", resolution)
            if (!hdrFormat.isNullOrBlank()) put("hdr_format", hdrFormat)
            if (!audioFormat.isNullOrBlank()) put("audio_format", audioFormat)
        }
        if (values.size() > 0) {
            writableDatabase.update("smb_media_items", values, "id = ?", arrayOf(itemId))
        }
    }

    @Synchronized
    fun deleteByShare(shareId: String) {
        writableDatabase.delete("indexed_folders", "share_id = ?", arrayOf(shareId))
        writableDatabase.delete("smb_media_items", "share_id = ?", arrayOf(shareId))
    }

    @Synchronized
    fun deleteMediaItemsByIds(ids: List<String>) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (id in ids) {
                db.delete("smb_media_items", "id = ?", arrayOf(id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun clearPlaybackProgress(itemId: String) {
        val values = ContentValues().apply {
            put("position_ms", 0L)
            put("last_played_ms", 0L)
        }
        writableDatabase.update("smb_media_items", values, "id = ?", arrayOf(itemId))
    }

    private fun writeRecord(r: SmbMediaRecord) {
        val values = ContentValues().apply {
            put("id", r.id)
            put("share_id", r.shareId)
            put("relative_path", r.relativePath)
            put("file_name", r.fileName)
            put("title", r.title)
            put("media_type", r.mediaType)
            put("series_key", r.seriesKey)
            put("series_title", r.seriesTitle)
            if (r.seasonNumber != null) put("season_number", r.seasonNumber) else putNull("season_number")
            if (r.episodeNumber != null) put("episode_number", r.episodeNumber) else putNull("episode_number")
            if (r.year != null) put("year", r.year) else putNull("year")
            put("overview", r.overview)
            if (r.rating != null) put("rating", r.rating) else putNull("rating")
            put("genres_csv", r.genres.joinToString("|"))
            put("cast_json", gson.toJson(r.cast))
            put("poster_url", r.posterUrl)
            put("backdrop_url", r.backdropUrl)
            put("logo_url", r.logoUrl)
            put("resolution", r.resolution)
            put("hdr_format", r.hdrFormat)
            put("audio_format", r.audioFormat)
            if (r.tmdbId != null) put("tmdb_id", r.tmdbId) else putNull("tmdb_id")
            put("match_source", r.matchSource)
            put("position_ms", r.positionMs)
            put("duration_ms", r.durationMs)
            put("watched", if (r.watched) 1 else 0)
            put("favorite", if (r.favorite) 1 else 0)
            put("last_played_ms", r.lastPlayedMs)
            put("updated_ms", r.updatedMs)
        }
        writableDatabase.insertWithOnConflict("smb_media_items", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun readRecord(c: android.database.Cursor): SmbMediaRecord {
        val castRaw = c.getString(c.getColumnIndexOrThrow("cast_json")) ?: "[]"
        val castList: List<PersonInfo> = runCatching {
            val type = object : TypeToken<List<PersonInfo>>() {}.type
            gson.fromJson<List<PersonInfo>>(castRaw, type) ?: emptyList()
        }.getOrDefault(emptyList())

        val genresCsv = c.getString(c.getColumnIndexOrThrow("genres_csv")) ?: ""
        val genres = genresCsv.split("|").filter { it.isNotBlank() }

        fun optInt(col: String): Int? {
            val idx = c.getColumnIndexOrThrow(col)
            return if (c.isNull(idx)) null else c.getInt(idx)
        }

        fun optFloat(col: String): Float? {
            val idx = c.getColumnIndexOrThrow(col)
            return if (c.isNull(idx)) null else c.getFloat(idx)
        }

        return SmbMediaRecord(
            id = c.getString(c.getColumnIndexOrThrow("id")),
            shareId = c.getString(c.getColumnIndexOrThrow("share_id")),
            relativePath = c.getString(c.getColumnIndexOrThrow("relative_path")),
            fileName = c.getString(c.getColumnIndexOrThrow("file_name")),
            title = c.getString(c.getColumnIndexOrThrow("title")),
            mediaType = c.getString(c.getColumnIndexOrThrow("media_type")),
            seriesKey = c.getString(c.getColumnIndexOrThrow("series_key")),
            seriesTitle = c.getString(c.getColumnIndexOrThrow("series_title")),
            seasonNumber = optInt("season_number"),
            episodeNumber = optInt("episode_number"),
            year = optInt("year"),
            overview = c.getString(c.getColumnIndexOrThrow("overview")),
            rating = optFloat("rating"),
            genres = genres,
            cast = castList,
            posterUrl = c.getString(c.getColumnIndexOrThrow("poster_url")),
            backdropUrl = c.getString(c.getColumnIndexOrThrow("backdrop_url")),
            logoUrl = c.getColumnIndex("logo_url").let { idx -> if (idx >= 0) c.getString(idx) else null },
            resolution = c.getString(c.getColumnIndexOrThrow("resolution")),
            hdrFormat = c.getColumnIndex("hdr_format").let { idx -> if (idx >= 0) c.getString(idx) else null },
            audioFormat = c.getColumnIndex("audio_format").let { idx -> if (idx >= 0) c.getString(idx) else null },
            tmdbId = optInt("tmdb_id"),
            matchSource = c.getString(c.getColumnIndexOrThrow("match_source")) ?: "FILENAME",
            positionMs = c.getLong(c.getColumnIndexOrThrow("position_ms")),
            durationMs = c.getLong(c.getColumnIndexOrThrow("duration_ms")),
            watched = c.getInt(c.getColumnIndexOrThrow("watched")) == 1,
            favorite = c.getInt(c.getColumnIndexOrThrow("favorite")) == 1,
            lastPlayedMs = c.getLong(c.getColumnIndexOrThrow("last_played_ms")),
            updatedMs = c.getLong(c.getColumnIndexOrThrow("updated_ms"))
        )
    }

    // --- Offline Downloads Catalog ---

    @Synchronized
    fun getAllDownloads(): List<OfflineDownloadRecord> {
        val list = mutableListOf<OfflineDownloadRecord>()
        readableDatabase.rawQuery(
            "SELECT * FROM offline_downloads ORDER BY created_ms DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(readDownload(c))
            }
        }
        return list
    }

    @Synchronized
    fun getDownloadById(itemId: String): OfflineDownloadRecord? {
        readableDatabase.rawQuery(
            "SELECT * FROM offline_downloads WHERE item_id = ? LIMIT 1",
            arrayOf(itemId)
        ).use { c ->
            return if (c.moveToFirst()) readDownload(c) else null
        }
    }

    @Synchronized
    fun upsertDownload(r: OfflineDownloadRecord) {
        val values = ContentValues().apply {
            put("item_id", r.itemId)
            put("origin", r.origin)
            put("title", r.title)
            put("media_type", r.mediaType)
            put("series_name", r.seriesName)
            if (r.seasonNumber != null) put("season_number", r.seasonNumber) else putNull("season_number")
            if (r.episodeNumber != null) put("episode_number", r.episodeNumber) else putNull("episode_number")
            put("overview", r.overview)
            if (r.year != null) put("year", r.year) else putNull("year")
            put("resolution_label", r.resolutionLabel)
            put("hdr_label", r.hdrLabel)
            put("audio_label", r.audioLabel)
            put("poster_url", r.posterUrl)
            put("backdrop_url", r.backdropUrl)
            put("logo_url", r.logoUrl)
            put("local_video_path", r.localVideoPath)
            put("local_subtitle_path", r.localSubtitlePath)
            put("total_bytes", r.totalBytes)
            put("downloaded_bytes", r.downloadedBytes)
            put("status", r.status)
            put("error_message", r.errorMessage)
            put("duration_ms", r.durationMs)
            put("position_ms", r.positionMs)
            put("created_ms", r.createdMs)
            put("extra_subtitles_csv", r.extraSubtitlesCsv)
            put("is_watched", if (r.isWatched) 1 else 0)
        }
        writableDatabase.insertWithOnConflict("offline_downloads", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun updateDownloadPlaybackPosition(itemId: String, positionMs: Long, durationMs: Long) {
        val existing = getDownloadById(itemId)
        val effDuration = if (durationMs > 0L) durationMs else (existing?.durationMs ?: 0L)
        val isComplete = effDuration > 30_000L && positionMs >= (effDuration * 0.90).toLong()
        val values = ContentValues().apply {
            put("position_ms", positionMs.coerceAtLeast(0L))
            if (durationMs > 0L) put("duration_ms", durationMs)
            if (isComplete) put("is_watched", 1)
        }
        writableDatabase.update("offline_downloads", values, "item_id = ?", arrayOf(itemId))
    }

    @Synchronized
    fun deleteDownload(itemId: String) {
        writableDatabase.delete("offline_downloads", "item_id = ?", arrayOf(itemId))
    }

    private fun readDownload(c: android.database.Cursor): OfflineDownloadRecord {
        fun optInt(col: String): Int? {
            val idx = c.getColumnIndex(col)
            return if (idx < 0 || c.isNull(idx)) null else c.getInt(idx)
        }
        fun optString(col: String): String {
            val idx = c.getColumnIndex(col)
            return if (idx < 0 || c.isNull(idx)) "" else c.getString(idx) ?: ""
        }
        return OfflineDownloadRecord(
            itemId = c.getString(c.getColumnIndexOrThrow("item_id")),
            origin = c.getString(c.getColumnIndexOrThrow("origin")),
            title = c.getString(c.getColumnIndexOrThrow("title")),
            mediaType = c.getString(c.getColumnIndexOrThrow("media_type")),
            seriesName = c.getString(c.getColumnIndexOrThrow("series_name")),
            seasonNumber = optInt("season_number"),
            episodeNumber = optInt("episode_number"),
            overview = c.getString(c.getColumnIndexOrThrow("overview")),
            year = optInt("year"),
            resolutionLabel = c.getString(c.getColumnIndexOrThrow("resolution_label")),
            hdrLabel = c.getString(c.getColumnIndexOrThrow("hdr_label")),
            audioLabel = c.getString(c.getColumnIndexOrThrow("audio_label")),
            posterUrl = c.getString(c.getColumnIndexOrThrow("poster_url")) ?: "",
            backdropUrl = c.getString(c.getColumnIndexOrThrow("backdrop_url")) ?: "",
            logoUrl = c.getString(c.getColumnIndexOrThrow("logo_url")) ?: "",
            localVideoPath = c.getString(c.getColumnIndexOrThrow("local_video_path")) ?: "",
            localSubtitlePath = c.getString(c.getColumnIndexOrThrow("local_subtitle_path")),
            totalBytes = c.getLong(c.getColumnIndexOrThrow("total_bytes")),
            downloadedBytes = c.getLong(c.getColumnIndexOrThrow("downloaded_bytes")),
            status = c.getString(c.getColumnIndexOrThrow("status")) ?: OfflineDownloadRecord.STATUS_QUEUED,
            errorMessage = c.getString(c.getColumnIndexOrThrow("error_message")),
            durationMs = c.getLong(c.getColumnIndexOrThrow("duration_ms")),
            positionMs = c.getLong(c.getColumnIndexOrThrow("position_ms")),
            createdMs = c.getLong(c.getColumnIndexOrThrow("created_ms")),
            extraSubtitlesCsv = optString("extra_subtitles_csv"),
            isWatched = (optInt("is_watched") ?: 0) == 1
        )
    }

    companion object {
        private const val DB_NAME = "notjustfin_smb_catalog.db"
        private const val DB_VERSION = 6

        @Volatile
        private var instance: SmbCatalogDatabase? = null

        fun getInstance(context: Context): SmbCatalogDatabase {
            return instance ?: synchronized(this) {
                instance ?: SmbCatalogDatabase(context.applicationContext).also { instance = it }
            }
        }

        fun makeItemId(shareId: String, relativePath: String): String =
            "smb:$shareId:${SmbClientManager.sanitizeRelativePath(relativePath)}"
    }
}
