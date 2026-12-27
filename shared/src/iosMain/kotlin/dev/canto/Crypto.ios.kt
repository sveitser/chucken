package dev.canto

import dev.whyoleg.cryptography.BinarySize.Companion.bits
import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import dev.whyoleg.cryptography.algorithms.HMAC
import dev.whyoleg.cryptography.algorithms.SHA256
import dev.whyoleg.cryptography.random.CryptographyRandom
import fr.acinq.secp256k1.Secp256k1
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.websocket.WebSockets
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSDataCompressionAlgorithmZlib
import platform.Foundation.compressedDataUsingAlgorithm
import platform.Foundation.create
import platform.Foundation.decompressedDataUsingAlgorithm
import platform.posix.memcpy

internal actual fun randomBytes(size: Int) = CryptographyRandom.nextBytes(size)

internal actual fun sha256(bytes: ByteArray) = CryptographyProvider.Default.get(SHA256).hasher().hashBlocking(bytes)

internal actual fun hmacSha256(key: ByteArray, bytes: ByteArray) =
    CryptographyProvider.Default.get(HMAC).keyDecoder(SHA256).decodeFromByteArrayBlocking(HMAC.Key.Format.RAW, key).signatureGenerator().generateSignatureBlocking(bytes)

private fun aes(key: ByteArray) =
    CryptographyProvider.Default.get(AES.GCM).keyDecoder().decodeFromByteArrayBlocking(AES.Key.Format.RAW, key).cipher(128.bits)

@OptIn(DelicateCryptographyApi::class)
internal actual fun encrypt(key: ByteArray, nonce: ByteArray, text: ByteArray, about: ByteArray) = aes(key).encryptWithIvBlocking(nonce, text, about)

@OptIn(DelicateCryptographyApi::class)
internal actual fun decrypt(key: ByteArray, nonce: ByteArray, sealed: ByteArray, about: ByteArray): ByteArray? = try {
    aes(key).decryptWithIvBlocking(nonce, sealed, about)
} catch (_: Exception) {
    null
}

/** Without the first byte, which only says that it is compressed. */
internal actual fun publicKey(secret: ByteArray) = Secp256k1.pubKeyCompress(Secp256k1.pubkeyCreate(secret)).copyOfRange(1, 33)

internal actual fun sign(hash: ByteArray, secret: ByteArray) = Secp256k1.signSchnorr(hash, secret, randomBytes(32))

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ByteArray.data(): NSData = usePinned { NSData.create(bytes = if (isEmpty()) null else it.addressOf(0), length = size.convert()) }

@OptIn(ExperimentalForeignApi::class)
private fun NSData.copied() = ByteArray(length.toInt()).also { copy ->
    if (copy.isNotEmpty()) copy.usePinned { memcpy(it.addressOf(0), bytes, length) }
}

/** Apple leaves out what zlib has around it: two bytes before, and a checksum after, which is not looked at as the encryption has its own. */
@OptIn(ExperimentalForeignApi::class)
internal actual fun deflate(bytes: ByteArray): ByteArray {
    val body = bytes.data().compressedDataUsingAlgorithm(NSDataCompressionAlgorithmZlib, null)!!.copied()
    var a = 1
    var b = 0
    for (byte in bytes) {
        a = (a + (byte.toInt() and 0xff)) % 65_521
        b = (b + a) % 65_521
    }
    return byteArrayOf(0x78, 0x9c.toByte()) + body + byteArrayOf((b shr 8).toByte(), b.toByte(), (a shr 8).toByte(), a.toByte())
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun inflate(bytes: ByteArray): ByteArray =
    checkNotNull(bytes.copyOfRange(2, bytes.size - 4).data().decompressedDataUsingAlgorithm(NSDataCompressionAlgorithmZlib, null)).copied()

internal actual fun webClient() = HttpClient(Darwin) { install(WebSockets) }
