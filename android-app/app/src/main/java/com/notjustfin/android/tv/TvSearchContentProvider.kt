package com.notjustfin.android.tv

import android.app.SearchManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.BaseColumns
import com.notjustfin.android.data.JellyfinClient
import com.notjustfin.android.data.MediaOrigin
import com.notjustfin.android.data.SessionManager
import com.notjustfin.android.data.UnifiedMediaMapper
import com.notjustfin.android.smb.SmbCatalogDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

data class TvVoiceSearchSuggestion(
    val id: String,
    val title: String,
    val type: String,
    val year: Int?,
    val origin: MediaOrigin,
    val posterUrl: String,
    val durationMs: Long
)

/**
 * Exposes NotJustFin's Jellyfin + SMB catalog to Google TV / Android TV system-wide
 * Voice Search and Android SearchManager suggestions.
 */
class TvSearchContentProvider : ContentProvider() {

    private val uriMatcher = UriMatcher(UriMatcher.NO_MATCH).apply {
        addURI(AUTHORITY, SearchManager.SUGGEST_URI_PATH_QUERY, SEARCH_SUGGEST)
        addURI(AUTHORITY, "${SearchManager.SUGGEST_URI_PATH_QUERY}/*", SEARCH_SUGGEST)
    }

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String? = when (uriMatcher.match(uri)) {
        SEARCH_SUGGEST -> SearchManager.SUGGEST_MIME_TYPE
        else -> null
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val rawQuery = (selectionArgs?.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.takeUnless { it == SearchManager.SUGGEST_URI_PATH_QUERY })
            .orEmpty()
            .trim()

        val cursor = MatrixCursor(COLUMNS)
        if (rawQuery.length < 2) return cursor

        val ctx = context?.applicationContext ?: return cursor
        val suggestions = runBlocking(Dispatchers.IO) {
            collectSuggestions(ctx, rawQuery)
        }

        suggestions.forEachIndexed { idx, entry ->
            val subtitle = buildSuggestionSubtitle(entry.type, entry.year, entry.origin)
            val poster = entry.posterUrl.takeIf {
                it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
            }
            cursor.addRow(
                arrayOf(
                    idx.toLong() + 1L,
                    entry.title,
                    subtitle,
                    poster,
                    Intent.ACTION_VIEW,
                    formatSuggestionDeepLink(entry.id),
                    entry.year ?: 0,
                    entry.durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                )
            )
        }
        return cursor
    }

    private suspend fun collectSuggestions(
        ctx: android.content.Context,
        query: String
    ): List<TvVoiceSearchSuggestion> {
        val db = SmbCatalogDatabase.getInstance(ctx)
        val smbMatches = runCatching { db.searchMediaItems(query, limit = 16) }.getOrDefault(emptyList())
        val smbResults = mutableListOf<TvVoiceSearchSuggestion>()
        val seenSmbSeries = HashSet<String>()

        for (rec in smbMatches) {
            if (rec.mediaType == "Episode" && !rec.seriesKey.isNullOrBlank()) {
                if (!seenSmbSeries.add(rec.seriesKey)) continue
                smbResults.add(
                    TvVoiceSearchSuggestion(
                        id = rec.seriesKey,
                        title = rec.seriesTitle?.takeIf { it.isNotBlank() } ?: rec.title,
                        type = "Series",
                        year = rec.year,
                        origin = MediaOrigin.SMB,
                        posterUrl = rec.posterUrl.orEmpty(),
                        durationMs = rec.durationMs
                    )
                )
            } else {
                smbResults.add(
                    TvVoiceSearchSuggestion(
                        id = rec.id,
                        title = rec.title,
                        type = rec.mediaType,
                        year = rec.year,
                        origin = MediaOrigin.SMB,
                        posterUrl = rec.posterUrl.orEmpty(),
                        durationMs = rec.durationMs
                    )
                )
            }
        }

        val session = runCatching { SessionManager(ctx).loadSession() }.getOrNull()
        val jfResults = if (session != null) {
            withTimeoutOrNull(1800L) {
                runCatching {
                    val service = JellyfinClient.createService(session.serverUrl)
                    val auth = JellyfinClient.authHeader(session.deviceId, session.accessToken)
                    service.getLibraryItems(
                        authHeader = auth,
                        userId = session.userId,
                        includeItemTypes = "Movie,Series",
                        sortBy = "SortName",
                        sortOrder = "Ascending",
                        searchTerm = query,
                        limit = 12
                    ).items.map { item ->
                        val mapped = UnifiedMediaMapper.fromJellyfin(session, item)
                        TvVoiceSearchSuggestion(
                            id = mapped.id,
                            title = mapped.name,
                            type = mapped.type,
                            year = mapped.productionYear,
                            origin = MediaOrigin.JELLYFIN,
                            posterUrl = mapped.posterUrl,
                            durationMs = mapped.runtimeSeconds * 1000L
                        )
                    }
                }.getOrDefault(emptyList())
            }.orEmpty()
        } else {
            emptyList()
        }

        return dedupeAndRankSuggestions(jfResults + smbResults, maxCount = 15)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    companion object {
        const val AUTHORITY = "com.notjustfin.android.tv.search"
        private const val SEARCH_SUGGEST = 1

        private val COLUMNS = arrayOf(
            BaseColumns._ID,
            SearchManager.SUGGEST_COLUMN_TEXT_1,
            SearchManager.SUGGEST_COLUMN_TEXT_2,
            SearchManager.SUGGEST_COLUMN_RESULT_CARD_IMAGE,
            SearchManager.SUGGEST_COLUMN_INTENT_ACTION,
            SearchManager.SUGGEST_COLUMN_INTENT_DATA,
            SearchManager.SUGGEST_COLUMN_PRODUCTION_YEAR,
            SearchManager.SUGGEST_COLUMN_DURATION
        )

        fun buildSuggestionSubtitle(
            type: String,
            year: Int?,
            origin: MediaOrigin
        ): String {
            val typeLabel = if (type.equals("Series", ignoreCase = true)) "Series" else "Movie"
            return listOfNotNull(
                typeLabel,
                year?.takeIf { it > 1880 }?.toString(),
                origin.label
            ).joinToString(" · ")
        }

        fun formatSuggestionDeepLink(itemId: String): String {
            val encoded = java.net.URLEncoder.encode(itemId, "UTF-8").replace("+", "%20")
            return "notjustfin://detail?id=$encoded"
        }

        fun dedupeAndRankSuggestions(
            items: List<TvVoiceSearchSuggestion>,
            maxCount: Int = 15
        ): List<TvVoiceSearchSuggestion> {
            val seenIds = HashSet<String>()
            val out = mutableListOf<TvVoiceSearchSuggestion>()
            for (entry in items) {
                if (entry.title.isBlank()) continue
                if (seenIds.add(entry.id)) {
                    out.add(entry)
                    if (out.size >= maxCount) break
                }
            }
            return out
        }
    }
}
