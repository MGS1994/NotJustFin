package com.notjustfin.android.smb

import android.util.Xml
import com.notjustfin.android.data.PersonInfo
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream

data class ParsedTechSpecs(
    val resolution: String? = null,
    val hdrFormat: String? = null,
    val audioFormat: String? = null
)

data class ParsedFilenameInfo(
    val cleanTitle: String,
    val year: Int?,
    val isEpisode: Boolean,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val resolution: String?,
    val hdrFormat: String? = null,
    val audioFormat: String? = null
)

data class ParsedNfoMetadata(
    val title: String? = null,
    val seriesTitle: String? = null,
    val year: Int? = null,
    val overview: String? = null,
    val rating: Float? = null,
    val genres: List<String> = emptyList(),
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val tmdbId: Int? = null,
    val cast: List<PersonInfo> = emptyList()
)

object MediaFilenameParser {

    private val TV_REGEX_S_E = Regex("""(?i)(?:^|[\s._\-\[\(])S(\d{1,2})[\s._-]*E(\d{1,3})(?:$|[\s._\-\]\)])""")
    private val TV_REGEX_X = Regex("""(?i)(?:^|[\s._\-\[\(])(\d{1,2})x(\d{2,3})(?:$|[\s._\-\]\)])""")
    private val YEAR_REGEX = Regex("""(?<!\d)(19\d{2}|20\d{2})(?!\d)""")
    private val JUNK_TOKENS = Regex(
        """(?i)(?:^|[\s._\-\[\(])(2160p|1080p|1080i|720p|480p|4k|uhd|fhd|hdr|hdr10|hdr10\+|dovi|dv|dolby|vision|remux|bluray|blu-ray|bdrip|brrip|webrip|web-dl|webdl|hdtv|dvdrip|x264|x265|h264|h265|hevc|av1|vp9|10bit|aac|ac3|eac3|ddp|dd\+|dts|truehd|atmos|flac|5\.1|7\.1|2\.0|repack|proper|extended|unrated|directors|cut|yify|rarbg|amzn|nf|dsnp)(?:$|[\s._\-\]\)]).*$"""
    )

