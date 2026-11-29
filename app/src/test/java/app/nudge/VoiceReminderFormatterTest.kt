package app.nudge

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceReminderFormatterTest {
    @Test fun removesPromptWordsAndKeepsTheFullSentence() {
        assertEquals("buy milk and phone charger", VoiceReminderFormatter.compact("Please remind me to buy milk and phone charger"))
    }

    @Test fun keepsShortReminderAndPunctuationClean() {
        assertEquals("Phone in peace pod", VoiceReminderFormatter.compact("Phone in peace pod."))
    }
}
