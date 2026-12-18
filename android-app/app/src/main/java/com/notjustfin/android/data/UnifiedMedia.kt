package com.notjustfin.android.data

import com.notjustfin.android.smb.SmbCatalogDatabase
import com.notjustfin.android.smb.SmbMediaRecord
import java.time.Instant

enum class MediaOrigin(val label: String) {
    JELLYFIN("Jellyfin"),
    SMB("SMB"),
    OFFLINE("Downloaded"),
    EXTERNAL("Stream / File")
}

/**
 * Unified presentation & playback model shared across Jellyfin and Nova-style SMB libraries.
 */
data class UnifiedMediaItem(
    val id: String,
    val origin: MediaOrigin,
    val name: String,
    val type: String, // "Movie", "Series", "Episode"
    val overview: String? = null,
    val productionYear: Int? = null,
    val officialRating: String? = null,
    val communityRating: Float? = null,
    val runtimeSeconds: Long = 0L,
    val playbackPositionSeconds: Long = 0L,
    val playedPercentage: Double = 0.0,
    val isFavorite: Boolean = false,
    val isPlayed: Boolean = false,
    val unplayedItemCount: Int? = null,
    val genres: List<String> = emptyList(),
    val seriesId: String? = null,
    val seriesName: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val resolutionLabel: String? = null,
    val hdrLabel: String? = null,
    val audioLabel: String? = null,
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val logoUrl: String = "",
    val cast: List<PersonInfo> = emptyList(),
    val jellyfinItem: JellyfinItem? = null,
    val smbRecord: SmbMediaRecord? = null,
    val smbShare: SmbShareConfig? = null,
    val smbRelativePath: String? = null,
    val smbSeriesKey: String? = null,
    val smbEpisodes: List<UnifiedMediaItem> = emptyList(),
    val lastPlayedMs: Long = 0L,
    val dateAddedMs: Long = 0L,
    val childCount: Int? = null,
    val localFilePath: String? = null,
    val localSubtitlePath: String? = null,
    val externalUri: String? = null
)

object UnifiedMediaMapper {

    private val BR_TAG_REGEX = Regex("""<\s*br\s*/?\s*>""", RegexOption.IGNORE_CASE)
    private val BLOCK_END_REGEX = Regex("""<\s*/\s*(p|div)\s*>""", RegexOption.IGNORE_CASE)
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val MULTI_NEWLINE_REGEX = Regex("""\n{3,}""")