    /**
     * Extracts Resolution (4K / 1080p / 720p), Dynamic Range (Dolby Vision / HDR10+ / HDR10 / HLG),
     * and Audio Format (Dolby Atmos / TrueHD / Dolby Digital+ / Dolby Digital / DTS:X / DTS-HD MA / DTS / FLAC / AAC)
     * cleanly even when separated by underscores, dots, hyphens, or parent folder names.
     */
    fun parseTechSpecs(fileName: String, pathOrFolder: String = ""): ParsedTechSpecs {
        val raw = "$fileName $pathOrFolder"
        val normalized = raw
            .replace('_', ' ')
            .replace('.', ' ')
            .replace('[', ' ')
            .replace(']', ' ')
            .replace('(', ' ')
            .replace(')', ' ')
            .replace('\\', ' ')
            .replace('/', ' ')
            .uppercase()

        val resolution = when {
            Regex("""\b(2160P|3840X2160|4K|UHD)\b""").containsMatchIn(normalized) -> "4K"
            Regex("""\b(1080P|1080I|1920X1080|FHD)\b""").containsMatchIn(normalized) -> "1080p"
            Regex("""\b(720P|1280X720)\b""").containsMatchIn(normalized) -> "720p"
            Regex("""\b(480P|576P|SD)\b""").containsMatchIn(normalized) -> "480p"
            else -> null
        }

        val hdrFormat = when {
            Regex("""\b(DOLBY\s*VISION|DOVI|DV)\b""").containsMatchIn(normalized) -> "Dolby Vision"
            Regex("""\b(HDR10\+|HDR10PLUS|HDR10\s*PLUS)\b""").containsMatchIn(normalized) -> "HDR10+"
            Regex("""\bHDR10\b""").containsMatchIn(normalized) -> "HDR10"
            Regex("""\bHLG\b""").containsMatchIn(normalized) -> "HLG"
            Regex("""\bHDR\b""").containsMatchIn(normalized) -> "HDR"
            else -> null
        }

        val has71 = Regex("""\b7[\s.]?1\b""").containsMatchIn(normalized)
        val has51 = Regex("""\b5[\s.]?1\b""").containsMatchIn(normalized)
        val chSuffix = when {
            has71 -> " 7.1"
            has51 -> " 5.1"
            else -> ""
        }

        val audioFormat = when {
            Regex("""\bATMOS\b""").containsMatchIn(normalized) -> "Dolby Atmos"
            Regex("""\bTRUEHD\b""").containsMatchIn(normalized) -> "TrueHD$chSuffix"
            Regex("""\b(DDP\d*|DD\+|E-?AC-?3|EAC3|DOLBY\s*DIGITAL\s*PLUS)\b""").containsMatchIn(normalized) ->
                "Dolby Digital+$chSuffix"
            Regex("""\b(AC-?3|AC3|DD5|DD2|DOLBY\s*DIGITAL)\b""").containsMatchIn(normalized) ->
                "Dolby Digital$chSuffix"
            Regex("""\b(DTS[\s:-]?X|DTSX)\b""").containsMatchIn(normalized) -> "DTS:X"
            Regex("""\b(DTS-?HD[\s-]?MA|DTS-?HD)\b""").containsMatchIn(normalized) -> "DTS-HD MA"
            Regex("""\bDTS\b""").containsMatchIn(normalized) -> "DTS$chSuffix"
            Regex("""\bFLAC\b""").containsMatchIn(normalized) -> "FLAC$chSuffix"
            Regex("""\bOPUS\b""").containsMatchIn(normalized) -> "Opus$chSuffix"
            Regex("""\bAAC\b""").containsMatchIn(normalized) -> "AAC$chSuffix"
            else -> null
        }

        return ParsedTechSpecs(
            resolution = resolution,
            hdrFormat = hdrFormat,
            audioFormat = audioFormat
        )
    }

    fun parse(fileName: String, parentFolderName: String = "", hintKind: String = "AUTO"): ParsedFilenameInfo {
        val stem = fileName.substringBeforeLast('.')
        val specs = parseTechSpecs(stem, parentFolderName)

        // Check TV episode patterns (S01E02 or 1x02)
        val seMatch = TV_REGEX_S_E.find(stem) ?: TV_REGEX_X.find(stem)
        if (seMatch != null || hintKind == "TV") {
            val season = seMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
            val episode = seMatch?.groupValues?.getOrNull(2)?.toIntOrNull()
            val rawShow = if (seMatch != null) {
                stem.substring(0, seMatch.range.first)
            } else {
                parentFolderName.ifBlank { stem }
            }
            var cleanedShow = cleanupTitle(rawShow)
            if (cleanedShow.isBlank() && parentFolderName.isNotBlank()) {
                cleanedShow = cleanupTitle(
                    parentFolderName.replace(Regex("""(?i)\bseason\s*\d+\b"""), "")
                )
            }
            val year = YEAR_REGEX.find(cleanedShow)?.value?.toIntOrNull()
                ?: YEAR_REGEX.find(parentFolderName)?.value?.toIntOrNull()
            cleanedShow = cleanedShow.replace(YEAR_REGEX, "").trim(' ', '-', '(', ')', '[', ']')
            return ParsedFilenameInfo(
                cleanTitle = cleanedShow.ifBlank { cleanupTitle(stem) },
                year = year,
                isEpisode = true,
                seasonNumber = season ?: 1,
                episodeNumber = episode ?: 1,
                resolution = specs.resolution,
                hdrFormat = specs.hdrFormat,
                audioFormat = specs.audioFormat
            )
        }

        // Movie parsing: check filename first, fall back to parent folder if filename is generic
        val candidateSource = if (stem.lowercase() in setOf("movie", "film", "video", "main") && parentFolderName.isNotBlank()) {
            parentFolderName
        } else {
            stem
        }
        val yearMatch = YEAR_REGEX.findAll(candidateSource).lastOrNull()
        val year = yearMatch?.value?.toIntOrNull() ?: YEAR_REGEX.find(parentFolderName)?.value?.toIntOrNull()
        val beforeYear = if (yearMatch != null && yearMatch.range.first > 1) {
            candidateSource.substring(0, yearMatch.range.first)
        } else {
            candidateSource
        }
        val cleanMovieTitle = cleanupTitle(beforeYear).ifBlank { cleanupTitle(candidateSource) }

        return ParsedFilenameInfo(
            cleanTitle = cleanMovieTitle.ifBlank { stem },
            year = year,
            isEpisode = false,
            seasonNumber = null,
            episodeNumber = null,
            resolution = specs.resolution,
            hdrFormat = specs.hdrFormat,
            audioFormat = specs.audioFormat
        )
    }

