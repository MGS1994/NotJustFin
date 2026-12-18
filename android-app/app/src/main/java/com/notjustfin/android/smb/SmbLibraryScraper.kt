package com.notjustfin.android.smb

import android.content.Context
import com.hierynomus.smbj.share.DiskShare
import com.notjustfin.android.data.SmbPruneDiff
import com.notjustfin.android.data.SmbShareConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class SmbScrapeProgress(
    val isRunning: Boolean = false,
    val scannedCount: Int = 0,
    val totalCount: Int = 0,
    val currentLabel: String = ""
)

/**
 * Nova-style hybrid zero-key media scraper for SMB shares:
 * 1. Walks indexed SMB folders up to depth 4 (skipping sample/extras clips).
 * 2. Reads local .nfo XML and caches local folder posters/fanart if present.
 * 3. Automatically enriches with zero-key online metadata (Cinemeta -> TVMaze -> IMDb Suggest -> Wikipedia).
 * 4. Supports automatic on-launch backfill for any previously indexed items missing posters or overviews.
 */
object SmbLibraryScraper {

    suspend fun scrapeIndexedFolder(
        context: Context,
        share: SmbShareConfig,
        folder: IndexedSmbFolder,
        db: SmbCatalogDatabase,
        onProgress: (SmbScrapeProgress) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        val artDir = File(context.filesDir, "smb_art").apply { mkdirs() }
        val discovered = mutableListOf<Pair<SmbRemoteEntry, List<SmbRemoteEntry>>>()

        val client = SmbClientManager.createClient()
        try {
            val connection = client.connect(share.host.trim(), share.port)
            connection.use { conn ->
                val session = conn.authenticate(SmbClientManager.buildAuth(share))
                session.use { sess ->
                    val diskShare = sess.connectShare(share.shareName.trim()) as? DiskShare
                        ?: return@withContext 0
                    diskShare.use { ds ->
                        collectVideosRecursive(
                            diskShare = ds,
                            currentPath = SmbClientManager.sanitizeRelativePath(folder.folderPath),
                            depth = 0,
                            out = discovered
                        )

                        val total = discovered.size
                        val existingForShare = db.getAllMediaItems().filter { it.shareId == share.id }
                        val existingByPath = existingForShare.associateBy {
                            SmbPruneDiff.normalizePath(it.relativePath)
                        }
                        val seriesMetaCache = mutableMapOf<String, ResolvedMediaMetadata?>()
                        var count = 0

                        for ((video, siblings) in discovered) {
                            count++
                            onProgress(
                                SmbScrapeProgress(
                                    isRunning = true,
                                    scannedCount = count,
                                    totalCount = total,
                                    currentLabel = video.name
                                )
                            )

                            val normPath = SmbPruneDiff.normalizePath(video.relativePath)
                            val existingRec = existingByPath[normPath]
                            if (existingRec != null &&
                                !existingRec.posterUrl.isNullOrBlank() &&
                                !existingRec.overview.isNullOrBlank()
                            ) {
                                // Incremental fast-path: skip redundant online scraping for already-matched files
                                continue
                            }

                            val parentName = SmbClientManager.parentPath(video.relativePath)
                                .substringAfterLast('\\', "")
                            val parsed = MediaFilenameParser.parse(video.name, parentName, folder.mediaKind)

                            // 1. Check adjacent .nfo file (video stem .nfo, movie.nfo, or tvshow.nfo)
                            val videoStem = video.name.substringBeforeLast('.').lowercase()
                            val nfoEntry = siblings.firstOrNull {
                                it.isNfo && it.name.substringBeforeLast('.').lowercase() == videoStem
                            } ?: siblings.firstOrNull {
                                it.isNfo && (it.name.equals("movie.nfo", true) || it.name.equals("tvshow.nfo", true))
                            }
                            val nfo = nfoEntry?.let { entry ->
                                try {
                                    SmbClientManager.readSmallFileOnShare(ds, entry.relativePath, maxBytes = 1024 * 1024)
                                        ?.let { MediaFilenameParser.parseNfoXml(it) }
                                } catch (_: Throwable) {
                                    null
                                }
                            }

                            // 2. Check & cache local artwork in same SMB directory
                            var posterUrl = cacheLocalArtwork(
                                ds, share.id, siblings, artDir,
                                preferredNames = listOf(
                                    "$videoStem-poster",
                                    videoStem,
                                    "poster",
                                    "folder",
                                    "cover"
                                )
                            )
                            var backdropUrl = cacheLocalArtwork(
                                ds, share.id, siblings, artDir,
                                preferredNames = listOf(
                                    "$videoStem-fanart",
                                    "$videoStem-backdrop",
                                    "fanart",
                                    "backdrop"
                                )
                            )
                            var logoUrl = cacheLocalArtwork(
                                ds, share.id, siblings, artDir,
                                preferredNames = listOf(
                                    "$videoStem-clearlogo",
                                    "$videoStem-logo",
                                    "clearlogo",
                                    "logo"
                                )
                            )

                            var title = nfo?.title ?: parsed.cleanTitle
                            var seriesTitle = if (parsed.isEpisode) {
                                nfo?.seriesTitle ?: parsed.cleanTitle
                            } else null
                            var year = nfo?.year ?: parsed.year
                            var overview = nfo?.overview
                            var rating = nfo?.rating
                            var genres = nfo?.genres ?: emptyList()
                            var cast = nfo?.cast ?: emptyList()
                            var matchSource = if (nfo != null) "NFO" else "FILENAME"

                            // 3. Zero-key online metadata & poster enrichment (Cinemeta / TVMaze / IMDb / Wikipedia)
                            if (parsed.isEpisode) {
                                val showQuery = seriesTitle ?: parsed.cleanTitle
                                val cacheKey = "${showQuery.lowercase()}_${year ?: 0}"
                                val seriesMeta = if (seriesMetaCache.containsKey(cacheKey)) {
                                    seriesMetaCache[cacheKey]
                                } else {
                                    try {
                                        OpenMetadataClient.resolveSeries(showQuery, year)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Throwable) {
                                        null
                                    }.also {
                                        seriesMetaCache[cacheKey] = it
                                    }
                                }
                                if (seriesMeta != null) {
                                    seriesTitle = seriesMeta.title.ifBlank { seriesTitle }
                                    year = year ?: seriesMeta.year
                                    if (genres.isEmpty()) genres = seriesMeta.genres
                                    if (cast.isEmpty()) cast = seriesMeta.cast
                                    if (posterUrl.isNullOrBlank()) posterUrl = seriesMeta.posterUrl
                                    if (backdropUrl.isNullOrBlank()) backdropUrl = seriesMeta.backdropUrl
                                    if (logoUrl.isNullOrBlank()) logoUrl = seriesMeta.logoUrl

                                    val sNum = nfo?.seasonNumber ?: parsed.seasonNumber ?: 1
                                    val eNum = nfo?.episodeNumber ?: parsed.episodeNumber ?: 1
                                    val epMeta = seriesMeta.episodes.firstOrNull {
                                        it.season == sNum && it.episode == eNum
                                    } ?: seriesMeta.episodes.firstOrNull { it.episode == eNum }

                                    title = epMeta?.title?.takeIf { it.isNotBlank() }
                                        ?: nfo?.title
                                        ?: "Episode $eNum"
                                    overview = overview ?: epMeta?.overview ?: seriesMeta.overview
                                    rating = rating ?: seriesMeta.rating
                                    if (!epMeta?.stillUrl.isNullOrBlank()) {
                                        backdropUrl = epMeta?.stillUrl
                                    }
                                    matchSource = "OPEN_META"
                                }
                            } else {
                                val movieMeta = try {
                                    OpenMetadataClient.resolveMovie(title, year)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Throwable) {
                                    null
                                }
                                if (movieMeta != null) {
                                    title = movieMeta.title.ifBlank { title }
                                    year = year ?: movieMeta.year
                                    overview = overview ?: movieMeta.overview
                                    rating = rating ?: movieMeta.rating
                                    if (genres.isEmpty()) genres = movieMeta.genres
                                    if (cast.isEmpty()) cast = movieMeta.cast
                                    if (posterUrl.isNullOrBlank()) posterUrl = movieMeta.posterUrl
                                    if (backdropUrl.isNullOrBlank()) backdropUrl = movieMeta.backdropUrl
                                    if (logoUrl.isNullOrBlank()) logoUrl = movieMeta.logoUrl
                                    matchSource = "OPEN_META"
                                }
                            }

                            val seriesKey = if (parsed.isEpisode) {
                                "smb_series:${(seriesTitle ?: parsed.cleanTitle).lowercase().trim()}"
                            } else null

                            val record = SmbMediaRecord(
                                id = SmbCatalogDatabase.makeItemId(share.id, video.relativePath),
                                shareId = share.id,
                                relativePath = video.relativePath,
                                fileName = video.name,
                                title = title,
                                mediaType = if (parsed.isEpisode) "Episode" else "Movie",
                                seriesKey = seriesKey,
                                seriesTitle = seriesTitle,
                                seasonNumber = nfo?.seasonNumber ?: parsed.seasonNumber,
                                episodeNumber = nfo?.episodeNumber ?: parsed.episodeNumber,
                                year = year,
                                overview = overview,
                                rating = rating,
                                genres = genres,
                                cast = cast,
                                posterUrl = posterUrl,
                                backdropUrl = backdropUrl ?: posterUrl,
                                logoUrl = logoUrl,
                                resolution = parsed.resolution,
                                hdrFormat = parsed.hdrFormat,
                                audioFormat = parsed.audioFormat,
                                tmdbId = nfo?.tmdbId,
                                matchSource = matchSource,
                                updatedMs = System.currentTimeMillis()
                            )
                            db.upsertMediaItem(record)
                        }

                        // Prune records in this indexed folder whose source files were deleted or moved on the NAS
                        val discoveredPaths = discovered.map { it.first.relativePath }.toSet()
                        val staleIds = SmbPruneDiff.findStaleRecordIds(
                            existingRecords = existingForShare,
                            shareId = share.id,
                            folderPath = folder.folderPath,
                            discoveredRelativePaths = discoveredPaths
                        )
                        if (staleIds.isNotEmpty()) {
                            db.deleteMediaItemsByIds(staleIds)
                        }

                        db.upsertIndexedFolder(folder.copy(lastScannedMs = System.currentTimeMillis()))
                        total
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            0
        } finally {
            runCatching { client.close() }
            onProgress(SmbScrapeProgress(isRunning = false))
        }
    }

    /**
     * Automatically backfills posters, backdrops, cast, genres, and plot details on app launch
     * for any already-indexed SMB movies or series that are missing artwork or overviews—
     * without requiring the SMB NAS to be rescanned.
     */
    suspend fun backfillMissingMetadata(
        db: SmbCatalogDatabase,
        onProgress: (SmbScrapeProgress) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        val allItems = db.getAllMediaItems()
        val missingMovies = allItems.filter {
            it.mediaType == "Movie" && (it.posterUrl.isNullOrBlank() || it.overview.isNullOrBlank())
        }
        val missingSeriesGroups = allItems
            .filter { it.mediaType == "Episode" && !it.seriesKey.isNullOrBlank() }
            .groupBy { it.seriesKey!! }
            .filter { (_, eps) ->
                eps.any { it.posterUrl.isNullOrBlank() || it.overview.isNullOrBlank() }
            }

        val totalUnits = missingMovies.size + missingSeriesGroups.size
        if (totalUnits == 0) return@withContext 0

        var processed = 0
        var updatedCount = 0

        try {
            // 1. Backfill movies missing posters/overviews
            for (movie in missingMovies) {
                processed++
                onProgress(
                    SmbScrapeProgress(
                        isRunning = true,
                        scannedCount = processed,
                        totalCount = totalUnits,
                        currentLabel = movie.title
                    )
                )

                val meta = try {
                    OpenMetadataClient.resolveMovie(movie.title, movie.year)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                } ?: continue
                val updated = movie.copy(
                    title = meta.title.ifBlank { movie.title },
                    year = movie.year ?: meta.year,
                    overview = movie.overview?.takeIf { it.isNotBlank() } ?: meta.overview,
                    rating = movie.rating ?: meta.rating,
                    genres = movie.genres.ifEmpty { meta.genres },
                    cast = movie.cast.ifEmpty { meta.cast },
                    posterUrl = movie.posterUrl?.takeIf { it.isNotBlank() } ?: meta.posterUrl,
                    backdropUrl = movie.backdropUrl?.takeIf { it.isNotBlank() } ?: meta.backdropUrl ?: meta.posterUrl,
                    logoUrl = movie.logoUrl?.takeIf { it.isNotBlank() } ?: meta.logoUrl,
                    matchSource = "OPEN_META",
                    updatedMs = System.currentTimeMillis()
                )
                db.replaceMetadata(updated)
                updatedCount++
            }

            // 2. Backfill series groups missing posters/overviews (1 network lookup per show)
            for ((seriesKey, episodes) in missingSeriesGroups) {
                processed++
                val rep = episodes.first()
                val queryTitle = rep.seriesTitle ?: rep.title
                onProgress(
                    SmbScrapeProgress(
                        isRunning = true,
                        scannedCount = processed,
                        totalCount = totalUnits,
                        currentLabel = queryTitle
                    )
                )

                val meta = try {
                    OpenMetadataClient.resolveSeries(queryTitle, rep.year)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                } ?: continue
                val resolvedShowTitle = meta.title.ifBlank { queryTitle }
                val newSeriesKey = "smb_series:${resolvedShowTitle.lowercase().trim()}"

                for (ep in episodes) {
                    val sNum = ep.seasonNumber ?: 1
                    val eNum = ep.episodeNumber ?: 1
                    val epMeta = meta.episodes.firstOrNull {
                        it.season == sNum && it.episode == eNum
                    } ?: meta.episodes.firstOrNull { it.episode == eNum }

                    val updatedEp = ep.copy(
                        seriesKey = if (seriesKey.isNotBlank()) newSeriesKey else ep.seriesKey,
                        seriesTitle = resolvedShowTitle,
                        title = epMeta?.title?.takeIf { it.isNotBlank() } ?: ep.title,
                        year = ep.year ?: meta.year,
                        overview = ep.overview?.takeIf { it.isNotBlank() } ?: epMeta?.overview ?: meta.overview,
                        rating = ep.rating ?: meta.rating,
                        genres = ep.genres.ifEmpty { meta.genres },
                        cast = ep.cast.ifEmpty { meta.cast },
                        posterUrl = ep.posterUrl?.takeIf { it.isNotBlank() } ?: meta.posterUrl,
                        backdropUrl = ep.backdropUrl?.takeIf { it.isNotBlank() }
                            ?: epMeta?.stillUrl
                            ?: meta.backdropUrl
                            ?: meta.posterUrl,
                        logoUrl = ep.logoUrl?.takeIf { it.isNotBlank() } ?: meta.logoUrl,
                        matchSource = "OPEN_META",
                        updatedMs = System.currentTimeMillis()
                    )
                    db.replaceMetadata(updatedEp)
                    updatedCount++
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Keep partial backfill progress if network/database throws mid-pass
        } finally {
            onProgress(SmbScrapeProgress(isRunning = false))
        }

        updatedCount
    }

    /**
     * Re-matches a single SMB Movie or all episodes of an SMB Series to a user-chosen
     * key-free search result ("Fix Match").
     */
    suspend fun applyManualMatch(
        candidate: MetadataSearchCandidate,
        isTv: Boolean,
        targetRecord: SmbMediaRecord?,
        targetSeriesKey: String?,
        db: SmbCatalogDatabase
    ) = withContext(Dispatchers.IO) {
        val detail = OpenMetadataClient.fetchCandidateDetail(candidate)
        if (!isTv && targetRecord != null) {
            val updated = targetRecord.copy(
                title = detail.title.ifBlank { candidate.title },
                year = detail.year ?: candidate.year ?: targetRecord.year,
                overview = detail.overview ?: candidate.overview,
                rating = detail.rating ?: candidate.rating,
                genres = detail.genres,
                cast = detail.cast,
                posterUrl = detail.posterUrl ?: candidate.posterUrl,
                backdropUrl = detail.backdropUrl ?: candidate.backdropUrl ?: detail.posterUrl ?: candidate.posterUrl,
                logoUrl = detail.logoUrl,
                matchSource = "OPEN_META",
                updatedMs = System.currentTimeMillis()
            )
            db.replaceMetadata(updated)
        } else if (isTv && targetSeriesKey != null) {
            val newSeriesTitle = detail.title.ifBlank { candidate.title }
            val newSeriesKey = "smb_series:${newSeriesTitle.lowercase().trim()}"
            val episodes = db.getAllMediaItems().filter { it.seriesKey == targetSeriesKey }
            for (ep in episodes) {
                val sNum = ep.seasonNumber ?: 1
                val eNum = ep.episodeNumber ?: 1
                val epMeta = detail.episodes.firstOrNull {
                    it.season == sNum && it.episode == eNum
                } ?: detail.episodes.firstOrNull { it.episode == eNum }

                db.replaceMetadata(
                    ep.copy(
                        seriesKey = newSeriesKey,
                        seriesTitle = newSeriesTitle,
                        title = epMeta?.title?.takeIf { it.isNotBlank() } ?: ep.title,
                        year = detail.year ?: candidate.year ?: ep.year,
                        overview = epMeta?.overview ?: detail.overview ?: candidate.overview,
                        rating = detail.rating ?: candidate.rating,
                        genres = detail.genres,
                        cast = detail.cast,
                        posterUrl = detail.posterUrl ?: candidate.posterUrl,
                        backdropUrl = epMeta?.stillUrl ?: detail.backdropUrl ?: candidate.backdropUrl ?: detail.posterUrl,
                        logoUrl = detail.logoUrl,
                        matchSource = "OPEN_META",
                        updatedMs = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    private fun collectVideosRecursive(
        diskShare: DiskShare,
        currentPath: String,
        depth: Int,
        out: MutableList<Pair<SmbRemoteEntry, List<SmbRemoteEntry>>>
    ) {
        if (depth > 4) return
        val entries = try {
            SmbClientManager.listDirectoryOnShare(diskShare, currentPath)
        } catch (_: Throwable) {
            return
        }
        val videos = entries.filter { entry ->
            entry.isVideo &&
                entry.sizeBytes > 15L * 1024L * 1024L &&
                !entry.name.lowercase().contains("sample")
        }
        videos.forEach { video -> out.add(video to entries) }

        entries.filter { it.isDirectory }.forEach { dir ->
            val lower = dir.name.lowercase()
            if (lower !in setOf("subs", "subtitles", "extras", "featurettes", "sample", ".trash", "\$recycle.bin", "system volume information")) {
                collectVideosRecursive(diskShare, dir.relativePath, depth + 1, out)
            }
        }
    }

    private fun cacheLocalArtwork(
        diskShare: DiskShare,
        shareId: String,
        siblings: List<SmbRemoteEntry>,
        artDir: File,
        preferredNames: List<String>
    ): String? {
        val images = siblings.filter { it.isImage }
        if (images.isEmpty()) return null
        val match = preferredNames.firstNotNullOfOrNull { target ->
            images.firstOrNull { it.name.substringBeforeLast('.').lowercase() == target }
        } ?: return null

        val localFile = File(artDir, "${shareId.take(8)}_${match.relativePath.hashCode()}.${match.extension}")
        if (localFile.exists() && localFile.length() > 0L) {
            return localFile.toURI().toString()
        }
        return runCatching {
            val bytes = SmbClientManager.readSmallFileOnShare(diskShare, match.relativePath, maxBytes = 4 * 1024 * 1024)
                ?: return@runCatching null
            localFile.writeBytes(bytes)
            localFile.toURI().toString()
        }.getOrNull()
    }
}
