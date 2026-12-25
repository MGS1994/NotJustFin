package com.notjustfin.android.data

import com.notjustfin.android.player.LanguageCatalog
import com.notjustfin.android.smb.IndexedSmbFolder
import com.notjustfin.android.smb.SmbMediaRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotJustFinEnhancementHelpersTest {

    @Test
    fun seriesTrackMemoryResolvesSeriesKeysAndOverridesGlobalDefaults() {
        val jfEpisode = UnifiedMediaItem(
            id = "jf:ep-1",
            origin = MediaOrigin.JELLYFIN,
            name = "Pilot",
            type = "Episode",
            seriesId = "show-42",
            seriesName = "Attack on Titan"
        )
        val smbEpisode = UnifiedMediaItem(
            id = "smb:ep-1",
            origin = MediaOrigin.SMB,
            name = "Episode 1",
            type = "Episode",
            smbSeriesKey = "nas-anime-aot",
            seriesName = "Attack on Titan"
        )
        val movie = UnifiedMediaItem(
            id = "jf:mov-1",
            origin = MediaOrigin.JELLYFIN,
            name = "Dune",
            type = "Movie"
        )

        assertEquals("jf:show-42", SeriesTrackMemoryResolver.seriesKeyFor(jfEpisode))
        assertEquals("smb:nas-anime-aot", SeriesTrackMemoryResolver.seriesKeyFor(smbEpisode))
        assertNull(SeriesTrackMemoryResolver.seriesKeyFor(movie))

        val pref = SeriesTrackPreference(audioLanguage = "jpn", subtitleLanguage = "eng")
        assertEquals("jpn", SeriesTrackMemoryResolver.effectiveAudioLanguage("eng", pref))
        assertEquals("eng", SeriesTrackMemoryResolver.effectiveSubtitleLanguage("off", pref))
        assertEquals("eng", SeriesTrackMemoryResolver.effectiveAudioLanguage("eng", null))
        assertEquals("off", SeriesTrackMemoryResolver.effectiveSubtitleLanguage("off", null))
    }

    @Test
    fun libraryFilterEngineFiltersByUhdHdrUnwatchedAndDownloaded() {
        val uhdWatched = UnifiedMediaItem(
            id = "m1",
            origin = MediaOrigin.JELLYFIN,
            name = "Blade Runner 2049",
            type = "Movie",
            resolutionLabel = "4K",
            hdrLabel = "Dolby Vision",
            isPlayed = true
        )
        val sdrUnwatchedDownloaded = UnifiedMediaItem(
            id = "m2",
            origin = MediaOrigin.JELLYFIN,
            name = "Arrival",
            type = "Movie",
            resolutionLabel = "1080p",
            hdrLabel = "SDR",
            isPlayed = false
        )
        val smbSeriesWith4kEp = UnifiedMediaItem(
            id = "s1",
            origin = MediaOrigin.SMB,
            name = "Planet Earth",
            type = "Series",
            unplayedItemCount = 2,
            smbEpisodes = listOf(
                UnifiedMediaItem(
                    id = "s1-e1",
                    origin = MediaOrigin.SMB,
                    name = "Ep 1",
                    type = "Episode",
                    resolutionLabel = "2160p",
                    hdrLabel = "HDR10"
                )
            )
        )
        val all = listOf(uhdWatched, sdrUnwatchedDownloaded, smbSeriesWith4kEp)
        val downloaded = setOf("m2", "s1-e1")

        assertEquals(3, LibraryFilterEngine.filterItems(all, LibraryQuickFilter.ALL, downloaded).size)

        val uhd = LibraryFilterEngine.filterItems(all, LibraryQuickFilter.UHD_HDR, downloaded)
        assertEquals(listOf("m1", "s1"), uhd.map { it.id })

        val unwatched = LibraryFilterEngine.filterItems(all, LibraryQuickFilter.UNWATCHED, downloaded)
        assertEquals(listOf("m2", "s1"), unwatched.map { it.id })

        val offlineOnly = LibraryFilterEngine.filterItems(all, LibraryQuickFilter.DOWNLOADED, downloaded)
        assertEquals(listOf("m2", "s1"), offlineOnly.map { it.id })
    }

    @Test
    fun similarMediaScorerRanksSharedCastAndGenreHighestAndExcludesSelf() {
        val target = UnifiedMediaItem(
            id = "t1",
            origin = MediaOrigin.SMB,
            name = "Interstellar",
            type = "Movie",
            productionYear = 2014,
            genres = listOf("Sci-Fi", "Drama"),
            cast = listOf(PersonInfo(id = "p1", name = "Matthew McConaughey", role = "Cooper"))
        )
        val closeMatch = UnifiedMediaItem(
            id = "c1",
            origin = MediaOrigin.SMB,
            name = "Contact",
            type = "Movie",
            productionYear = 1997,
            genres = listOf("Sci-Fi", "Drama"),
            cast = listOf(PersonInfo(id = "p1", name = "Matthew McConaughey", role = "Palmer")),
            communityRating = 7.5f
        )
        val genreMatch = UnifiedMediaItem(
            id = "c2",
            origin = MediaOrigin.SMB,
            name = "Arrival",
            type = "Movie",
            productionYear = 2016,
            genres = listOf("Sci-Fi"),
            communityRating = 7.9f
        )
        val differentType = UnifiedMediaItem(
            id = "c3",
            origin = MediaOrigin.SMB,
            name = "True Detective",
            type = "Series",
            productionYear = 2014,
            genres = listOf("Drama"),
            cast = listOf(PersonInfo(id = "p1", name = "Matthew McConaughey", role = "Rust"))
        )

        val results = SimilarMediaScorer.findSimilar(target, listOf(target, genreMatch, differentType, closeMatch))
        assertEquals(listOf("c1", "c2"), results.map { it.id })
    }

    @Test
    fun smbPruneDiffPrunesOnlyDeletedFilesUnderScannedFolderAndShare() {
        val records = listOf(
            SmbMediaRecord(
                id = "r1",
                shareId = "share-1",
                relativePath = "Movies\\Action\\Dune.mkv",
                fileName = "Dune.mkv",
                title = "Dune",
                mediaType = "Movie"
            ),
            SmbMediaRecord(
                id = "r2",
                shareId = "share-1",
                relativePath = "Movies\\Action\\Deleted.mkv",
                fileName = "Deleted.mkv",
                title = "Deleted",
                mediaType = "Movie"
            ),
            SmbMediaRecord(
                id = "r3",
                shareId = "share-1",
                relativePath = "Movies\\Comedy\\KeepMe.mkv",
                fileName = "KeepMe.mkv",
                title = "KeepMe",
                mediaType = "Movie"
            ),
            SmbMediaRecord(
                id = "r4",
                shareId = "share-2",
                relativePath = "Movies\\Action\\OtherShare.mkv",
                fileName = "OtherShare.mkv",
                title = "OtherShare",
                mediaType = "Movie"
            )
        )

        val stale = SmbPruneDiff.findStaleRecordIds(
            existingRecords = records,
            shareId = "share-1",
            folderPath = "Movies/Action/",
            discoveredRelativePaths = setOf("movies\\action\\dune.mkv")
        )
        assertEquals(listOf("r2"), stale)
        assertTrue(SmbPruneDiff.isUnderFolder("Movies\\Action\\Sub\\File.mkv", "movies/action"))
        assertFalse(SmbPruneDiff.isUnderFolder("Movies\\Action2\\File.mkv", "Movies\\Action"))
    }

    @Test
    fun backupCodecRoundTripsAndRedactsSmbPasswordsByDefault() {
        val prefs = PlaybackPreferences(
            preferredAudioLanguage = "jpn",
            subtitleFontKey = "serif",
            downloadWifiOnly = true,
            autoDeleteWatchedDownloads = true
        )
        val seriesPrefs = mapOf("jf:show-1" to SeriesTrackPreference(audioLanguage = "jpn", subtitleLanguage = "eng"))
        val shares = listOf(
            SmbShareConfig(
                id = "s1",
                displayName = "NAS",
                host = "192.168.1.10",
                shareName = "Media",
                username = "mediauser",
                password = "super-secret-password"
            )
        )
        val folders = listOf(IndexedSmbFolder(id = "f1", shareId = "s1", folderPath = "Movies", mediaKind = "MOVIE"))
        val records = listOf(
            SmbMediaRecord(
                id = "smb:1",
                shareId = "s1",
                relativePath = "Movies\\Heat.mkv",
                fileName = "Heat.mkv",
                title = "Heat",
                mediaType = "Movie",
                positionMs = 640_000L
            )
        )

        val redactedJson = NotJustFinBackupCodec.encode(prefs, seriesPrefs, shares, folders, records, includeSmbPasswords = false)
        val decodedRedacted = NotJustFinBackupCodec.decode(redactedJson)
        assertEquals("NotJustFin", decodedRedacted.app)
        assertFalse(decodedRedacted.includesSmbPasswords)
        assertEquals("", decodedRedacted.smbShares.first().password)
        assertEquals("serif", decodedRedacted.playbackPreferences.subtitleFontKey)
        assertTrue(decodedRedacted.playbackPreferences.downloadWifiOnly)
        assertTrue(decodedRedacted.playbackPreferences.autoDeleteWatchedDownloads)
        assertEquals("jpn", decodedRedacted.seriesTrackPreferences["jf:show-1"]?.audioLanguage)
        assertEquals(640_000L, decodedRedacted.smbMediaRecords.first().positionMs)

        val withPwJson = NotJustFinBackupCodec.encode(prefs, seriesPrefs, shares, folders, records, includeSmbPasswords = true)
        val decodedWithPw = NotJustFinBackupCodec.decode(withPwJson)
        assertTrue(decodedWithPw.includesSmbPasswords)
        assertEquals("super-secret-password", decodedWithPw.smbShares.first().password)
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupCodecRejectsUnrecognizedJson() {
        NotJustFinBackupCodec.decode("""{"unrelated":true}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupCodecRejectsLegacyReelFinJson() {
        NotJustFinBackupCodec.decode("""{"schemaVersion":1,"app":"ReelFin"}""")
    }

    @Test
    fun localSubtitleMimeTypesAndLanguageCatalogIso2Mapping() {
        assertEquals("text/vtt", LocalSubtitleImporter.mimeTypeForExtension("VTT"))
        assertEquals("text/x-ssa", LocalSubtitleImporter.mimeTypeForExtension("ass"))
        assertEquals("text/x-ssa", LocalSubtitleImporter.mimeTypeForExtension("ssa"))
        assertEquals("application/x-subrip", LocalSubtitleImporter.mimeTypeForExtension("srt"))

        assertEquals("en", LanguageCatalog.toIso2("eng"))
        assertEquals("ja", LanguageCatalog.toIso2("jpn"))
        assertEquals("en", LanguageCatalog.toIso2("en-US"))
        assertEquals("it", LanguageCatalog.toIso2("ita"))
        assertNull(LanguageCatalog.toIso2("auto"))
        assertNull(LanguageCatalog.toIso2("off"))
        assertNull(LanguageCatalog.toIso2("und"))
    }

    @Test
    fun seriesTrackMemoryResolverDisambiguatesSameLanguageAndUndTracks() {
        val animeSubTracks = listOf(
            TrackMatchCandidate(index = 0, language = "eng", title = "Full Subtitles"),
            TrackMatchCandidate(index = 1, language = "eng", title = "Signs & Songs"),
            TrackMatchCandidate(index = 2, language = "jpn", title = "Japanese")
        )
        val pickedSigns = SeriesTrackMemoryResolver.findBestMatchingTrack(
            candidates = animeSubTracks,
            preferredLanguage = "eng",
            titleHint = "Signs & Songs"
        )
        assertEquals(1, pickedSigns?.index)

        val undTracks = listOf(
            TrackMatchCandidate(index = 0, language = "und", title = "Director Commentary"),
            TrackMatchCandidate(index = 1, language = "und", title = "Japanese 5.1")
        )
        val pickedUnd = SeriesTrackMemoryResolver.findBestMatchingTrack(
            candidates = undTracks,
            preferredLanguage = "und",
            titleHint = "Japanese 5.1"
        )
        assertEquals(1, pickedUnd?.index)

        // Falls back to language match if title hint isn't present on a later episode
        val pickedLangFallback = SeriesTrackMemoryResolver.findBestMatchingTrack(
            candidates = animeSubTracks,
            preferredLanguage = "jpn",
            titleHint = "Missing Title"
        )
        assertEquals(2, pickedLangFallback?.index)

        // "off" must never auto-select a subtitle track
        assertNull(
            SeriesTrackMemoryResolver.findBestMatchingTrack(
                candidates = animeSubTracks,
                preferredLanguage = "off",
                titleHint = "Signs & Songs"
            )
        )
    }

    @Test
    fun smbBackupMergePlannerRemapsShareIdsWithoutOrphaningFoldersOrRecords() {
        val existing = listOf(
            SmbShareConfig(
                id = "local-nas-uuid",
                displayName = "Living Room NAS",
                host = "nas.local",
                shareName = "Media",
                username = "guest",
                password = "local-password"
            )
        )
        val incomingShares = listOf(
            SmbShareConfig(
                id = "old-device-uuid",
                displayName = "NAS Backup",
                host = "NAS.LOCAL",
                shareName = "media",
                username = "guest",
                password = ""
            ),
            SmbShareConfig(
                id = "second-share-uuid",
                displayName = "Backup Drive",
                host = "192.168.1.50",
                shareName = "Archive",
                username = "admin",
                password = "pw2"
            )
        )
        val incomingFolders = listOf(
            IndexedSmbFolder(id = "f1", shareId = "old-device-uuid", folderPath = "Anime", mediaKind = "SERIES"),
            IndexedSmbFolder(id = "f2", shareId = "second-share-uuid", folderPath = "Movies", mediaKind = "MOVIE")
        )
        val incomingRecords = listOf(
            SmbMediaRecord(
                id = "smb:old-device-uuid:Anime\\Show\\E01.mkv",
                shareId = "old-device-uuid",
                relativePath = "Anime//Show\\\\E01.mkv",
                fileName = "E01.mkv",
                title = "Episode 1",
                mediaType = "Episode",
                positionMs = 420_000L
            ),
            SmbMediaRecord(
                id = "smb:second-share-uuid:Movies\\Test.mkv",
                shareId = "second-share-uuid",
                relativePath = "Movies\\Test.mkv",
                fileName = "Test.mkv",
                title = "Test",
                mediaType = "Movie"
            )
        )

        val merged = SmbBackupMergePlanner.merge(
            existingShares = existing,
            incomingShares = incomingShares,
            incomingFolders = incomingFolders,
            incomingRecords = incomingRecords
        )

        assertEquals(2, merged.mergedShares.size)
        assertEquals("local-nas-uuid", merged.mergedShares[0].id)
        assertEquals("local-password", merged.mergedShares[0].password)
        assertEquals("second-share-uuid", merged.mergedShares[1].id)

        assertEquals("local-nas-uuid", merged.remappedFolders[0].shareId)
        assertEquals("second-share-uuid", merged.remappedFolders[1].shareId)

        assertEquals("local-nas-uuid", merged.remappedMediaRecords[0].shareId)
        assertEquals("smb:local-nas-uuid:Anime\\Show\\E01.mkv", merged.remappedMediaRecords[0].id)
        assertEquals(420_000L, merged.remappedMediaRecords[0].positionMs)
        assertEquals("second-share-uuid", merged.remappedMediaRecords[1].shareId)
        assertEquals("smb:second-share-uuid:Movies\\Test.mkv", merged.remappedMediaRecords[1].id)
    }

    @Test
    fun smbBackupMergePlannerRemapsSharePrefixedFolderIds() {
        val existing = listOf(
            SmbShareConfig(
                id = "local-nas-uuid",
                displayName = "NAS",
                host = "192.168.1.50",
                shareName = "Media"
            )
        )
        val incomingShares = listOf(
            SmbShareConfig(
                id = "old-nas-uuid",
                displayName = "NAS Backup",
                host = "192.168.1.50",
                shareName = "Media"
            )
        )
        val incomingFolders = listOf(
            IndexedSmbFolder(id = "smb:old-nas-uuid:Movies", shareId = "old-nas-uuid", folderPath = "Movies", mediaKind = "MOVIE"),
            IndexedSmbFolder(id = "old-nas-uuid:Anime", shareId = "old-nas-uuid", folderPath = "Anime", mediaKind = "TV"),
            IndexedSmbFolder(id = "plain-uuid-folder", shareId = "old-nas-uuid", folderPath = "Shows", mediaKind = "TV")
        )

        val merged = SmbBackupMergePlanner.merge(
            existingShares = existing,
            incomingShares = incomingShares,
            incomingFolders = incomingFolders,
            incomingRecords = emptyList()
        )

        assertEquals("smb:local-nas-uuid:Movies", merged.remappedFolders[0].id)
        assertEquals("local-nas-uuid", merged.remappedFolders[0].shareId)
        assertEquals("local-nas-uuid:Anime", merged.remappedFolders[1].id)
        assertEquals("local-nas-uuid", merged.remappedFolders[1].shareId)
        assertEquals("plain-uuid-folder", merged.remappedFolders[2].id)
        assertEquals("local-nas-uuid", merged.remappedFolders[2].shareId)
    }

    @Test
    fun backupCodecRoundTripsJellyfinServersAndRedactsAccessTokensWhenExcluded() {
        val jfServers = listOf(
            BackupJellyfinServer(
                serverUrl = "https://jf.example.com",
                serverName = "Home Jellyfin",
                username = "alex",
                userId = "uid-123",
                accessToken = "super-secret-jf-token",
                deviceId = "dev-99"
            )
        )
        val redactedJson = NotJustFinBackupCodec.encode(
            playbackPreferences = PlaybackPreferences(),
            seriesTrackPreferences = emptyMap(),
            smbShares = emptyList(),
            indexedFolders = emptyList(),
            smbMediaRecords = emptyList(),
            includeSmbPasswords = false,
            jellyfinServers = jfServers
        )
        val decodedRedacted = NotJustFinBackupCodec.decode(redactedJson)
        assertEquals(1, decodedRedacted.jellyfinServers.size)
        assertEquals("https://jf.example.com", decodedRedacted.jellyfinServers[0].serverUrl)
        assertEquals("alex", decodedRedacted.jellyfinServers[0].username)
        assertEquals("", decodedRedacted.jellyfinServers[0].accessToken)

        val fullJson = NotJustFinBackupCodec.encode(
            playbackPreferences = PlaybackPreferences(),
            seriesTrackPreferences = emptyMap(),
            smbShares = emptyList(),
            indexedFolders = emptyList(),
            smbMediaRecords = emptyList(),
            includeSmbPasswords = true,
            jellyfinServers = jfServers
        )
        val decodedFull = NotJustFinBackupCodec.decode(fullJson)
        assertEquals("super-secret-jf-token", decodedFull.jellyfinServers[0].accessToken)
        assertEquals("dev-99", decodedFull.jellyfinServers[0].deviceId)
    }

    @Test
    fun encryptedBackupRoundTripsAndRejectsMissingWrongOrTamperedPayloads() {
        val prefs = PlaybackPreferences(preferredAudioLanguage = "jpn", smbWatchSyncEnabled = true)
        val shares = listOf(
            SmbShareConfig(
                id = "s1",
                displayName = "NAS",
                host = "192.168.1.20",
                shareName = "Anime",
                username = "user",
                password = "secret-nas-password"
            )
        )
        val jfServers = listOf(
            BackupJellyfinServer(
                serverUrl = "http://192.168.1.20:8096",
                serverName = "LAN Jellyfin",
                username = "user",
                userId = "u1",
                accessToken = "jf-tok-abc",
                deviceId = "d1"
            )
        )
        val encrypted = NotJustFinBackupCodec.encodeEncrypted(
            playbackPreferences = prefs,
            seriesTrackPreferences = emptyMap(),
            smbShares = shares,
            indexedFolders = emptyList(),
            smbMediaRecords = emptyList(),
            includeSmbPasswords = true,
            jellyfinServers = jfServers,
            passphrase = "correct-horse-battery-staple"
        )
        assertTrue(NotJustFinBackupCodec.isEncryptedBackup(encrypted))
        assertFalse(encrypted.contains("secret-nas-password"))
        assertFalse(encrypted.contains("jf-tok-abc"))

        val decoded = NotJustFinBackupCodec.decode(encrypted, passphrase = "correct-horse-battery-staple")
        assertEquals("secret-nas-password", decoded.smbShares.first().password)
        assertEquals("jf-tok-abc", decoded.jellyfinServers.first().accessToken)
        assertTrue(decoded.playbackPreferences.smbWatchSyncEnabled)

        var missingPassCaught = false
        try {
            NotJustFinBackupCodec.decode(encrypted, passphrase = null)
        } catch (_: BackupPassphraseRequiredException) {
            missingPassCaught = true
        }
        assertTrue(missingPassCaught)

        var wrongPassCaught = false
        try {
            NotJustFinBackupCodec.decode(encrypted, passphrase = "wrong-passphrase")
        } catch (_: IllegalArgumentException) {
            wrongPassCaught = true
        }
        assertTrue(wrongPassCaught)

        val tampered = encrypted.replaceFirst("\"ciphertext\": \"", "\"ciphertext\": \"AAAA")
        var tamperCaught = false
        try {
            NotJustFinBackupCodec.decode(tampered, passphrase = "correct-horse-battery-staple")
        } catch (_: IllegalArgumentException) {
            tamperCaught = true
        }
        assertTrue(tamperCaught)
    }

    @Test
    fun smbBackupMergePlannerUpdatesPasswordWhenIncomingProvidesOne() {
        val existing = listOf(
            SmbShareConfig(
                id = "local-id",
                displayName = "NAS",
                host = "nas.local",
                shareName = "Media",
                username = "user",
                password = "old-password"
            )
        )
        val incoming = listOf(
            SmbShareConfig(
                id = "remote-id",
                displayName = "NAS",
                host = "nas.local",
                shareName = "Media",
                username = "user",
                password = "new-password"
            )
        )
        val merged = SmbBackupMergePlanner.merge(existing, incoming, emptyList(), emptyList())
        assertEquals(1, merged.mergedShares.size)
        assertEquals("local-id", merged.mergedShares[0].id)
        assertEquals("new-password", merged.mergedShares[0].password)
    }

    @Test
    fun watchSyncCodecRoundTripsAndMergesByLastWriteWins() {
        val local = listOf(
            WatchSyncEntry(
                shareHost = "192.168.1.10",
                shareName = "Media",
                relativePath = "Anime/Show/E01.mkv",
                positionMs = 100_000L,
                durationMs = 1_400_000L,
                watched = false,
                favorite = false,
                updatedMs = 1_000L
            ),
            WatchSyncEntry(
                shareHost = "192.168.1.10",
                shareName = "Media",
                relativePath = "Movies/Heat.mkv",
                positionMs = 900_000L,
                durationMs = 10_000_000L,
                watched = false,
                favorite = true,
                updatedMs = 5_000L
            )
        )
        val remote = listOf(
            WatchSyncEntry(
                shareHost = "192.168.1.10",
                shareName = "media",
                relativePath = "Anime\\Show\\E01.mkv",
                positionMs = 1_350_000L,
                durationMs = 1_400_000L,
                watched = true,
                favorite = true,
                updatedMs = 2_000L
            ),
            WatchSyncEntry(
                shareHost = "192.168.1.10",
                shareName = "Media",
                relativePath = "Movies/Heat.mkv",
                positionMs = 200_000L,
                durationMs = 10_000_000L,
                watched = false,
                favorite = false,
                updatedMs = 3_000L
            )
        )

        val encoded = WatchSyncCodec.encode(remote, updatedAtMs = 9_999L)
        val decoded = WatchSyncCodec.decode(encoded)
        assertEquals(2, decoded.entries.size)

        val result = WatchSyncCodec.merge(local, decoded.entries)
        assertEquals(1, result.localChangedCount)
        assertEquals(1, result.remoteUpdatedCount)
        assertEquals(1, result.remoteWins.size)
        assertTrue(result.remoteWins.first().watched)
        assertEquals(1_350_000L, result.remoteWins.first().positionMs)

        val heat = result.mergedEntries.first { it.relativePath.contains("Heat") }
        assertEquals(900_000L, heat.positionMs)
        assertTrue(heat.favorite)
    }

    @Test
    fun abLoopControllerSetsSwapsClearsAndResolvesWrapAround() {
        var state = AbLoopState()
        assertFalse(state.isActive)
        assertNull(AbLoopController.resolveLoopSeekTarget(state, 5_000L))

        state = AbLoopController.setPointA(state, 10_000L)
        assertEquals(10_000L, state.startMs)
        assertFalse(state.isActive)

        state = AbLoopController.setPointB(state, 15_000L)
        assertTrue(state.isActive)
        assertNull(AbLoopController.resolveLoopSeekTarget(state, 12_000L))
        assertEquals(10_000L, AbLoopController.resolveLoopSeekTarget(state, 15_000L))
        assertEquals(10_000L, AbLoopController.resolveLoopSeekTarget(state, 18_500L))

        // Setting B before A swaps cleanly
        val swapped = AbLoopController.setPointB(AbLoopController.setPointA(AbLoopState(), 20_000L), 8_000L)
        assertTrue(swapped.isActive)
        assertEquals(8_000L, swapped.startMs)
        assertEquals(20_000L, swapped.endMs)

        // Too-short span stays inactive
        val tooShort = AbLoopController.setPointB(AbLoopController.setPointA(AbLoopState(), 10_000L), 10_200L)
        assertFalse(tooShort.isActive)

        val cleared = AbLoopController.clear()
        assertFalse(cleared.isActive)
        assertNull(cleared.startMs)
        assertNull(cleared.endMs)
    }

    @Test
    fun sleepFadeCalculatorFollowsEaseOutCurve() {
        assertEquals(1f, SleepFadeCalculator.volumeMultiplier(60_000L), 0.001f)
        assertEquals(1f, SleepFadeCalculator.volumeMultiplier(30_000L), 0.001f)
        assertEquals(0.25f, SleepFadeCalculator.volumeMultiplier(15_000L), 0.001f)
        assertEquals(0f, SleepFadeCalculator.volumeMultiplier(0L), 0.001f)
        assertEquals(0f, SleepFadeCalculator.volumeMultiplier(-5_000L), 0.001f)
    }

    @Test
    fun ambientFinishTimeFormatterHandlesSpeedAndRemainingLabels() {
        val rem1x = AmbientFinishTimeFormatter.remainingDurationMs(positionMs = 0L, durationMs = 3_600_000L, playbackSpeed = 1.0f)
        assertEquals(3_600_000L, rem1x)
        assertEquals("1h 0m left", AmbientFinishTimeFormatter.formatRemainingLabel(rem1x))

        val rem2x = AmbientFinishTimeFormatter.remainingDurationMs(positionMs = 0L, durationMs = 3_600_000L, playbackSpeed = 2.0f)
        assertEquals(1_800_000L, rem2x)
        assertEquals("30m left", AmbientFinishTimeFormatter.formatRemainingLabel(rem2x))
        assertEquals("<1m left", AmbientFinishTimeFormatter.formatRemainingLabel(0L))

        val utc = java.util.TimeZone.getTimeZone("UTC")
        val finish = AmbientFinishTimeFormatter.formatFinishClock(
            positionMs = 0L,
            durationMs = 1_800_000L,
            playbackSpeed = 1.0f,
            nowMs = 0L,
            timeZone = utc
        )
        assertTrue(finish.contains("12:30"))
    }

    @Test
    fun offlineQuotaPlannerPrunesOnlyOldestWatchedCompletedItems() {
        val entries = listOf(
            QuotaDownloadEntry("unwatched-old", sizeBytes = 400L, isCompleted = true, isWatched = false, createdMs = 100L),
            QuotaDownloadEntry("watched-old", sizeBytes = 300L, isCompleted = true, isWatched = true, createdMs = 200L),
            QuotaDownloadEntry("watched-mid", sizeBytes = 300L, isCompleted = true, isWatched = true, createdMs = 300L),
            QuotaDownloadEntry("downloading", sizeBytes = 500L, isCompleted = false, isWatched = true, createdMs = 50L)
        )
        // Unlimited cap never prunes
        assertTrue(OfflineQuotaPlanner.selectWatchedIdsToPrune(entries, storageCapBytes = 0L, incomingBytes = 1000L).isEmpty())
        // Under cap never prunes
        assertTrue(OfflineQuotaPlanner.selectWatchedIdsToPrune(entries, storageCapBytes = 1_200L, incomingBytes = 100L).isEmpty())
        // Over cap by 400 bytes prunes watched-old + watched-mid, NEVER unwatched-old or downloading
        val pruned = OfflineQuotaPlanner.selectWatchedIdsToPrune(entries, storageCapBytes = 1_000L, incomingBytes = 400L)
        assertEquals(listOf("watched-old", "watched-mid"), pruned)
    }
}
