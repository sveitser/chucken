package dev.canto

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeakerTest {
    @Test
    fun recognisesLocalesUnderAnyCode() {
        fun lang(tag: String) = Speaker.langOf(Locale.forLanguageTag(tag))
        assertEquals(Lang.Cantonese, lang("yue-HK"))
        assertEquals(Lang.Cantonese, lang("zh-HK"))
        assertEquals(Lang.Mandarin, lang("zh-CN"))
        assertEquals(Lang.Mandarin, lang("cmn-CN"))
        assertEquals(Lang.Mandarin, lang("cmn-TW"))
        assertNull(lang("ja-JP"))
        // Google reports three-letter codes.
        assertEquals(Lang.Cantonese, Speaker.langOf(Locale.of("zho", "HKG")))
        assertEquals(Lang.Mandarin, Speaker.langOf(Locale.of("zho", "CHN")))
    }

    @Test
    fun fallsBackWhenTheChosenVoiceIsGone() {
        val local = VoiceOption("a", "Voice 1", network = false, installed = true)
        val missing = VoiceOption("b", "Voice 2", network = false, installed = false)
        val online = VoiceOption("c", "Voice 3", network = true, installed = true)
        val all = listOf(local, missing, online)
        assertEquals(online, Speaker.pick(all, "c"))
        assertEquals(local, Speaker.pick(all, "b"))
        assertEquals(local, Speaker.pick(all, null))
        assertNull(Speaker.pick(listOf(missing), "b"))
    }
}
