package dev.canto

import fr.acinq.secp256k1.Secp256k1
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Relays throw away what is not signed as Nostr says. */
class SignatureTest {
    @Test
    fun signsAsNostrSays() {
        val note = Keys(Keys.random()).seal("a.new", "text", 5)
        val signed = """[0,"${note.pubkey}",5,30078,[["d","${note.name}"]],"${note.content}"]"""
        assertEquals(note.id, sha256(signed.encodeToByteArray()).toHexString())
        assertTrue(Secp256k1.verifySchnorr(note.sig.hexToByteArray(), note.id.hexToByteArray(), note.pubkey.hexToByteArray()))
    }
}
