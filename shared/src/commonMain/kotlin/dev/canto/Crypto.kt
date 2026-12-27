package dev.canto

import io.ktor.client.HttpClient

// Everything is from libraries that are made for it: Java's and libsecp256k1 on Android, Apple's and libsecp256k1 on iOS, noble on the web.

internal expect fun randomBytes(size: Int): ByteArray

internal expect fun sha256(bytes: ByteArray): ByteArray

internal expect fun hmacSha256(key: ByteArray, bytes: ByteArray): ByteArray

/** AES-256-GCM. [about] is not in the result, but has to be the same to [decrypt] it. */
internal expect fun encrypt(key: ByteArray, nonce: ByteArray, text: ByteArray, about: ByteArray): ByteArray

/** Null if anything of it was changed, or the key is another. */
internal expect fun decrypt(key: ByteArray, nonce: ByteArray, sealed: ByteArray, about: ByteArray): ByteArray?

/** Of BIP 340, as Nostr has them. */
internal expect fun publicKey(secret: ByteArray): ByteArray

internal expect fun sign(hash: ByteArray, secret: ByteArray): ByteArray

/** In the format of zlib. */
internal expect fun deflate(bytes: ByteArray): ByteArray

/** Throws anything if it is not in that format. */
internal expect fun inflate(bytes: ByteArray): ByteArray

/** With WebSockets. */
internal expect fun webClient(): HttpClient
