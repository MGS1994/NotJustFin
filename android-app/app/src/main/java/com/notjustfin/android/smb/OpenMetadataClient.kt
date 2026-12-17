package com.notjustfin.android.smb

import com.notjustfin.android.data.PersonInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class MetadataSearchCandidate(
    val id: String,
    val source: String, // "CINEMETA", "TVMAZE", "IMDB"
    val title: String,
    val year: Int? = null,
    val overview: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val rating: Float? = null,
    val isTv: Boolean = false
)

data class ResolvedEpisodeMetadata(
    val season: Int,
    val episode: Int,
    val title: String?,
    val overview: String?,
    val stillUrl: String?
)

data class ResolvedMediaMetadata(
    val id: String,
    val source: String,
    val title: String,
    val year: Int? = null,
    val overview: String? = null,
    val rating: Float? = null,
    val genres: List<String> = emptyList(),
    val cast: List<PersonInfo> = emptyList(),
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val logoUrl: String? = null,
    val episodes: List<ResolvedEpisodeMetadata> = emptyList()
)

/**
 * Zero-API-key multi-source online metadata & artwork scraper for SMB libraries.
 *
 * Cascades across open public catalogs with no sign-up or key required:
 * 1. Cinemeta (movies, regional cinema, TV, anime — posters, backdrops, cast, ratings, episode stills)
 * 2. TVMaze (TV & brand-new anime series — posters, genres, synopses, full episode guides)
 * 3. IMDb Public Suggest (tt* filtered — catches brand-new regional/anime titles & resolves IMDb IDs)
 * 4. Wikipedia REST Summary (fallback for missing plot overviews & posters on brand-new releases)
 */
object OpenMetadataClient {

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")

    suspend fun resolveMovie(query: String, year: Int? = null): ResolvedMediaMetadata? =
        withContext(Dispatchers.IO) {
            val cleanQuery = query.trim()
            if (cleanQuery.isBlank()) return@withContext null

            var resolved: ResolvedMediaMetadata? = null

            // 1. Primary: Cinemeta movie search -> full meta
            val cinemetaHits = searchCinemeta(cleanQuery, isTv = false)
            val bestCinemeta = pickBestCandidate(cinemetaHits, cleanQuery, year)
            if (bestCinemeta != null) {
                resolved = fetchCinemetaMeta(bestCinemeta.id, isTv = false) ?: candidateToResolved(bestCinemeta)
            }

            // 2. If Cinemeta missed or lacked poster, try IMDb Suggest -> Cinemeta by ttId
            if (resolved == null || resolved.posterUrl.isNullOrBlank()) {
                val imdbHits = searchImdbSuggest(cleanQuery, isTv = false)
                val bestImdb = pickBestCandidate(imdbHits, cleanQuery, year)
                if (bestImdb != null) {
                    val byId = fetchCinemetaMeta(bestImdb.id, isTv = false)
                    resolved = mergeMetadata(resolved, byId ?: candidateToResolved(bestImdb))
                }
            }

            // 3. If overview or poster is still missing, enrich from Wikipedia REST Summary
            if (resolved == null || resolved.overview.isNullOrBlank() || resolved.posterUrl.isNullOrBlank()) {
                val wiki = fetchWikipediaSummary(cleanQuery, isTv = false, year = year)
                if (wiki != null) {
                    resolved = mergeMetadata(resolved, wiki)
                }
            }

            resolved
        }

