/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.streaming

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreCrypto.CCCrypt
import platform.CoreCrypto.CCHmac
import platform.CoreCrypto.CC_SHA1_DIGEST_LENGTH
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.CoreCrypto.kCCAlgorithmDES
import platform.CoreCrypto.kCCDecrypt
import platform.CoreCrypto.kCCHmacAlgSHA1
import platform.CoreCrypto.kCCHmacAlgSHA256
import platform.CoreCrypto.kCCOptionECBMode
import platform.CoreCrypto.kCCOptionPKCS7Padding
import platform.CoreCrypto.kCCSuccess
import platform.posix.size_tVar
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@OptIn(ExperimentalForeignApi::class, ExperimentalEncodingApi::class)
actual object CryptoCompat {
    actual fun decryptDesEcbBase64(
        base64Ciphertext: String,
        keyUtf8: String,
    ): String? =
        runCatching {
            val cipherBytes = Base64.decode(base64Ciphertext.trim())
            val keyBytes = keyUtf8.encodeToByteArray()
            if (cipherBytes.isEmpty() || keyBytes.size < 8) return null
            val outBuffer = ByteArray(cipherBytes.size + 16)
            memScoped {
                val moved = alloc<size_tVar>()
                val status =
                    cipherBytes.usePinned { pinnedIn ->
                        keyBytes.usePinned { pinnedKey ->
                            outBuffer.usePinned { pinnedOut ->
                                CCCrypt(
                                    op = kCCDecrypt,
                                    alg = kCCAlgorithmDES,
                                    options = kCCOptionECBMode or kCCOptionPKCS7Padding,
                                    key = pinnedKey.addressOf(0),
                                    keyLength = 8uL,
                                    iv = null,
                                    dataIn = pinnedIn.addressOf(0),
                                    dataInLength = cipherBytes.size.toULong(),
                                    dataOut = pinnedOut.addressOf(0),
                                    dataOutAvailable = outBuffer.size.toULong(),
                                    dataOutMoved = moved.ptr,
                                )
                            }
                        }
                    }
                if (status != kCCSuccess) return null
                outBuffer.decodeToString(0, moved.value.toInt())
            }
        }.getOrNull()

    actual fun hmacSha1(
        key: ByteArray,
        data: ByteArray,
    ): ByteArray {
        val result = ByteArray(CC_SHA1_DIGEST_LENGTH)
        key.usePinned { pinnedKey ->
            data.usePinned { pinnedData ->
                result.usePinned { pinnedResult ->
                    CCHmac(
                        algorithm = kCCHmacAlgSHA1,
                        key = if (key.isEmpty()) null else pinnedKey.addressOf(0),
                        keyLength = key.size.toULong(),
                        data = if (data.isEmpty()) null else pinnedData.addressOf(0),
                        dataLength = data.size.toULong(),
                        macOut = pinnedResult.addressOf(0),
                    )
                }
            }
        }
        return result
    }

    actual fun hmacSha256(
        key: ByteArray,
        data: ByteArray,
    ): ByteArray {
        val result = ByteArray(CC_SHA256_DIGEST_LENGTH)
        key.usePinned { pinnedKey ->
            data.usePinned { pinnedData ->
                result.usePinned { pinnedResult ->
                    CCHmac(
                        algorithm = kCCHmacAlgSHA256,
                        key = if (key.isEmpty()) null else pinnedKey.addressOf(0),
                        keyLength = key.size.toULong(),
                        data = if (data.isEmpty()) null else pinnedData.addressOf(0),
                        dataLength = data.size.toULong(),
                        macOut = pinnedResult.addressOf(0),
                    )
                }
            }
        }
        return result
    }
}
