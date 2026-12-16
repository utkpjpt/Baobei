package com.metrolist.shared.streaming

import com.metrolist.shared.ai.AiDjSetBuilder
import com.metrolist.shared.playback.automix.DjSetOrderer
import com.metrolist.shared.playback.automix.DjSetTrackFeatures
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.spotifyimport.SpotifyConnectivityManager
import com.metrolist.shared.spotifyimport.SpotifyTotp
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import com.russhwolf.settings.MapSettings
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalEncodingApi::class)
class StashStreamingAndDjSetTest {
    private var previousSettings: Settings? = null

    @BeforeTest
    fun setUp() {
        previousSettings = Settings.sharedOverrideForTest()
        Settings.replaceSharedForTest(Settings(MapSettings()))
    }

    @AfterTest
    fun restoreSettings() {
        Settings.replaceSharedForTest(previousSettings)
    }

    @Test
    fun addonRegistryNormalizesAndOrdersAddons() {
        Settings.shared.addonsJson = "[]"
        val first = StashAddonEntry(baseUrl = "https://tidal.example.org/", name = "Tidal Mirror", capabilities = listOf("lossless", "flac"))
        val second = StashAddonEntry(baseUrl = "edge.example.org", name = "Edge Relay", capabilities = listOf("aac"))

        AddonRegistry.upsertAddon(first)
        val afterSecond = AddonRegistry.upsertAddon(second)
        assertEquals(2, afterSecond.size)
        assertEquals("https://tidal.example.org", afterSecond[0].baseUrl)
        assertEquals("https://edge.example.org", afterSecond[1].baseUrl)
        assertTrue(afterSecond[0].supportsLossless)
        assertFalse(afterSecond[1].supportsLossless)

        val moved = AddonRegistry.moveAddon("https://edge.example.org", -1)
        assertEquals("https://edge.example.org", moved[0].baseUrl)

        val toggled = AddonRegistry.setAddonEnabled("https://edge.example.org", false)
        assertFalse(toggled[0].enabled)

        val removed = AddonRegistry.removeAddon("https://edge.example.org")
        assertEquals(1, removed.size)
    }

    @Test
    fun defaultPlayOrderUsesStandardSourcesWithoutFlac() {
        Settings.shared.streamPlayOrderJson = ""
        assertEquals(
            listOf(AddonRegistry.SOURCE_JIOSAAVN, AddonRegistry.SOURCE_YOUTUBE),
            AddonRegistry.loadPlayOrder(),
        )
    }

    @Test
    fun jioSaavnNormalizesAndScoresCandidatesAccurately() {
        val clean = JioSaavnClient.normalizeText("Blinding Lights (feat. Someone) &amp; Remix")
        assertEquals("blinding lights remix", clean)

        val exactScore =
            JioSaavnClient.scoreCandidate(
                targetTitle = "blinding lights",
                targetArtists = listOf("the weeknd"),
                targetDuration = 200L,
                candTitle = "blinding lights",
                candArtist = "the weeknd",
                candDuration = 201L,
            )
        val mismatchDurationScore =
            JioSaavnClient.scoreCandidate(
                targetTitle = "blinding lights",
                targetArtists = listOf("the weeknd"),
                targetDuration = 200L,
                candTitle = "blinding lights",
                candArtist = "the weeknd",
                candDuration = 450L,
            )
        assertTrue(exactScore > 0.8)
        assertTrue(exactScore > mismatchDurationScore)
    }

    @Test
    fun spotifyTotpAndCookieHelpersWorkDeterministically() {
        val code1 = SpotifyTotp.generate(1_760_000_000L)
        val code2 = SpotifyTotp.generate(1_760_000_000L)
        assertEquals(6, code1.length)
        assertTrue(code1.all { it.isDigit() })
        assertEquals(code1, code2)

        assertEquals(
            "AQA123_cookie",
            SpotifyConnectivityManager.extractSpDcValue("sp_t=foo; sp_dc=AQA123_cookie; path=/"),
        )
        assertEquals(
            "raw_token_value",
            SpotifyConnectivityManager.extractSpDcValue("  \"raw_token_value\"  "),
        )

        val payloadJson = """{"sub":"utkarsh_test_user"}"""
        val encodedPayload = Base64.UrlSafe.encode(payloadJson.encodeToByteArray()).trimEnd('=')
        assertEquals(
            "utkarsh_test_user",
            SpotifyConnectivityManager.extractUsernameFromJwt("hdr.$encodedPayload.sig"),
        )
        assertNull(SpotifyConnectivityManager.extractUsernameFromJwt("not_a_jwt"))
    }

    @Test
    fun djSetOrdererCreatesConcertArcAndPreservesAllTracks() {
        val tracks =
            listOf(
                DjSetTrackFeatures(id = "t1", energy = 0.92f),
                DjSetTrackFeatures(id = "t2", energy = 0.45f),
                DjSetTrackFeatures(id = "t3", energy = 0.68f),
                DjSetTrackFeatures(id = "t4", energy = 0.80f),
                DjSetTrackFeatures(id = "t5", energy = 0.55f),
            )
        val ordered = DjSetOrderer.order(tracks)
        assertEquals(tracks.size, ordered.size)
        assertEquals(tracks.map { it.id }.toSet(), ordered.toSet())
    }

    @Test
    fun aiDjSetBuilderParsesPromptSearchQueriesCleanly() {
        val queries = AiDjSetBuilder.buildPromptSearchQueries("Make a high energy late night synthwave set")
        assertTrue(queries.isNotEmpty())
        assertTrue(queries.any { it.contains("synthwave", ignoreCase = true) })
    }
}