    suspend fun resolveSeries(query: String, year: Int? = null): ResolvedMediaMetadata? =
        withContext(Dispatchers.IO) {
            val cleanQuery = query.trim()
            if (cleanQuery.isBlank()) return@withContext null

            var resolved: ResolvedMediaMetadata? = null

            // 1. Primary: Cinemeta series search -> full meta + episode guide
            val cinemetaHits = searchCinemeta(cleanQuery, isTv = true)
            val bestCinemeta = pickBestCandidate(cinemetaHits, cleanQuery, year)
            if (bestCinemeta != null) {
                resolved = fetchCinemetaMeta(bestCinemeta.id, isTv = true) ?: candidateToResolved(bestCinemeta)
            }

            // 2. Secondary TV/Anime specialist: TVMaze (fills new anime/TV shows & episode details)
            if (resolved == null || resolved.posterUrl.isNullOrBlank() || resolved.overview.isNullOrBlank() || resolved.episodes.isEmpty()) {
                val tvMazeHits = searchTvMaze(cleanQuery)
                val bestTvMaze = pickBestCandidate(tvMazeHits, cleanQuery, year)
                if (bestTvMaze != null) {
                    val tvMeta = fetchTvMazeMeta(bestTvMaze.id) ?: candidateToResolved(bestTvMaze)
                    resolved = mergeMetadata(resolved, tvMeta)
                }
            }

            // 3. Tertiary: IMDb Suggest -> Cinemeta by ttId
            if (resolved == null || resolved.posterUrl.isNullOrBlank()) {
                val imdbHits = searchImdbSuggest(cleanQuery, isTv = true)
                val bestImdb = pickBestCandidate(imdbHits, cleanQuery, year)
                if (bestImdb != null) {
                    val byId = fetchCinemetaMeta(bestImdb.id, isTv = true)
                    resolved = mergeMetadata(resolved, byId ?: candidateToResolved(bestImdb))
                }
            }

            // 4. Wikipedia plot/poster fallback if still incomplete
            if (resolved == null || resolved.overview.isNullOrBlank() || resolved.posterUrl.isNullOrBlank()) {
                val wiki = fetchWikipediaSummary(cleanQuery, isTv = true, year = year)
                if (wiki != null) {
                    resolved = mergeMetadata(resolved, wiki)
                }
            }

            resolved
        }

    /**
     * Key-free multi-source search powering the manual "Fix Match" dialog.
     */
    suspend fun searchCandidates(
        query: String,
        isTv: Boolean
    ): List<MetadataSearchCandidate> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext emptyList()

        val combined = mutableListOf<MetadataSearchCandidate>()
        combined.addAll(searchCinemeta(clean, isTv))
        if (isTv) {
            combined.addAll(searchTvMaze(clean))
        }
        combined.addAll(searchImdbSuggest(clean, isTv))

