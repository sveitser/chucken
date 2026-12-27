package dev.canto

import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import io.ktor.client.plugins.websocket.WebSockets
import org.khronos.webgl.Int8Array
import org.khronos.webgl.Uint8Array

@JsModule("@noble/hashes/sha2.js")
private external object Sha2 {
    val sha256: dynamic
}

@JsModule("@noble/hashes/hmac.js")
private external object Hmac {
    val hmac: dynamic
}

@JsModule("@noble/hashes/utils.js")
private external object Utils {
    fun randomBytes(size: Int): Uint8Array
}

@JsModule("@noble/ciphers/aes.js")
private external object Aes {
    fun gcm(key: Uint8Array, nonce: Uint8Array, about: Uint8Array): dynamic
}

@JsModule("@noble/curves/secp256k1.js")
private external object Curve {
    val schnorr: dynamic
}

@JsModule("fflate")
private external object Fflate {
    fun zlibSync(bytes: Uint8Array): Uint8Array
    fun unzlibSync(bytes: Uint8Array): Uint8Array
}

/** Both are views of the same bytes. */
private val ByteArray.js: Uint8Array get() = unsafeCast<Int8Array>().run { Uint8Array(buffer, byteOffset, length) }
private val Uint8Array.kt: ByteArray get() = Int8Array(buffer, byteOffset, length).unsafeCast<ByteArray>()

internal actual fun randomBytes(size: Int) = Utils.randomBytes(size).kt

internal actual fun sha256(bytes: ByteArray) = Sha2.sha256(bytes.js).unsafeCast<Uint8Array>().kt

internal actual fun hmacSha256(key: ByteArray, bytes: ByteArray) = Hmac.hmac(Sha2.sha256, key.js, bytes.js).unsafeCast<Uint8Array>().kt

internal actual fun encrypt(key: ByteArray, nonce: ByteArray, text: ByteArray, about: ByteArray) =
    Aes.gcm(key.js, nonce.js, about.js).encrypt(text.js).unsafeCast<Uint8Array>().kt

internal actual fun decrypt(key: ByteArray, nonce: ByteArray, sealed: ByteArray, about: ByteArray): ByteArray? = try {
    Aes.gcm(key.js, nonce.js, about.js).decrypt(sealed.js).unsafeCast<Uint8Array>().kt
} catch (_: Throwable) {
    null
}

internal actual fun publicKey(secret: ByteArray) = Curve.schnorr.getPublicKey(secret.js).unsafeCast<Uint8Array>().kt

internal actual fun sign(hash: ByteArray, secret: ByteArray) = Curve.schnorr.sign(hash.js, secret.js).unsafeCast<Uint8Array>().kt

internal actual fun deflate(bytes: ByteArray) = Fflate.zlibSync(bytes.js).kt

internal actual fun inflate(bytes: ByteArray) = Fflate.unzlibSync(bytes.js).kt

internal actual fun webClient() = HttpClient(Js) { install(WebSockets) }
