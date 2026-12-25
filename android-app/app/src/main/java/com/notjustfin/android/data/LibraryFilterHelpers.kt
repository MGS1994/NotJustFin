package com.notjustfin.android.data

import com.notjustfin.android.smb.SmbMediaRecord

/**
 * Smart quick-filter pills for Movies & Series browse screens.
 */
enum class LibraryQuickFilter(val label: String) {
    ALL("All"),
    UHD_HDR("4K / HDR"),
    UNWATCHED("Unwatched"),
    DOWNLOADED("Downloaded")
}

object LibraryFilterEngine {

    fun isUhdOrHdr(item: UnifiedMediaItem): Boolean {
        val res = item.resolutionLabel.orEmpty()
        val hdr = item.hdrLabel.orEmpty()
        if (res.contains("4K", ignoreCase = true) || res.contains("2160", ignoreCase = true)) return true
        if (hdr.isNotBlank() && !hdr.equals("SDR", ignoreCase = true)) return true
        if (item.smbEpisodes.any { ep ->
                ep.resolutionLabel.orEmpty().contains("4K", ignoreCase = true) ||
                    ep.resolutionLabel.orEmpty().contains("2160", ignoreCase = true) ||
                    (!ep.hdrLabel.isNullOrBlank() && !ep.hdrLabel.equals("SDR", ignoreCase = true))
            }
        ) return true
        return false
    }

    fun matchesQuickFilter(
        item: UnifiedMediaItem,
        filter: LibraryQuickFilter,
        downloadedIds: Set<String>
    ): Boolean = when (filter) {
        LibraryQuickFilter.ALL -> true
        LibraryQuickFilter.UHD_HDR -> isUhdOrHdr(item)
        LibraryQuickFilter.UNWATCHED -> !item.isPlayed && (item.unplayedItemCount == null || item.unplayedItemCount > 0)
        LibraryQuickFilter.DOWNLOADED -> {
            item.origin == MediaOrigin.OFFLINE ||
                !item.localFilePath.isNullOrBlank() ||
                item.id in downloadedIds ||
                item.smbEpisodes.any { it.id in downloadedIds }
        }
    }

    fun filterItems(
        items: List<UnifiedMediaItem>,
        filter: LibraryQuickFilter,
        downloadedIds: Set<String>
    ): List<UnifiedMediaItem> {
        if (filter == LibraryQuickFilter.ALL) return items
        return items.filter { matchesQuickFilter(it, filter, downloadedIds) }
    }
}

/**
 * Local similarity scorer for SMB Movies & Series ("More Like This").
 */
object SimilarMediaScorer {

    fun findSimilar(
        target: UnifiedMediaItem,
        candidates: List<UnifiedMediaItem>,
        limit: Int = 12
    ): List<UnifiedMediaItem> {
        val targetGenres = target.genres.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val targetCast = target.cast.map { it.name.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val targetYear = target.productionYear

        return candidates
            .asSequence()
            .filter { it.id != target.id && it.type.equals(target.type, ignoreCase = true) }
            .map { candidate ->
                var score = 0
                val candGenres = candidate.genres.map { it.trim().lowercase() }.toSet()
                val genreOverlap = targetGenres.intersect(candGenres).size
                score += genreOverlap * 12

                val candCast = candidate.cast.map { it.name.trim().lowercase() }.toSet()
                val castOverlap = targetCast.intersect(candCast).size
                score += castOverlap * 18

                val candYear = candidate.productionYear
                if (targetYear != null && candYear != null) {
                    val diff = kotlin.math.abs(targetYear - candYear)
                    score += when {
                        diff <= 2 -> 6
                        diff <= 6 -> 3
                        diff <= 12 -> 1
                        else -> 0
                    }
                }
                if ((candidate.communityRating ?: 0f) >= 7.0f) {
                    score += 2
                }
                candidate to score
            }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<UnifiedMediaItem, Int>> { it.second }.thenByDescending { it.first.communityRating ?: 0f })
            .take(limit)
            .map { it.first }
            .toList()
    }
}

/**
 * Pure diff helper for pruning stale/deleted SMB files from an indexed folder prefix.
 */
object SmbPruneDiff {

    fun normalizePath(raw: String): String =
        raw.trim().replace('/', '\\').trim('\\').lowercase()

    fun isUnderFolder(relativePath: String, folderPath: String): Boolean {
        val normFile = normalizePath(relativePath)
        val normFolder = normalizePath(folderPath)
        if (normFolder.isBlank()) return true
        return normFile == normFolder || normFile.startsWith("$normFolder\\")
    }

    fun findStaleRecordIds(
        existingRecords: List<SmbMediaRecord>,
        shareId: String,
        folderPath: String,
        discoveredRelativePaths: Set<String>
    ): List<String> {
        val normalizedDiscovered = discoveredRelativePaths.map { normalizePath(it) }.toSet()
        return existingRecords
            .filter { rec ->
                rec.shareId == shareId &&
                    isUnderFolder(rec.relativePath, folderPath) &&
                    normalizePath(rec.relativePath) !in normalizedDiscovered
            }
            .map { it.id }
    }
}