        val seenKeys = mutableSetOf<String>()
        combined.filter { item ->
            val key = if (item.id.startsWith("tt")) {
                item.id
            } else {
                "${normalizeTitle(item.title)}_${item.year ?: 0}"
            }
            seenKeys.add(key)
        }.take(12)
    }

    /**
     * Resolves full details (poster, backdrop, overview, cast, genres, episodes) for a user-picked Fix Match candidate.
     */
    suspend fun fetchCandidateDetail(candidate: MetadataSearchCandidate): ResolvedMediaMetadata =
        withContext(Dispatchers.IO) {
            var resolved: ResolvedMediaMetadata? = when (candidate.source) {
                "CINEMETA" -> fetchCinemetaMeta(candidate.id, candidate.isTv)
                "TVMAZE" -> fetchTvMazeMeta(candidate.id)
                "IMDB" -> fetchCinemetaMeta(candidate.id, candidate.isTv)
                else -> null
            }

            resolved = mergeMetadata(resolved, candidateToResolved(candidate))

            // If TVMaze candidate has no backdrop or Cinemeta lacks overview, enrich via Wikipedia
            if (resolved != null && (resolved.overview.isNullOrBlank() || resolved.posterUrl.isNullOrBlank())) {
                val wiki = fetchWikipediaSummary(resolved.title, candidate.isTv, resolved.year)
                if (wiki != null) {
                    resolved = mergeMetadata(resolved, wiki)
                }
            }

            resolved ?: candidateToResolved(candidate)
        }

    // --- Cinemeta (Stremio Public Catalog API — Zero API Key) ---

    private fun searchCinemeta(query: String, isTv: Boolean): List<MetadataSearchCandidate> {
        val type = if (isTv) "series" else "movie"
        val encoded = urlEncode(query)
        val body = getJson("https://v3-cinemeta.strem.io/catalog/$type/top/search=$encoded.json")
            ?: return emptyList()
        val metas = body.optJSONArray("metas") ?: return emptyList()
        val results = mutableListOf<MetadataSearchCandidate>()
        for (i in 0 until minOf(metas.length(), 8)) {
            val obj = metas.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim()
            val name = obj.optString("name").trim()
            if (id.isBlank() || name.isBlank()) continue
            val year = parseYear(obj.optString("releaseInfo").ifBlank { obj.optString("year") })
            results.add(
                MetadataSearchCandidate(
                    id = id,
                    source = "CINEMETA",
                    title = name,
                    year = year,
                    overview = obj.optString("description").takeIf { it.isNotBlank() },
                    posterUrl = obj.optString("poster").takeIf { it.startsWith("http") },
                    backdropUrl = obj.optString("background").takeIf { it.startsWith("http") },
                    rating = obj.optString("imdbRating").toFloatOrNull(),
                    isTv = isTv
                )
            )
        }
        return results
    }

    private fun fetchCinemetaMeta(imdbId: String, isTv: Boolean): ResolvedMediaMetadata? {
        if (imdbId.isBlank()) return null
        val type = if (isTv) "series" else "movie"
        val root = getJson("https://v3-cinemeta.strem.io/meta/$type/${urlEncode(imdbId)}.json")
            ?: return null
        val meta = root.optJSONObject("meta") ?: return null
        val name = meta.optString("name").trim()
        if (name.isBlank()) return null

        val genres = mutableListOf<String>()
        val genresArr = meta.optJSONArray("genres") ?: meta.optJSONArray("genre")
        if (genresArr != null) {
            for (i in 0 until minOf(genresArr.length(), 5)) {
                val g = genresArr.optString(i).trim()
                if (g.isNotBlank()) genres.add(g)
            }
        }

        val cast = mutableListOf<PersonInfo>()
        val castArr = meta.optJSONArray("cast")
        if (castArr != null) {
            for (i in 0 until minOf(castArr.length(), 8)) {
                val actor = castArr.optString(i).trim()
                if (actor.isNotBlank()) {
                    cast.add(PersonInfo(name = actor, role = null, type = "Actor"))
                }
            }
        }

        val episodes = mutableListOf<ResolvedEpisodeMetadata>()
        val videosArr = meta.optJSONArray("videos")
        if (videosArr != null) {
            for (i in 0 until videosArr.length()) {
                val ep = videosArr.optJSONObject(i) ?: continue
                val sNum = ep.optInt("season", -1)
                val eNum = ep.optInt("episode", ep.optInt("number", -1))
                if (sNum < 0 || eNum <= 0) continue
                episodes.add(
                    ResolvedEpisodeMetadata(
                        season = sNum,
                        episode = eNum,
                        title = ep.optString("title").ifBlank { ep.optString("name") }.takeIf { it.isNotBlank() },
                        overview = ep.optString("overview").ifBlank { ep.optString("description") }.takeIf { it.isNotBlank() },
                        stillUrl = ep.optString("thumbnail").takeIf { it.startsWith("http") }
                    )
                )
            }
        }

        return ResolvedMediaMetadata(
            id = imdbId,
            source = "CINEMETA",
            title = name,
            year = parseYear(meta.optString("releaseInfo").ifBlank { meta.optString("year") }),
            overview = meta.optString("description").takeIf { it.isNotBlank() },
            rating = meta.optString("imdbRating").toFloatOrNull(),
            genres = genres,
            cast = cast,
            posterUrl = meta.optString("poster").takeIf { it.startsWith("http") },
            backdropUrl = meta.optString("background").takeIf { it.startsWith("http") },
            logoUrl = meta.optString("logo").takeIf { it.startsWith("http") },
            episodes = episodes
        )
    }

    // --- TVMaze (Open TV & Anime API — Zero API Key) ---

    private fun searchTvMaze(query: String): List<MetadataSearchCandidate> {
        val arr = getJsonArray("https://api.tvmaze.com/search/shows?q=${urlEncode(query)}")
            ?: return emptyList()
        val results = mutableListOf<MetadataSearchCandidate>()
        for (i in 0 until minOf(arr.length(), 6)) {
            val wrapper = arr.optJSONObject(i) ?: continue
            val show = wrapper.optJSONObject("show") ?: continue
            val id = show.optInt("id", 0)
            val name = show.optString("name").trim()
            if (id <= 0 || name.isBlank()) continue
            val img = show.optJSONObject("image")
            val poster = img?.optString("original")?.takeIf { it.startsWith("http") }
                ?: img?.optString("medium")?.takeIf { it.startsWith("http") }
            val ratingObj = show.optJSONObject("rating")
            val rating = if (ratingObj != null && !ratingObj.isNull("average")) {
                ratingObj.optDouble("average", Double.NaN).takeIf { !it.isNaN() }?.toFloat()
            } else null

            results.add(
                MetadataSearchCandidate(
                    id = id.toString(),
                    source = "TVMAZE",
                    title = name,
                    year = parseYear(show.optString("premiered")),
                    overview = stripHtml(show.optString("summary")),
                    posterUrl = poster,
                    backdropUrl = poster,
                    rating = rating,
                    isTv = true
                )
            )
        }
        return results
    }

    private fun fetchTvMazeMeta(showId: String): ResolvedMediaMetadata? {
        if (showId.isBlank()) return null
        val show = getJson("https://api.tvmaze.com/shows/$showId?embed[]=episodes&embed[]=cast")
            ?: return null
        val name = show.optString("name").trim()
        if (name.isBlank()) return null

        val img = show.optJSONObject("image")
        val poster = img?.optString("original")?.takeIf { it.startsWith("http") }
            ?: img?.optString("medium")?.takeIf { it.startsWith("http") }
        val ratingObj = show.optJSONObject("rating")
        val rating = if (ratingObj != null && !ratingObj.isNull("average")) {
            ratingObj.optDouble("average", Double.NaN).takeIf { !it.isNaN() }?.toFloat()
        } else null

        val genres = mutableListOf<String>()
        val genresArr = show.optJSONArray("genres")
        if (genresArr != null) {
            for (i in 0 until minOf(genresArr.length(), 5)) {
                val g = genresArr.optString(i).trim()
                if (g.isNotBlank()) genres.add(g)
            }
        }

        val embedded = show.optJSONObject("_embedded")
        val cast = mutableListOf<PersonInfo>()
        val castArr = embedded?.optJSONArray("cast")
        if (castArr != null) {
            for (i in 0 until minOf(castArr.length(), 8)) {
                val c = castArr.optJSONObject(i) ?: continue
                val personName = c.optJSONObject("person")?.optString("name")?.trim().orEmpty()
                val charName = c.optJSONObject("character")?.optString("name")?.trim()?.takeIf { it.isNotBlank() }
                if (personName.isNotBlank()) {
                    cast.add(PersonInfo(name = personName, role = charName, type = "Actor"))
                }
            }
        }

        val episodes = mutableListOf<ResolvedEpisodeMetadata>()
        val epsArr = embedded?.optJSONArray("episodes")
        if (epsArr != null) {
            for (i in 0 until epsArr.length()) {
                val ep = epsArr.optJSONObject(i) ?: continue
                val sNum = ep.optInt("season", 1)
                val eNum = ep.optInt("number", 0)
                if (eNum <= 0) continue
                val epImg = ep.optJSONObject("image")
                val still = epImg?.optString("original")?.takeIf { it.startsWith("http") }
                    ?: epImg?.optString("medium")?.takeIf { it.startsWith("http") }
                episodes.add(
                    ResolvedEpisodeMetadata(
                        season = sNum,
                        episode = eNum,
                        title = ep.optString("name").takeIf { it.isNotBlank() },
                        overview = stripHtml(ep.optString("summary")),
                        stillUrl = still
                    )
                )
            }
        }

        return ResolvedMediaMetadata(
            id = "tvmaze:$showId",
            source = "TVMAZE",
            title = name,
            year = parseYear(show.optString("premiered")),
            overview = stripHtml(show.optString("summary")),
            rating = rating,
            genres = genres,
            cast = cast,
            posterUrl = poster,
            backdropUrl = poster,
            episodes = episodes
        )
    }

    // --- IMDb Public Suggest (Zero API Key, strictly filtered to tt* titles) ---

    private fun searchImdbSuggest(query: String, isTv: Boolean): List<MetadataSearchCandidate> {
        val encoded = urlEncode(query)
        val root = getJson("https://v3.sg.media-imdb.com/suggestion/x/$encoded.json")
            ?: return emptyList()
        val arr = root.optJSONArray("d") ?: return emptyList()
        val results = mutableListOf<MetadataSearchCandidate>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim()
            if (!id.startsWith("tt")) continue
            val title = obj.optString("l").trim()
            if (title.isBlank()) continue
            val qid = obj.optString("qid").lowercase()
            val qLabel = obj.optString("q").lowercase()
            val looksTv = qid.contains("series") || qLabel.contains("series") || qid == "tvminiseries"
            if (isTv && (qid == "movie" || qLabel == "feature")) continue
            if (!isTv && looksTv) continue

            val year = obj.optInt("y", 0).takeIf { it in 1900..2100 }
            val poster = obj.optJSONObject("i")?.optString("imageUrl")?.takeIf { it.startsWith("http") }
            val stars = obj.optString("s").takeIf { it.isNotBlank() }

            results.add(
                MetadataSearchCandidate(
                    id = id,
                    source = "IMDB",
                    title = title,
                    year = year,
                    overview = stars?.let { "Starring $it" },
                    posterUrl = poster,
                    backdropUrl = poster,
                    isTv = isTv
                )
            )
        }
        return results.take(6)
    }

    // --- Wikipedia REST Summary (Zero-Key Plot & Poster Fallback) ---

    private fun fetchWikipediaSummary(
        query: String,
        isTv: Boolean,
        year: Int?
    ): ResolvedMediaMetadata? {
        val hint = if (isTv) "TV series" else "film"
        val searchTerm = listOfNotNull(query, year?.toString(), hint).joinToString(" ")
        val searchJson = getJson(
            "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=${urlEncode(searchTerm)}&format=json&srlimit=3"
        ) ?: return null

        val hits = searchJson.optJSONObject("query")?.optJSONArray("search") ?: return null
        val normQuery = normalizeTitle(query)
        var bestTitle: String? = null
        for (i in 0 until hits.length()) {
            val candidateTitle = hits.optJSONObject(i)?.optString("title").orEmpty()
            val cleanCand = normalizeTitle(candidateTitle.replace(Regex("\\([^)]*\\)"), ""))
            if (cleanCand == normQuery || cleanCand.startsWith(normQuery) || normQuery.startsWith(cleanCand)) {
                bestTitle = candidateTitle
                break
            }
        }
        if (bestTitle.isNullOrBlank()) return null

        val summary = getJson("https://en.wikipedia.org/api/rest_v1/page/summary/${urlEncode(bestTitle.replace(' ', '_'))}")
            ?: return null
        val extract = summary.optString("extract").takeIf { it.isNotBlank() }
        val poster = summary.optJSONObject("originalimage")?.optString("source")?.takeIf { it.startsWith("http") }
            ?: summary.optJSONObject("thumbnail")?.optString("source")?.takeIf { it.startsWith("http") }
        if (extract == null && poster == null) return null

        return ResolvedMediaMetadata(
            id = "wiki:${normalizeTitle(bestTitle)}",
            source = "WIKIPEDIA",
            title = query,
            year = year,
            overview = extract,
            posterUrl = poster,
            backdropUrl = poster
        )
    }

    // --- Scoring, Merging & HTTP Helpers ---

    private fun pickBestCandidate(
        candidates: List<MetadataSearchCandidate>,
        query: String,
        year: Int?
    ): MetadataSearchCandidate? {
        if (candidates.isEmpty()) return null
        val normQuery = normalizeTitle(query)
        return candidates.maxByOrNull { c ->
            var score = 0
            val normCand = normalizeTitle(c.title)
            when {
                normCand == normQuery -> score += 100
                normCand.startsWith(normQuery) || normQuery.startsWith(normCand) -> score += 65
                normCand.contains(normQuery) || normQuery.contains(normCand) -> score += 40
            }
            if (year != null && c.year != null) {
                when {
                    c.year == year -> score += 35
                    kotlin.math.abs(c.year - year) == 1 -> score += 15
                    else -> score -= 15
                }
            }
            if (!c.posterUrl.isNullOrBlank()) score += 20
            if (!c.overview.isNullOrBlank()) score += 10
            score
        }
    }

    private fun candidateToResolved(c: MetadataSearchCandidate): ResolvedMediaMetadata {
        return ResolvedMediaMetadata(
            id = c.id,
            source = c.source,
            title = c.title,
            year = c.year,
            overview = c.overview,
            rating = c.rating,
            posterUrl = c.posterUrl,
            backdropUrl = c.backdropUrl ?: c.posterUrl
        )
    }

    private fun mergeMetadata(
        primary: ResolvedMediaMetadata?,
        secondary: ResolvedMediaMetadata?
    ): ResolvedMediaMetadata? {
        if (primary == null) return secondary
        if (secondary == null) return primary
        return primary.copy(
            year = primary.year ?: secondary.year,
            overview = primary.overview?.takeIf { it.isNotBlank() } ?: secondary.overview,
            rating = primary.rating ?: secondary.rating,
            genres = primary.genres.ifEmpty { secondary.genres },
            cast = primary.cast.ifEmpty { secondary.cast },
            posterUrl = primary.posterUrl?.takeIf { it.isNotBlank() } ?: secondary.posterUrl,
            backdropUrl = primary.backdropUrl?.takeIf { it.isNotBlank() } ?: secondary.backdropUrl,
            logoUrl = primary.logoUrl?.takeIf { it.isNotBlank() } ?: secondary.logoUrl,
            episodes = primary.episodes.ifEmpty { secondary.episodes }
        )
    }

    private fun normalizeTitle(raw: String): String =
        NON_ALNUM_REGEX.replace(raw.lowercase(), " ").trim()

    private fun parseYear(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        return Regex("(19\\d{2}|20\\d{2})").find(raw)?.value?.toIntOrNull()
    }

    private fun stripHtml(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return HTML_TAG_REGEX.replace(raw, " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("\\s+"), " ")
            .trim()
            .takeIf { it.isNotBlank() }
    }

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun getJson(url: String): JSONObject? {
        val text = executeGet(url) ?: return null
        return runCatching { JSONObject(text) }.getOrNull()
    }

    private fun getJsonArray(url: String): JSONArray? {
        val text = executeGet(url) ?: return null
        return runCatching { JSONArray(text) }.getOrNull()
    }

    private fun executeGet(url: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "NotJustFin/0.4 (Android; OpenMediaClient)")
                .header("Accept", "application/json")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            }
        }.getOrNull()
    }
}
