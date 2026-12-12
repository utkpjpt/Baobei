package com.metrolist.android.streaming

import com.metrolist.shared.model.Artist
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.spotifyimport.SpotifyConnectivityManager
import com.metrolist.shared.streaming.CryptoCompat
import com.metrolist.shared.streaming.JioSaavnClient
import com.metrolist.shared.streaming.TidalStreamClient
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class JvmCryptoAndResolverTest {
    private val originalFlac = Settings.shared.flacLosslessStreaming
    private val originalTidal = Settings.shared.tidalStreamingEnabled
    private val originalTidalUrl = Settings.shared.tidalServerUrl

    @After
    fun restore() {
        Settings.shared.flacLosslessStreaming = originalFlac
        Settings.shared.tidalStreamingEnabled = originalTidal
        Settings.shared.tidalServerUrl = originalTidalUrl
    }

    @Test
    fun jioSaavnDesDecryptionUpgradesToHttpsAnd320Kbps() {
        val rawUrl = "http://aac.saavncdn.com/123/abcde_96.mp4"
        val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec("38346591".encodeToByteArray(), "DES"))
        val encryptedB64 = Base64.getEncoder().encodeToString(cipher.doFinal(rawUrl.encodeToByteArray()))

        val decrypted320 = JioSaavnClient.decrypt320Url(encryptedB64)
        assertEquals("https://aac.saavncdn.com/123/abcde_320.mp4", decrypted320)

        val candidates = JioSaavnClient.buildCandidateUrls(encryptedB64, prefer320 = true)
        assertEquals(
            listOf(
                "https://aac.saavncdn.com/123/abcde_320.mp4" to 320_000,
                "https://aac.saavncdn.com/123/abcde_160.mp4" to 160_000,
                "https://aac.saavncdn.com/123/abcde_96.mp4" to 96_000,
            ),
            candidates,
        )
    }

    @Test
    fun tidalStreamClientRespectsFlacAndTidalToggles() =
        runBlocking {
            val song =
                SongItem(
                    id = "test_vid",
                    title = "Midnight City",
                    artists = listOf(Artist(id = null, name = "M83")),
                    duration = 243L,
                )
            Settings.shared.tidalServerUrl = "https://127.0.0.1:9"

            Settings.shared.flacLosslessStreaming = false
            Settings.shared.tidalStreamingEnabled = true
            assertNull(TidalStreamClient.resolve(song, preferLossless = true))

            Settings.shared.flacLosslessStreaming = true
            Settings.shared.tidalStreamingEnabled = false
            assertNull(TidalStreamClient.resolve(song, preferLossless = true))
        }

    @Test
    fun hmacSha1MatchesJvmMac() {
        val key = "secret_key".encodeToByteArray()
        val data = "sample_payload".encodeToByteArray()
        val expected =
            Mac.getInstance("HmacSHA1").run {
                init(SecretKeySpec(key, "HmacSHA1"))
                doFinal(data)
            }
        assertArrayEquals(expected, CryptoCompat.hmacSha1(key, data))
    }

    @Test
    fun spotifyDateParserHandlesHttpDateHeader() {
        val parsed = SpotifyConnectivityManager.parseHttpDateSeconds("Sat, 12 Dec 2026 14:10:00 GMT")
        assertEquals(1797084600L, parsed)
    }
}