    private fun cleanupTitle(raw: String): String {
        return raw
            .replace(Regex("""\[[^\]]*]"""), " ")
            .replace(JUNK_TOKENS, " ")
            .replace('.', ' ')
            .replace('_', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', '(', ')', '[', ']')
    }

    /**
     * XXE-safe Kodi/Nova .nfo XML parser using Android XmlPullParser.
     */
    fun parseNfoXml(bytes: ByteArray): ParsedNfoMetadata? {
        return runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

            var title: String? = null
            var showTitle: String? = null
            var year: Int? = null
            var plot: String? = null
            var rating: Float? = null
            var season: Int? = null
            var episode: Int? = null
            var tmdbId: Int? = null
            val genres = mutableListOf<String>()
            val cast = mutableListOf<PersonInfo>()

            var inActor = false
            var actorName: String? = null
            var actorRole: String? = null
            var currentTag = ""

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        currentTag = parser.name?.lowercase() ?: ""
                        if (currentTag == "actor") {
                            inActor = true
                            actorName = null
                            actorRole = null
                        }
                    }

                    XmlPullParser.TEXT -> {
                        val text = parser.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            if (inActor) {
                                when (currentTag) {
                                    "name" -> actorName = text
                                    "role" -> actorRole = text
                                }
                            } else {
                                when (currentTag) {
                                    "title" -> if (title == null) title = text
                                    "showtitle" -> if (showTitle == null) showTitle = text
                                    "year" -> if (year == null) year = text.toIntOrNull()
                                    "plot", "outline" -> if (plot == null) plot = text
                                    "rating", "value" -> if (rating == null) rating = text.toFloatOrNull()
                                    "genre" -> if (genres.size < 5) genres.add(text)
                                    "season" -> if (season == null) season = text.toIntOrNull()
                                    "episode" -> if (episode == null) episode = text.toIntOrNull()
                                    "tmdbid" -> if (tmdbId == null) tmdbId = text.toIntOrNull()
                                }
                            }
                        }
                    }

                    XmlPullParser.END_TAG -> {
                        val endTag = parser.name?.lowercase() ?: ""
                        if (endTag == "actor") {
                            if (!actorName.isNullOrBlank() && cast.size < 8) {
                                cast.add(PersonInfo(name = actorName!!, role = actorRole, type = "Actor"))
                            }
                            inActor = false
                        }
                        currentTag = ""
                    }
                }
                eventType = parser.next()
            }

            if (title == null && plot == null && tmdbId == null) null
            else ParsedNfoMetadata(
                title = title,
                seriesTitle = showTitle,
                year = year,
                overview = plot,
                rating = rating,
                genres = genres,
                seasonNumber = season,
                episodeNumber = episode,
                tmdbId = tmdbId,
                cast = cast
            )
        }.getOrNull()
    }
}
