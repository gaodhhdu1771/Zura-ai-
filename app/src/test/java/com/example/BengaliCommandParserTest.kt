package com.example

import com.example.core.model.CharacterId
import com.example.phone.BengaliCommandParser
import com.example.phone.ParsedWorkflowStep
import com.example.voice.WakeWordMonitor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BengaliCommandParserTest {

    @Test
    fun parsesExactUserYouTubeDjCommandWithoutLeakingActionWords() {
        val steps = BengaliCommandParser.parseWorkflow(
            "ইনটুব খুলে ডিজেগান বাজিয়ে সেটা ডাউনলোড করে শেয়ার করো"
        )
        assertEquals(3, steps.size)
        val first = steps[0] as ParsedWorkflowStep.PlayYouTubeSong
        assertEquals("ডিজেগান", first.query)
        assertEquals(ParsedWorkflowStep.UnsupportedYouTubeDownload, steps[1])
        assertEquals(ParsedWorkflowStep.ShareCurrentScreen, steps[2])
    }

    @Test
    fun parsesLongBanglishMultiAppChain() {
        val steps = BengaliCommandParser.parseWorkflow(
            "youtuvr open koro kore gan sarch dew diye ota dawounlod koro tar por oto sier koro tarpore home jaw facbook er analicish koro mane dekho ar ekta story dew diye tumar app e jaw giye bkash e jaw"
        )
        assertTrue("Should contain YouTube play step: $steps", steps.any { it is ParsedWorkflowStep.PlayYouTubeSong })
        assertTrue("Should contain download skip step: $steps", steps.any { it is ParsedWorkflowStep.UnsupportedYouTubeDownload })
        assertTrue("Should contain share step: $steps", steps.any { it is ParsedWorkflowStep.ShareCurrentScreen })
        assertTrue("Should contain home step: $steps", steps.any { it is ParsedWorkflowStep.GoHome })
        assertTrue("Should contain Facebook analysis step: $steps", steps.any { it is ParsedWorkflowStep.AnalyzeScreen && it.openFacebookFirst })
        assertTrue("Should contain story step: $steps", steps.any { it is ParsedWorkflowStep.OpenFacebookStory })
        assertTrue("Should contain JARA app step: $steps", steps.any { it is ParsedWorkflowStep.BringJaraToFront })
        assertTrue("Should contain bKash step: $steps", steps.any { it is ParsedWorkflowStep.OpenPaymentApp && it.alias == "bkash" })
    }

    @Test
    fun foldsFacebookOpenAndReelsIntoSingleStep() {
        val steps = BengaliCommandParser.parseWorkflow("ফেসবুক খুলে রিলস চালাও")
        assertEquals(listOf(ParsedWorkflowStep.OpenFacebookReels), steps)
    }

    @Test
    fun returnsEmptyListForNormalConversation() {
        val steps = BengaliCommandParser.parseWorkflow("তুমি কেমন আছো আজকে?")
        assertTrue("Expected empty workflow for chat, got: $steps", steps.isEmpty())
    }

    @Test
    fun wakeWordMonitorExtractsTrailingCommand() {
        val monitor = WakeWordMonitor()
        val result = monitor.detectWithCommand("হেই মায়া ইনটুব খুলে ডিজেগান বাজিয়ে সেটা ডাউনলোড করে শেয়ার করো")
        assertNotNull(result)
        assertEquals(CharacterId.MAYA, result?.first)
        assertEquals("ইনটুব খুলে ডিজেগান বাজিয়ে সেটা ডাউনলোড করে শেয়ার করো", result?.second)
    }
}
