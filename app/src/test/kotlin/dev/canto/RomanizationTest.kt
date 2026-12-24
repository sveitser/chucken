package dev.canto

import java.text.Normalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RomanizationTest {
    @Test
    fun convertsJyutpingToYale() {
        val expected = mapOf(
            "lok6" to "lohk", "jyu5" to "yúh", "laa3" to "la", "keoi5" to "kéuih", "zung6" to "juhng",
            "mei6" to "meih", "lai4" to "làih", "hai2" to "hái", "bin1" to "bīn", "dou6" to "douh",
            "nei5" to "néih", "zou6" to "jouh", "gan2" to "gán", "mat1" to "māt", "je5" to "yéh",
            "ze1" to "jē", "jyut6" to "yuht", "gwong2" to "gwóng", "waa2" to "wá", "hoeng1" to "hēung",
            "ceot1" to "chēut", "syu1" to "syū", "caan1" to "chāan", "m4" to "m̀h", "ng5" to "ńgh", "ngo5" to "ngóh",
        )
        for ((jyutping, yale) in expected) {
            assertEquals(jyutping, Normalizer.normalize(yale, Normalizer.Form.NFC), Romanization.toYale(jyutping))
        }
        assertEquals("hello", Romanization.toYale("hello"))
    }

    @Test
    fun pairsCharactersWithReadings() {
        assertEquals(
            listOf(Syllable("喺", "hai2"), Syllable("邊", "bin1"), Syllable("度", "dou6")),
            Romanization.align("喺邊度？", "hai2 bin1 dou6", yale = false),
        )
        assertEquals(
            listOf(Syllable("0", "ling4"), Syllable("傾", "king1")),
            Romanization.align("0傾", "ling4 king1", yale = false),
        )
        assertEquals(
            listOf(Syllable("好", "hou2"), Syllable("dope", "")),
            Romanization.align("好dope", "hou2", yale = false),
        )
        // Lift is written with a character outside the basic plane.
        assertEquals(listOf(Syllable("𨋢", "lip1")), Romanization.align("𨋢", "lip1", yale = false))
    }

    @Test
    fun refusesMismatchedReadings() {
        assertNull(Romanization.align("你好", "nei5", yale = false))
        assertNull(Romanization.align("你好", "", yale = false))
    }

    @Test
    fun tellsTheVoiceWhichGamIsMeant() {
        assertEquals("噉又係", Romanization.spoken("咁又係", "gam2 jau6 hai6"))
        assertEquals("咁多人嘅？", Romanization.spoken("咁多人嘅？", "gam3 do1 jan4 ge3"))
        assertEquals("噉，咁貴？", Romanization.spoken("咁，咁貴？", "gam2 gam3 gwai3"))
        assertEquals("咁", Romanization.spoken("咁", ""))
    }
}