    fun sanitizeOverview(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw
            .replace("\r\n", "\n")
            .replace(BR_TAG_REGEX, "\n")
            .replace(BLOCK_END_REGEX, "\n\n")
            .replace(HTML_TAG_REGEX, "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace(MULTI_NEWLINE_REGEX, "\n\n")
            .lines()
            .joinToString("\n") { it.trimEnd() }
            .trim()
        return cleaned.takeIf { it.isNotBlank() }
    }

    fun fromJellyfin(session: ServerSession, item: JellyfinItem): UnifiedMediaItem {
        val safeCast = item.people.orEmpty().mapNotNull { person ->
            val rawName: String? = person.name
            val safeName = rawName?.trim().orEmpty()
            if (safeName.isBlank()) null else PersonInfo(
                id = person.id,
                name = safeName,
                role = person.role,
                type = person.type
            )
        }
        val parsedAddedMs = item.dateCreated?.let { raw ->
            runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()
        } ?: 0L
        val rawUnplayed = item.userData?.unplayedItemCount?.coerceAtLeast(0)
        val resolvedPlayed = if (item.type == "Series") {
            item.userData?.played == true || rawUnplayed == 0
        } else {
            item.userData?.played == true
        }
        return UnifiedMediaItem(
            id = "jf:${item.id}",
            origin = MediaOrigin.JELLYFIN,
            name = item.name,
            type = item.type,
            overview = sanitizeOverview(item.overview),
            productionYear = item.productionYear,
            officialRating = item.officialRating,
            communityRating = item.communityRating,
            runtimeSeconds = item.runtimeSeconds,
            playbackPositionSeconds = item.playbackPositionSeconds,
            playedPercentage = item.userData?.playedPercentage ?: 0.0,
            isFavorite = item.userData?.isFavorite == true,
            isPlayed = resolvedPlayed,
            unplayedItemCount = if (item.type == "Series") rawUnplayed else null,
            genres = item.genres,
            seriesId = item.seriesId,
            seriesName = item.seriesName,
            seasonNumber = item.seasonNumber,
            episodeNumber = item.episodeNumber,
            resolutionLabel = item.resolutionLabel,
            hdrLabel = item.hdrLabel,
            audioLabel = item.audioLabel,
            posterUrl = JellyfinClient.posterUrl(session, item),
            backdropUrl = JellyfinClient.backdropUrl(session, item),
            logoUrl = JellyfinClient.logoUrl(session, item),
            cast = safeCast,
            jellyfinItem = item,
            dateAddedMs = parsedAddedMs,
            childCount = item.childCount
        )
    }

    fun fromSmbRecord(record: SmbMediaRecord, share: SmbShareConfig?): UnifiedMediaItem {
        val parsedSpecs = com.notjustfin.android.smb.MediaFilenameParser.parseTechSpecs(
            record.fileName,
            record.relativePath
        )
        return UnifiedMediaItem(
            id = record.id,
            origin = MediaOrigin.SMB,
            name = record.title,
            type = record.mediaType,
            overview = sanitizeOverview(record.overview),
            productionYear = record.year,
            communityRating = record.rating,
            runtimeSeconds = record.durationMs / 1000L,
            playbackPositionSeconds = record.positionMs / 1000L,
            playedPercentage = record.playedPercentage,
            isFavorite = record.favorite,
            isPlayed = record.watched,
            genres = record.genres,
            seriesId = record.seriesKey,
            seriesName = record.seriesTitle,
            seasonNumber = record.seasonNumber,
            episodeNumber = record.episodeNumber,
            resolutionLabel = record.resolution?.takeIf { it.isNotBlank() } ?: parsedSpecs.resolution,
            hdrLabel = record.hdrFormat?.takeIf { it.isNotBlank() } ?: parsedSpecs.hdrFormat,
            audioLabel = record.audioFormat?.takeIf { it.isNotBlank() } ?: parsedSpecs.audioFormat,
            posterUrl = record.posterUrl ?: "",
            backdropUrl = record.backdropUrl ?: record.posterUrl ?: "",
            logoUrl = record.logoUrl ?: "",
            cast = record.cast,
            smbRecord = record,
            smbShare = share,
            smbRelativePath = record.relativePath,
            smbSeriesKey = record.seriesKey,
            lastPlayedMs = record.lastPlayedMs,
            dateAddedMs = record.updatedMs
        )
    }

    /**
     * Converts raw SMB database records into a cinema library of Movies + grouped Series,
     * plus Continue Watching and Next Up shelves matching Nova Video Player behavior.
     */
    fun buildSmbLibrary(
        records: List<SmbMediaRecord>,
        sharesById: Map<String, SmbShareConfig>
    ): SmbLibraryProjection {
        val movies = records
            .filter { it.mediaType == "Movie" }
            .map { fromSmbRecord(it, sharesById[it.shareId]) }

        val episodeGroups = records
            .filter { it.mediaType == "Episode" && !it.seriesKey.isNullOrBlank() }
            .groupBy { it.seriesKey!! }

        val seriesList = mutableListOf<UnifiedMediaItem>()
        val nextUpList = mutableListOf<UnifiedMediaItem>()

        episodeGroups.forEach { (seriesKey, epRecords) ->
            val sortedEps = epRecords
                .sortedWith(compareBy({ it.seasonNumber ?: 0 }, { it.episodeNumber ?: 0 }, { it.fileName }))
                .map { fromSmbRecord(it, sharesById[it.shareId]) }

            val rep = sortedEps.firstOrNull { it.posterUrl.isNotBlank() } ?: sortedEps.first()
            val unplayedCount = sortedEps.count { !it.isPlayed }
            val allWatched = sortedEps.isNotEmpty() && unplayedCount == 0
            val anyFavorite = sortedEps.any { it.isFavorite }

            val latestUpdated = epRecords.maxOfOrNull { it.updatedMs } ?: 0L

            seriesList.add(
                UnifiedMediaItem(
                    id = seriesKey,
                    origin = MediaOrigin.SMB,
                    name = rep.seriesName ?: rep.name,
                    type = "Series",
                    overview = rep.overview,
                    productionYear = rep.productionYear,
                    communityRating = rep.communityRating,
                    isFavorite = anyFavorite,
                    isPlayed = allWatched,
                    unplayedItemCount = unplayedCount,
                    genres = rep.genres,
                    resolutionLabel = sortedEps.firstNotNullOfOrNull { it.resolutionLabel },
                    hdrLabel = sortedEps.firstNotNullOfOrNull { it.hdrLabel },
                    audioLabel = sortedEps.firstNotNullOfOrNull { it.audioLabel },
                    posterUrl = rep.posterUrl,
                    backdropUrl = rep.backdropUrl,
                    logoUrl = rep.logoUrl,
                    cast = rep.cast,
                    smbShare = rep.smbShare,
                    smbSeriesKey = seriesKey,
                    smbEpisodes = sortedEps,
                    dateAddedMs = latestUpdated
                )
            )

            // If at least one episode was started/watched, surface the next unwatched episode in Next Up
            val hasActivity = sortedEps.any { it.isPlayed || it.playbackPositionSeconds > 15 }
            if (hasActivity) {
                val nextUnwatched = sortedEps.firstOrNull { !it.isPlayed }
                if (nextUnwatched != null) {
                    nextUpList.add(nextUnwatched)
                }
            }
        }

        val resumeList = records
            .filter { !it.watched && it.positionMs > 15_000L }
            .sortedByDescending { it.lastPlayedMs }
            .map { fromSmbRecord(it, sharesById[it.shareId]) }

        return SmbLibraryProjection(
            libraryItems = (movies + seriesList).sortedByDescending { it.smbRecord?.updatedMs ?: 0L },
            resumeItems = resumeList,
            nextUpItems = nextUpList
        )
    }

    fun fromRawSmbVideo(
        share: SmbShareConfig,
        relativePath: String,
        fileName: String,
        existingRecord: SmbMediaRecord?
    ): UnifiedMediaItem {
        if (existingRecord != null) {
            return fromSmbRecord(existingRecord, share)
        }
        val cleanTitle = fileName.substringBeforeLast('.').replace('.', ' ').replace('_', ' ')
        val specs = com.notjustfin.android.smb.MediaFilenameParser.parseTechSpecs(fileName, relativePath)
        return UnifiedMediaItem(
            id = SmbCatalogDatabase.makeItemId(share.id, relativePath),
            origin = MediaOrigin.SMB,
            name = cleanTitle,
            type = "Movie",
            resolutionLabel = specs.resolution,
            hdrLabel = specs.hdrFormat,
            audioLabel = specs.audioFormat,
            smbShare = share,
            smbRelativePath = relativePath
        )
    }

    fun fromExternalUri(uriString: String, displayName: String? = null): UnifiedMediaItem {
        val rawTitle = displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: uriString.substringAfterLast('/').substringBefore('?').substringBefore('#')
                .takeIf { it.isNotBlank() }
            ?: "External Video"
        val cleanTitle = rawTitle.substringBeforeLast('.').replace('.', ' ').replace('_', ' ')
            .ifBlank { rawTitle }
        val specs = com.notjustfin.android.smb.MediaFilenameParser.parseTechSpecs(rawTitle, uriString)
        return UnifiedMediaItem(
            id = "ext:${uriString.hashCode().toUInt()}",
            origin = MediaOrigin.EXTERNAL,
            name = cleanTitle,
            type = "Movie",
            resolutionLabel = specs.resolution,
            hdrLabel = specs.hdrFormat,
            audioLabel = specs.audioFormat,
            externalUri = uriString
        )
    }
}

data class SmbLibraryProjection(
    val libraryItems: List<UnifiedMediaItem> = emptyList(),
    val resumeItems: List<UnifiedMediaItem> = emptyList(),
    val nextUpItems: List<UnifiedMediaItem> = emptyList()
)
