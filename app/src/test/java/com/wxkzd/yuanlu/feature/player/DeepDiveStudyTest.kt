package com.wxkzd.yuanlu.feature.player

import com.wxkzd.yuanlu.domain.model.DeepDiveSentenceSource
import com.wxkzd.yuanlu.domain.model.DictDefinition
import com.wxkzd.yuanlu.domain.model.DictEntry
import com.wxkzd.yuanlu.feature.sentence.SentenceCenter
import com.wxkzd.yuanlu.feature.vocabulary.WordLookupController
import com.wxkzd.yuanlu.feature.vocabulary.WordSheetState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepDiveStudyTest {

    @Test
    fun wordRegex_matchesHyphenatedAndContractionWordsWithoutPunctuation() {
        val sentence = "I grew up in a really summer-centric beach town, you know, I'm trying."
        val words = DEEP_DIVE_WORD_REGEX.findAll(sentence).map { it.value }.toList()
        assertEquals(
            listOf("I", "grew", "up", "in", "a", "really", "summer-centric", "beach", "town", "you", "know", "I'm", "trying"),
            words
        )
    }

    @Test
    fun deepDiveSentenceKey_distinguishesSingleCueAndCrossCueRange() {
        val singleCue = DeepDiveSentenceSource(subtitleId = 42, startTime = 12.3, endTime = 16.8)
        assertEquals("cue-42", deepDiveSentenceKey(singleCue, "Hello world."))

        val crossCue = DeepDiveSentenceSource(subtitleId = null, startTime = 12.345, endTime = 19.876)
        assertEquals(
            SentenceCenter.rangeKey(12.345, 19.876, "Hello world."),
            deepDiveSentenceKey(crossCue, "Hello world.")
        )
    }

    @Test
    fun pronunciationUrl_encodesMultiWordPhraseAndAccentType() {
        assertEquals(
            "https://dict.youdao.com/dictvoice?audio=seasonal+affective+disorder&type=1",
            DeepDiveAudioPlayer.pronunciationUrl("seasonal affective disorder", "UK")
        )
        assertEquals(
            "https://dict.youdao.com/dictvoice?audio=tough+it+out&type=2",
            DeepDiveAudioPlayer.pronunciationUrl("tough it out", "US")
        )
    }

    @Test
    fun normalizeWordKey_normalizesCaseWhitespaceAndCurlyApostrophe() {
        assertEquals("i'm", WordLookupController.normalizeWordKey("  I’m "))
        assertEquals("summer-centric", WordLookupController.normalizeWordKey("Summer-Centric"))
    }

    @Test
    fun wordSheetState_canSave_enforcesRequireDefinitionOnlyWhenRequested() {
        val emptyEntry = DictEntry(word = "foo", definitions = emptyList())
        val validEntry = DictEntry(
            word = "foo",
            definitions = listOf(DictDefinition(pos = "n.", meaningCn = "示例释义"))
        )

        val requiredLoading = WordSheetState("foo", "", "", 0, entry = null, isLoading = true, requireDefinition = true)
        assertFalse(requiredLoading.canSave)

        val requiredEmpty = WordSheetState("foo", "", "", 0, entry = emptyEntry, isLoading = false, requireDefinition = true)
        assertFalse(requiredEmpty.canSave)

        val requiredValid = WordSheetState("foo", "", "", 0, entry = validEntry, isLoading = false, requireDefinition = true)
        assertTrue(requiredValid.canSave)

        val optionalEmpty = WordSheetState("foo", "", "", 0, entry = emptyEntry, isLoading = false, requireDefinition = false)
        assertTrue(optionalEmpty.canSave)
    }
}
