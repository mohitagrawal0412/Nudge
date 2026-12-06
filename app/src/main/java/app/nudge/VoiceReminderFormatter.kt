package app.nudge

import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SuggestionsInfo
import java.util.Locale

object VoiceReminderFormatter {
    private val removablePrefixes = listOf(
        "could you remind me to", "remind me to", "don't forget to", "do not forget to",
        "remember to", "i need to", "i have to", "please"
    )

    fun compact(spoken: String): String {
        var cleaned = spoken.trim().replace(Regex("[.!?,;:]+$"), "")
        var changed: Boolean
        do {
            val lower = cleaned.lowercase(Locale.ROOT)
            val prefix = removablePrefixes.firstOrNull { lower.startsWith("$it ") || lower == it }
            changed = prefix != null
            if (prefix != null) cleaned = cleaned.drop(prefix.length).trim()
        } while (changed)
        return cleaned.split(Regex("\\s+")).filter(String::isNotBlank).joinToString(" ")
    }

    fun applySpellingSuggestions(
        original: String,
        sentenceSuggestions: Array<SentenceSuggestionsInfo>?
    ): String {
        val sentence = sentenceSuggestions?.firstOrNull() ?: return original
        val replacements = (0 until sentence.suggestionsCount).mapNotNull { index ->
            val start = sentence.getOffsetAt(index)
            val length = sentence.getLengthAt(index)
            if (start < 0 || length <= 0 || start + length > original.length) return@mapNotNull null
            val suggestions = sentence.getSuggestionsInfoAt(index) ?: return@mapNotNull null
            val attributes = suggestions.suggestionsAttributes
            if (attributes and SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO == 0) return@mapNotNull null
            if (suggestions.suggestionsCount <= 0) return@mapNotNull null
            val current = original.substring(start, start + length)
            var candidate = suggestions.getSuggestionAt(0)?.trim().orEmpty()
            if (candidate.isBlank() || candidate.equals(current, ignoreCase = true)) return@mapNotNull null
            candidate = when {
                current.all { it.isUpperCase() } -> candidate.uppercase(Locale.ROOT)
                current.firstOrNull()?.isUpperCase() == true -> candidate.replaceFirstChar { it.uppercase(Locale.ROOT) }
                else -> candidate
            }
            Triple(start, start + length, candidate)
        }.sortedByDescending { it.first }

        val corrected = StringBuilder(original)
        replacements.forEach { (start, end, candidate) -> corrected.replace(start, end, candidate) }
        return corrected.toString()
    }
}
