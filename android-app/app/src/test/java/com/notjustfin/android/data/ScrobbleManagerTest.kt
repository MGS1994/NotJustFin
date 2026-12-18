package com.notjustfin.android.data

import com.notjustfin.android.smb.SmbMediaRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrobbleManagerTest {

    @Test
    fun resolveExternalMediaIdsSkipsExternalOriginAndExtractsJellyfinAndSmbIds() {
        val externalItem = UnifiedMediaMapper.fromExternalUri("https://cdn.example.com/demo.mkv", "demo.mkv")
        assertNull(ScrobbleManager.resolveExternalMediaIds(externalItem))

        val jfMovie = UnifiedMediaItem(
            id = "jf:mov-1",
            origin = MediaOrigin.JELLYFIN,
            name = "Dune: Part Two",
            type = "Movie",
            productionYear = 2024,
            jellyfinItem = JellyfinItem(
                rawId = "mov-1",
                rawName = "Dune: Part Two",
                rawType = "Movie",
                providerIds = mapOf(
                    "Tmdb" to "693134",
                    "Imdb" to "tt15239678",
                    "Tvdb" to "98765"
                )
            )
        )
        val jfIds = ScrobbleManager.resolveExternalMediaIds(jfMovie)
        assertNotNull(jfIds)
        assertFalse(jfIds!!.isEpisode)
        assertEquals("Dune: Part Two", jfIds.title)
        assertEquals(2024, jfIds.year)
        assertEquals(693134, jfIds.tmdbId)
        assertEquals("tt15239678", jfIds.imdbId)
        assertEquals(98765, jfIds.tvdbId)

        val smbEp = UnifiedMediaItem(
            id = "smb:ep-1",
            origin = MediaOrigin.SMB,
            name = "The One Where It All Began",
            type = "Episode",
            productionYear = 1994,
            seriesName = "Friends",
            seasonNumber = 1,
            episodeNumber = 1,
            smbRecord = SmbMediaRecord(
                id = "smb:ep-1",
                shareId = "nas-1",
                relativePath = "Shows/Friends/S01E01.mkv",
                fileName = "S01E01.mkv",
                title = "The One Where It All Began",
                mediaType = "Episode",
                tmdbId = 1668
            )
        )
        val smbIds = ScrobbleManager.resolveExternalMediaIds(smbEp)
        assertNotNull(smbIds)
        assertTrue(smbIds!!.isEpisode)
        assertEquals("Friends", smbIds.seriesTitle)
        assertEquals(1, smbIds.seasonNumber)
        assertEquals(1, smbIds.episodeNumber)
        assertEquals(1668, smbIds.tmdbId)
    }

    @Test
    fun computeProgressPercentClampsBoundsSafely() {
        assertEquals(0f, ScrobbleManager.computeProgressPercent(5_000L, 0L), 0.01f)
        assertEquals(0f, ScrobbleManager.computeProgressPercent(-100L, 10_000L), 0.01f)
        assertEquals(50f, ScrobbleManager.computeProgressPercent(50_000L, 100_000L), 0.01f)
        assertEquals(100f, ScrobbleManager.computeProgressPercent(150_000L, 100_000L), 0.01f)
    }

    @Test
    fun buildTraktAndSimklPayloadsFormatMovieAndEpisodeJsonCorrectly() {
        val movieIds = ScrobbleMediaIds(
            isEpisode = false,
            title = "Blade Runner 2049",
            year = 2017,
            tmdbId = 335984,
            imdbId = "tt1856101"
        )
        val traktMovie = ScrobbleManager.buildTraktScrobblePayload(movieIds, 84.5f)
        assertEquals(84.5, traktMovie.getDouble("progress"), 0.01)
        assertTrue(traktMovie.has("app_version"))
        val traktMovieObj = traktMovie.getJSONObject("movie")
        assertEquals("Blade Runner 2049", traktMovieObj.getString("title"))
        assertEquals(2017, traktMovieObj.getInt("year"))
        assertEquals(335984, traktMovieObj.getJSONObject("ids").getInt("tmdb"))
        assertEquals("tt1856101", traktMovieObj.getJSONObject("ids").getString("imdb"))

        val episodeIds = ScrobbleMediaIds(
            isEpisode = true,
            title = "Ozymandias",
            year = 2008,
            seriesTitle = "Breaking Bad",
            seasonNumber = 5,
            episodeNumber = 14,
            tmdbId = 62085,
            tvdbId = 4639481
        )
        val simklEpisode = ScrobbleManager.buildSimklScrobblePayload(episodeIds, 92.0f)
        assertEquals(92.0, simklEpisode.getDouble("progress"), 0.01)
        val simklShow = simklEpisode.getJSONObject("show")
        assertEquals("Breaking Bad", simklShow.getString("title"))
        val simklEp = simklEpisode.getJSONObject("episode")
        assertEquals(5, simklEp.getInt("season"))
        assertEquals(14, simklEp.getInt("number"))
        assertEquals(4639481, simklEp.getJSONObject("ids").getInt("tvdb"))
    }

    @Test
    fun effectiveClientIdAndSecretPreferUserOverride() {
        val empty = ScrobbleServiceSession()
        val custom = ScrobbleServiceSession(
            clientId = "  custom-trakt-id  ",
            clientSecret = "  custom-trakt-secret  "
        )
        assertEquals("custom-trakt-id", ScrobbleManager.effectiveTraktClientId(custom))
        assertEquals("custom-trakt-secret", ScrobbleManager.effectiveTraktClientSecret(custom))
        assertEquals("custom-trakt-id", ScrobbleManager.effectiveSimklClientId(custom))
        assertEquals("", ScrobbleManager.effectiveTraktClientId(empty).trim())
    }
}
