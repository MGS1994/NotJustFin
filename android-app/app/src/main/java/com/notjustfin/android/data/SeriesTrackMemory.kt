package com.notjustfin.android.data

/**
 * Per-series remembered audio and subtitle language selection.
 * Values follow the same language keys as [PlaybackPreferences] (e.g. "eng", "jpn", "off").
 */
data class SeriesTrackPreference(
    val audioLanguage: String? = null,
    val audioTitleHint: String? = null,
    val subtitleLanguage: String? = null,
    val subtitleTitleHint: String? = null,
    val updatedMs: Long = System.currentTimeMillis()
)

data class TrackMatchCandidate(
    val index: Int,
    val language: String? = null,
    val title: String? = null
)

object SeriesTrackMemoryResolver {

    private fun canonicalLanguage(raw: String?): String? {
        val norm = raw?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_')
        if (norm.isNullOrBlank() || norm == "auto" || norm == "off" || norm == "und") return null
        return when (norm) {
            "eng", "en" -> "en"
            "jpn", "ja" -> "ja"
            "hin", "hi" -> "hi"
            "spa", "es" -> "es"
            "fra", "fre", "fr" -> "fr"
            "deu", "ger", "de" -> "de"
            "kor", "ko" -> "ko"
            "ita", "it" -> "it"
            "por", "pt" -> "pt"
            "rus", "ru" -> "ru"
            "zho", "chi", "zh" -> "zh"
            "ara", "ar" -> "ar"
            else -> norm
        }
    }

    fun languagesMatch(a: String?, b: String?): Boolean {
        val ca = canonicalLanguage(a) ?: return false
        val cb = canonicalLanguage(b) ?: return false
        return ca == cb
    }

    private fun normalizeTitle(raw: String?): String? =
        raw?.trim()?.lowercase()?.replace(Regex("\\s+"), " ")?.takeIf { it.isNotBlank() }

    /**
     * Disambiguates between multiple tracks sharing the same language (e.g. "Signs & Songs" vs "Full Subtitles")
     * or unlabeled (`und`) tracks by matching saved title hints before falling back to language alone.
     */
    fun findBestMatchingTrack(
        candidates: List<TrackMatchCandidate>,
        preferredLanguage: String?,
        titleHint: String?
    ): TrackMatchCandidate? {
        if (candidates.isEmpty()) return null
        val prefLang = preferredLanguage?.trim()?.lowercase()
        if (prefLang == "off") return null

        val normHint = normalizeTitle(titleHint)
        val hasUsableLang = canonicalLanguage(prefLang) != null

        // 1. Exact/fuzzy title match within matching language
        if (hasUsableLang && normHint != null) {
            candidates.firstOrNull {
                languagesMatch(it.language, prefLang) && normalizeTitle(it.title) == normHint
            }?.let { return it }

            candidates.firstOrNull {
                val candTitle = normalizeTitle(it.title) ?: return@firstOrNull false
                languagesMatch(it.language, prefLang) && (candTitle.contains(normHint) || normHint.contains(candTitle))
            }?.let { return it }
        }

        // 2. Title hint fallback across `und` or mixed-tag tracks
        if (normHint != null) {
            candidates.firstOrNull { normalizeTitle(it.title) == normHint }?.let { return it }
            candidates.firstOrNull {
                val candTitle = normalizeTitle(it.title) ?: return@firstOrNull false
                candTitle.contains(normHint) || normHint.contains(candTitle)
            }?.let { return it }
        }

        // 3. Language-only fallback
        if (hasUsableLang) {
            return candidates.firstOrNull { languagesMatch(it.language, prefLang) }
        }
        return null
    }

    fun seriesKeyFor(item: UnifiedMediaItem, hydratedJfItem: JellyfinItem? = null): String? {
        val isEpisode = item.type.equals("Episode", ignoreCase = true) ||
            !item.smbSeriesKey.isNullOrBlank() ||
            !item.seriesId.isNullOrBlank() ||
            !(hydratedJfItem ?: item.jellyfinItem)?.seriesId.isNullOrBlank()
        if (!isEpisode) return null

        val jfSeriesId = (hydratedJfItem ?: item.jellyfinItem)?.seriesId?.takeIf { it.isNotBlank() }
            ?: item.seriesId?.takeIf { it.isNotBlank() }
        if (!jfSeriesId.isNullOrBlank()) return "jf:$jfSeriesId"

        val smbKey = item.smbSeriesKey?.takeIf { it.isNotBlank() }
        if (!smbKey.isNullOrBlank()) return "smb:$smbKey"

        val nameKey = item.seriesName?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        return nameKey?.let { "name:$it" }
    }

    fun effectiveAudioLanguage(
        globalPreferred: String,
        seriesPref: SeriesTrackPreference?
    ): String {
        val override = seriesPref?.audioLanguage?.trim()?.takeIf { it.isNotBlank() }
        return override ?: globalPreferred
    }

    fun effectiveSubtitleLanguage(
        globalPreferred: String,
        seriesPref: SeriesTrackPreference?
    ): String {
        val override = seriesPref?.subtitleLanguage?.trim()?.takeIf { it.isNotBlank() }
        return override ?: globalPreferred
    }
}
