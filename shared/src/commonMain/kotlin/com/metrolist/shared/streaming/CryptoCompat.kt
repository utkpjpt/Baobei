/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.streaming

/**
 * Cross-platform cryptographic primitives required by Stash streaming & Spotify connectivity.
 */
expect object CryptoCompat {
    /**
     * Decrypts a Base64-encoded DES-ECB/PKCS5-padded ciphertext using an 8-byte UTF-8 key.
     * Used for JioSaavn encrypted media URLs.
     */
    fun decryptDesEcbBase64(
        base64Ciphertext: String,
        keyUtf8: String,
    ): String?

    /**
     * Computes HMAC-SHA1 over [data] using [key].
     * Used for Spotify Web Player TOTP authentication.
     */
    fun hmacSha1(
        key: ByteArray,
        data: ByteArray,
    ): ByteArray

    /**
     * Computes HMAC-SHA256 over [data] using [key].
     * Used for Stash BitChord lossless relay request signing.
     */
    fun hmacSha256(
        key: ByteArray,
        data: ByteArray,
    ): ByteArray
}
