package dev.canto

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.Test

class RomanizationTest {
    @Test
    fun convertsJyutpingToYale() {
        val expected = mapOf(
            "lok6" to "lohk", "jyu5" to "yúh", "laa3" to "la", "keoi5" to "kéuih", "zung6" to "juhng",
            "mei6" to "meih", "lai4" to "làih", "hai2" to "hái", "bin1" to "bīn", "dou6" to "douh",
            "nei5" to "néih", "zou6" to "jouh", "gan2" to "gán", "mat1" to "māt", "je5" to "yéh",
            "ze1" to "jē", "jyut6" to "yuht", "gwong2" to "gwóng", "waa2" to "wá", "hoeng1" to "hēung",
            "ceot1" to "chēut", "syu1" to "syū", "caan1" to "chāan", "m4" to "m̀h", "ng5" to "ńgh", "ngo5" to "ngóh", "hng6" to "hngh",
        )
        for ((jyutping, yale) in expected) {
            assertEquals(yale, Romanization.toYale(jyutping), jyutping)
        }
        assertEquals("hello", Romanization.toYale("hello"))
    }

    @Test
    fun pairsCharactersWithReadings() {
        assertEquals(
            listOf(Syllable("喺", "hai2", "hai"), Syllable("邊", "bin1", "bin"), Syllable("度", "dou6", "dou")),
            Romanization.align("喺邊度？", "hai2 bin1 dou6", yale = false),
        )
        assertEquals(
            listOf(Syllable("0", "ling4", "ling"), Syllable("傾", "king1", "king")),
            Romanization.align("0傾", "ling4 king1", yale = false),
        )
        assertEquals(
            listOf(Syllable("好", "hou2", "hou"), Syllable("dope", "")),
            Romanization.align("好dope", "hou2", yale = false),
        )
        // Lift is written with a character outside the basic plane.
        assertEquals(listOf(Syllable("𨋢", "lip1", "lip")), Romanization.align("𨋢", "lip1", yale = false))
    }

    @Test
    fun refusesMismatchedReadings() {
        assertNull(Romanization.align("你好", "nei5", yale = false))
        assertNull(Romanization.align("你好", "", yale = false))
    }

    @Test
    fun findsTheTonesOfCantonese() {
        assertEquals(listOf(4, 1, null), Romanization.tones("0傾，dope", "ling4 king1"))
        assertNull(Romanization.tones("你好", "nei5"))
    }

    @Test
    fun findsTheTonesOfMandarin() {
        fun check(text: String, pinyin: String, vararg tones: Int?) = assertEquals(tones.toList(), Romanization.mandarinTones(text, pinyin), text)
        check("你们多久没喝早茶了？", "nǐmen duōjiǔ méi hē zǎochá le?", 3, 0, 1, 3, 2, 1, 3, 2, 0)
        check("等会儿", "děng huìr", 3, 4, 4)
        check("一点儿。那儿呢？", "yìdiǎnr. nàr ne?", 4, 3, 3, 4, 4, 0)
        check("女儿二十", "nǚ'ér èrshí", 3, 2, 4, 2)
        check("平安，西安，偶尔", "Píng'ān, Xī'ān, ǒu'ěr", 2, 1, 1, 1, 3, 3)
        check("翻过反感，绿色", "fānguò fǎngǎn, lǜsè", 1, 4, 3, 3, 4, 4)
        check("用WhatsApp找他", "yòng WhatsApp zhǎo tā", 4, null, 3, 1)
        check("10个T恤，3号", "10 gè T xù, sān hào", null, null, 4, null, 4, 1, 4)
        check("侵略", "qīnlüè", 1, 4)
        check("嗯，我爱你", "ńg, wǒ ài nǐ", 2, 3, 4, 3)
        // As Android writes it.
        check("他在这儿，绿的。", "tā zài zhè ér， lǜ de。", 1, 4, 4, 2, 4, 0)
        for (wrong in listOf("", "nǐ", "nǐ hǎo ma", "hello")) assertNull(Romanization.mandarinTones("你好", wrong), wrong)
        assertNull(Romanization.mandarinTones("OK吗", "hǎo ma"))
    }

    @Test
    fun tellsTheVoiceWhichGamIsMeant() {
        assertEquals("噉又係", Romanization.spoken("咁又係", "gam2 jau6 hai6"))
        assertEquals("咁多人嘅？", Romanization.spoken("咁多人嘅？", "gam3 do1 jan4 ge3"))
        assertEquals("噉，咁貴？", Romanization.spoken("咁，咁貴？", "gam2 gam3 gwai3"))
        assertEquals("咁", Romanization.spoken("咁", ""))
    }
}
