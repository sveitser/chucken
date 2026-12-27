package dev.canto

import fr.acinq.secp256k1.Secp256k1
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.WebSockets
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.DeflaterInputStream
import java.util.zip.InflaterInputStream
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private val random = SecureRandom()

internal actual fun randomBytes(size: Int) = ByteArray(size).also(random::nextBytes)

internal actual fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

internal actual fun hmacSha256(key: ByteArray, bytes: ByteArray): ByteArray =
    Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(bytes)

private fun aes(mode: Int, key: ByteArray, nonce: ByteArray, about: ByteArray) = Cipher.getInstance("AES/GCM/NoPadding").apply {
    init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
    updateAAD(about)
}

internal actual fun encrypt(key: ByteArray, nonce: ByteArray, text: ByteArray, about: ByteArray): ByteArray =
    aes(Cipher.ENCRYPT_MODE, key, nonce, about).doFinal(text)

internal actual fun decrypt(key: ByteArray, nonce: ByteArray, sealed: ByteArray, about: ByteArray): ByteArray? = try {
    aes(Cipher.DECRYPT_MODE, key, nonce, about).doFinal(sealed)
} catch (_: GeneralSecurityException) {
    null
}

/** Without the first byte, which only says that it is compressed. */
internal actual fun publicKey(secret: ByteArray): ByteArray = Secp256k1.pubKeyCompress(Secp256k1.pubkeyCreate(secret)).copyOfRange(1, 33)

internal actual fun sign(hash: ByteArray, secret: ByteArray): ByteArray = Secp256k1.signSchnorr(hash, secret, randomBytes(32))

internal actual fun deflate(bytes: ByteArray): ByteArray = DeflaterInputStream(bytes.inputStream()).use { it.readBytes() }

internal actual fun inflate(bytes: ByteArray): ByteArray = InflaterInputStream(bytes.inputStream()).use { it.readBytes() }

internal actual fun webClient() = HttpClient(OkHttp) { install(WebSockets) }
