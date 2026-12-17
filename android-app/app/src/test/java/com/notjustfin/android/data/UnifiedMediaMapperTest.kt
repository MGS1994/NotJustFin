package com.notjustfin.android.data

import com.notjustfin.android.smb.SmbMediaRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedMediaMapperTest {

    private val testSession = ServerSession(
        serverUrl = "http://192.168.1.50:8096",
        serverName = "Living Room Jellyfin",
        userId = "user-1",
        username = "alex",
        accessToken = "tok+en/1 2",
        deviceId = "dev id+1"
    )

    @Test
    fun fromJellyfinProducesPureJvmEncodedUrlsAndMetadata() {
        val item = JellyfinItem(
            rawId = "movie-42",
            rawName = "Interstellar",
            rawType = "Movie",
            overview = "<p>A team of explorers<br/>travel through a &amp; wormhole.</p>",
            productionYear = 2014,
            officialRating = "PG-13",
            communityRating = 8.7f,
            runTimeTicks = 10_140L * 10_000_000L,
            rawGenres = listOf("Sci-Fi", "Drama"),
            imageTags = mapOf("Primary" to "tag-p", "Logo" to "tag-l"),
            backdropImageTags = listOf("tag-b"),
            mediaSources = listOf(
                MediaSourceInfo(
                    rawId = "src-42",
                    container = "mkv,webm",
                    rawMediaStreams = listOf(
                        MediaStreamInfo(
                            index = 0,
                            rawType = "Video",
                            width = 3840,
                            height = 2160,
                            videoRangeType = "DOVI"
                        ),
                        MediaStreamInfo(
                            index = 1,
                            rawType = "Audio",
                            codec = "truehd",
                            audioSpatialFormat = "DolbyAtmos",
                            channels = 8,
                            isDefault = true
                        )
                    )
                )
            ),
            people = listOf(
                PersonInfo(id = "p1", name = "Matthew McConaughey", role = "Cooper", type = "Actor"),
                PersonInfo(id = "p2", name = "   ", role = "Blank", type = "Actor")
            ),
            userData = UserItemData(
                playbackPositionTicks = 1_800L * 10_000_000L,
                playedPercentage = 17.75,
                isFavorite = true,
                played = false
            ),
            dateCreated = "2024-03-15T12:00:00Z"
        )

        val mapped = UnifiedMediaMapper.fromJellyfin(testSession, item)

        assertEquals("jf:movie-42", mapped.id)
        assertEquals(MediaOrigin.JELLYFIN, mapped.origin)
        assertEquals("Interstellar", mapped.name)
        assertEquals("A team of explorers\ntravel through a & wormhole.", mapped.overview)
        assertEquals(10_140L, mapped.runtimeSeconds)
        assertEquals(1_800L, mapped.playbackPositionSeconds)
        assertEquals(17.75, mapped.playedPercentage, 0.001)
        assertTrue(mapped.isFavorite)
        assertFalse(mapped.isPlayed)
        assertEquals("4K", mapped.resolutionLabel)
        assertEquals("Dolby Vision", mapped.hdrLabel)
        assertEquals("Dolby Atmos", mapped.audioLabel)
        assertEquals(1, mapped.cast.size)
        assertEquals("Matthew McConaughey", mapped.cast.first().name)
        assertTrue(mapped.dateAddedMs > 0L)

        // Verify real JVM URL construction and percent-encoding (no Android Uri stubs)
        assertEquals(
            "http://192.168.1.50:8096/Items/movie-42/Images/Primary?fillHeight=640&quality=90&api_key=tok%2Ben%2F1%202",
            mapped.posterUrl
        )
        assertEquals(
            "http://192.168.1.50:8096/Items/movie-42/Images/Backdrop/0?fillWidth=1280&quality=88&api_key=tok%2Ben%2F1%202",
            mapped.backdropUrl
        )
        assertEquals(
            "http://192.168.1.50:8096/Items/movie-42/Images/Logo?maxWidth=480&quality=90&api_key=tok%2Ben%2F1%202",
            mapped.logoUrl
        )
    }

    @Test
    fun jellyfinClientUrlNormalizationAndDirectPlayFallbacksWorkOnJvm() {
        assertEquals("http://192.168.1.50:8096", JellyfinClient.normalizeUrl(" 192.168.1.50:8096/ "))
        assertEquals("https://media.example.com", JellyfinClient.normalizeUrl("https://media.example.com/"))

        assertEquals("mkv", JellyfinClient.normalizeContainerExtension("mkv,webm"))
        assertEquals("mkv", JellyfinClient.normalizeContainerExtension("matroska"))
        assertEquals("mp4", JellyfinClient.normalizeContainerExtension("m4v"))
        assertEquals("ts", JellyfinClient.normalizeContainerExtension("mpegts"))
        assertNull(JellyfinClient.normalizeContainerExtension("   "))

        val item = JellyfinItem(
            rawId = "vid-9",
            rawName = "Sample",
            mediaSources = listOf(MediaSourceInfo(rawId = "ms 9", container = "mkv,webm"))
        )
        val candidates = JellyfinClient.directStreamUrls(testSession, item)
        assertEquals(3, candidates.size)
        assertEquals("Static Stream", candidates[0].first)
        assertTrue(candidates[0].second.contains("/Videos/vid-9/stream?static=true"))
        assertTrue(candidates[0].second.contains("MediaSourceId=ms%209"))
        assertTrue(candidates[0].second.contains("api_key=tok%2Ben%2F1%202"))
        assertEquals("Direct MKV", candidates[1].first)
        assertTrue(candidates[1].second.contains("/Videos/vid-9/stream.mkv?static=true"))
        assertEquals("Raw File", candidates[2].first)
        assertTrue(candidates[2].second.contains("/Items/vid-9/Download?api_key=tok%2Ben%2F1%202"))

        val resolvedPath = JellyfinClient.resolveServerPath(testSession, "/Videos/vid-9/master.m3u8?PlaySessionId=abc")
        assertEquals(
            "http://192.168.1.50:8096/Videos/vid-9/master.m3u8?PlaySessionId=abc&api_key=tok%2Ben%2F1%202",
            resolvedPath
        )
    }

    @Test
    fun buildSmbLibraryGroupsSeriesSortsEpisodesAndBuildsResumeAndNextUp() {
        val share = SmbShareConfig(
            id = "share-1",
            displayName = "NAS",
            host = "192.168.1.10",
            shareName = "Media"
        )
        val movie = SmbMediaRecord(
            id = "smb:share-1:Movies/Arrival.2016.2160p.mkv",
            shareId = "share-1",
            relativePath = "Movies/Arrival.2016.2160p.mkv",
            fileName = "Arrival.2016.2160p.mkv",
            title = "Arrival",
            mediaType = "Movie",
            year = 2016,
            positionMs = 120_000L,
            durationMs = 6_960_000L,
            watched = false,
            lastPlayedMs = 5_000L,
            updatedMs = 2_000L
        )
        val ep2 = SmbMediaRecord(
            id = "smb:share-1:TV/Andor/S01E02.mkv",
            shareId = "share-1",
            relativePath = "TV/Andor/S01E02.mkv",
            fileName = "Andor.S01E02.1080p.mkv",
            title = "That Would Be Me",
            mediaType = "Episode",
            seriesKey = "series:andor",
            seriesTitle = "Andor",
            seasonNumber = 1,
            episodeNumber = 2,
            watched = false,
            favorite = true,
            updatedMs = 1_500L
        )
        val ep1 = SmbMediaRecord(
            id = "smb:share-1:TV/Andor/S01E01.mkv",
            shareId = "share-1",
            relativePath = "TV/Andor/S01E01.mkv",
            fileName = "Andor.S01E01.1080p.mkv",
            title = "Kassa",
            mediaType = "Episode",
            seriesKey = "series:andor",
            seriesTitle = "Andor",
            seasonNumber = 1,
            episodeNumber = 1,
            watched = true,
            posterUrl = "file:///posters/andor.jpg",
            updatedMs = 1_000L
        )
        val epS2 = SmbMediaRecord(
            id = "smb:share-1:TV/Andor/S02E01.mkv",
            shareId = "share-1",
            relativePath = "TV/Andor/S02E01.mkv",
            fileName = "Andor.S02E01.1080p.mkv",
            title = "One Year Later",
            mediaType = "Episode",
            seriesKey = "series:andor",
            seriesTitle = "Andor",
            seasonNumber = 2,
            episodeNumber = 1,
            watched = false,
            updatedMs = 1_800L
        )

        val projection = UnifiedMediaMapper.buildSmbLibrary(
            records = listOf(movie, epS2, ep2, ep1),
            sharesById = mapOf(share.id to share)
        )

        assertEquals(2, projection.libraryItems.size)
        val series = projection.libraryItems.first { it.type == "Series" }
        assertEquals("Andor", series.name)
        assertTrue(series.isFavorite)
        assertFalse(series.isPlayed)
        assertEquals(2, series.unplayedItemCount)
        assertEquals(listOf("Kassa", "That Would Be Me", "One Year Later"), series.smbEpisodes.map { it.name })
        assertEquals("file:///posters/andor.jpg", series.posterUrl)

        // When every episode in the SMB series is watched, isPlayed becomes true and unplayedItemCount is 0
        val allWatchedProj = UnifiedMediaMapper.buildSmbLibrary(
            records = listOf(
                ep1.copy(watched = true),
                ep2.copy(watched = true),
                epS2.copy(watched = true)
            ),
            sharesById = mapOf(share.id to share)
        )
        val completedSeries = allWatchedProj.libraryItems.single()
        assertTrue(completedSeries.isPlayed)
        assertEquals(0, completedSeries.unplayedItemCount)

        assertEquals(1, projection.resumeItems.size)
        assertEquals("Arrival", projection.resumeItems.first().name)
        assertEquals("4K", projection.resumeItems.first().resolutionLabel)

        assertEquals(1, projection.nextUpItems.size)
        assertEquals("That Would Be Me", projection.nextUpItems.first().name)
    }

    @Test
    fun fromJellyfinSeriesTracksUnplayedEpisodeCountAndCompletedState() {
        val ongoingSeries = JellyfinItem(
            rawId = "series-1",
            rawName = "Frieren",
            rawType = "Series",
            userData = UserItemData(played = false, unplayedItemCount = 3)
        )
        val mappedOngoing = UnifiedMediaMapper.fromJellyfin(testSession, ongoingSeries)
        assertFalse(mappedOngoing.isPlayed)
        assertEquals(3, mappedOngoing.unplayedItemCount)

        val finishedSeries = JellyfinItem(
            rawId = "series-2",
            rawName = "Black Clover",
            rawType = "Series",
            userData = UserItemData(played = false, unplayedItemCount = 0)
        )
        val mappedFinished = UnifiedMediaMapper.fromJellyfin(testSession, finishedSeries)
        assertTrue(mappedFinished.isPlayed)
        assertEquals(0, mappedFinished.unplayedItemCount)
    }

    @Test
    fun smbPathSegmentsAndSubtitleValidationHandleEdgeCases() {
        assertEquals(
            listOf("Anime", "Season 01", "Episode 01.mkv"),
            com.notjustfin.android.smb.SmbClientManager.buildPathSegments("/Anime\\../Season 01/./Episode 01.mkv")
        )

        val validSrt = "1\n00:00:01,000 --> 00:00:04,000\nHello world\n".toByteArray(Charsets.UTF_8)
        assertTrue(com.notjustfin.android.smb.SmbClientManager.isLikelyValidSubtitleText(validSrt, "srt"))

        val utf16LeBom = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
            "1\n00:00:01,000 --> 00:00:03,000\nHi\n".toByteArray(Charsets.UTF_16LE)
        assertTrue(com.notjustfin.android.smb.SmbClientManager.isLikelyValidSubtitleText(utf16LeBom, "srt"))
        val normalizedUtf8 = String(com.notjustfin.android.smb.SmbClientManager.normalizeSubtitleBytes(utf16LeBom), Charsets.UTF_8)
        assertTrue(normalizedUtf8.contains("00:00:01,000 --> 00:00:03,000"))

        val validAss = "[Script Info]\nTitle: Demo\n[Events]\nDialogue: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,Line".toByteArray(Charsets.UTF_8)
        assertTrue(com.notjustfin.android.smb.SmbClientManager.isLikelyValidSubtitleText(validAss, "ass"))

        assertFalse(com.notjustfin.android.smb.SmbClientManager.isLikelyValidSubtitleText(ByteArray(0), "srt"))
        assertFalse(com.notjustfin.android.smb.SmbClientManager.isLikelyValidSubtitleText(ByteArray(64) { 0 }, "srt"))
        assertFalse(com.notjustfin.android.smb.SmbClientManager.isLikelyValidSubtitleText("not a subtitle".toByteArray(), "srt"))
    }

    @Test
    fun sanitizeOverviewCleansHtmlEntitiesAndTags() {
        assertNull(UnifiedMediaMapper.sanitizeOverview(null))
        assertNull(UnifiedMediaMapper.sanitizeOverview("   "))
        assertEquals(
            "Hero's \"quest\" <1> & more.\n\nNext paragraph.",
            UnifiedMediaMapper.sanitizeOverview(
                "<div>Hero&#39;s &quot;quest&quot; &lt;1&gt; &amp;&nbsp;more.</div><p>Next paragraph.</p>"
            )
        )
    }
}
