package com.notjustfin.android.smb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaFilenameParserTest {

    @Test
    fun parseMovieWithFullReleaseTagsAndTechSpecs() {
        val parsed = MediaFilenameParser.parse(
            "Dune.Part.Two.2024.2160p.UHD.BluRay.REMUX.DV.HDR10.TrueHD.7.1.Atmos-FGT.mkv"
        )

        assertEquals("Dune Part Two", parsed.cleanTitle)
        assertEquals(2024, parsed.year)
        assertFalse(parsed.isEpisode)
        assertNull(parsed.seasonNumber)
        assertNull(parsed.episodeNumber)
        assertEquals("4K", parsed.resolution)
        assertEquals("Dolby Vision", parsed.hdrFormat)
        assertEquals("Dolby Atmos", parsed.audioFormat)
    }

    @Test
    fun parseTvEpisodeWithSeasonAndEpisodeNotation() {
        val parsed = MediaFilenameParser.parse(
            "The.Last.of.Us.S01E03.Long.Long.Time.1080p.WEB-DL.DDP.5.1.H265.mkv"
        )

        assertEquals("The Last of Us", parsed.cleanTitle)
        assertTrue(parsed.isEpisode)
        assertEquals(1, parsed.seasonNumber)
        assertEquals(3, parsed.episodeNumber)
        assertEquals("1080p", parsed.resolution)
        assertEquals("Dolby Digital+ 5.1", parsed.audioFormat)
    }

    @Test
    fun parseTvEpisodeWithXNotation() {
        val parsed = MediaFilenameParser.parse(
            "Breaking.Bad.2x10.Over.720p.BluRay.DTS-HD.MA.5.1.mkv"
        )

        assertEquals("Breaking Bad", parsed.cleanTitle)
        assertTrue(parsed.isEpisode)
        assertEquals(2, parsed.seasonNumber)
        assertEquals(10, parsed.episodeNumber)
        assertEquals("720p", parsed.resolution)
        assertEquals("DTS-HD MA", parsed.audioFormat)
    }

    @Test
    fun parseGenericMovieFilenameFallsBackToParentFolder() {
        val parsed = MediaFilenameParser.parse(
            fileName = "movie.mkv",
            parentFolderName = "Inception (2010) [1080p]"
        )

        assertEquals("Inception", parsed.cleanTitle)
        assertEquals(2010, parsed.year)
        assertFalse(parsed.isEpisode)
        assertEquals("1080p", parsed.resolution)
    }

    @Test
    fun parseBareEpisodeFilenameUsesParentSeriesFolder() {
        val parsed = MediaFilenameParser.parse(
            fileName = "S02E05.mkv",
            parentFolderName = "Severance (2022) Season 02"
        )

        assertEquals("Severance", parsed.cleanTitle)
        assertEquals(2022, parsed.year)
        assertTrue(parsed.isEpisode)
        assertEquals(2, parsed.seasonNumber)
        assertEquals(5, parsed.episodeNumber)
    }

    @Test
    fun parseTechSpecsExtractsHdrAndAudioVariants() {
        val hdr10Plus = MediaFilenameParser.parseTechSpecs(
            "Blade.Runner.2049.2160p.HDR10Plus.TrueHD.7.1.mkv"
        )
        assertEquals("4K", hdr10Plus.resolution)
        assertEquals("HDR10+", hdr10Plus.hdrFormat)
        assertEquals("TrueHD 7.1", hdr10Plus.audioFormat)

        val hlgDtsX = MediaFilenameParser.parseTechSpecs(
            "Planet.Earth.II.UHD.HLG.DTS-X.mkv"
        )
        assertEquals("4K", hlgDtsX.resolution)
        assertEquals("HLG", hlgDtsX.hdrFormat)
        assertEquals("DTS:X", hlgDtsX.audioFormat)

        val pathFallback = MediaFilenameParser.parseTechSpecs(
            fileName = "episode_01.mkv",
            pathOrFolder = "Movies/4K HDR10/AAC 5.1"
        )
        assertEquals("4K", pathFallback.resolution)
        assertEquals("HDR10", pathFallback.hdrFormat)
        assertEquals("AAC 5.1", pathFallback.audioFormat)
    }
}
