package com.dhwanilekh.app

/**
 * Cleans transcribed speech into properly formatted written text,
 * matching the behavior of the DhwaniLekh desktop TextCleaner.
 */
object TextCleaner {

    private val replacements: List<Pair<Regex, String>> = listOf(
        Regex("\\bnew paragraph\\b", RegexOption.IGNORE_CASE) to "\n\n",
        Regex("\\bnew line\\b", RegexOption.IGNORE_CASE) to "\n",
        Regex("\\bnext line\\b", RegexOption.IGNORE_CASE) to "\n",
        Regex("\\bcomma\\b", RegexOption.IGNORE_CASE) to ",",
        Regex("\\bfull stop\\b", RegexOption.IGNORE_CASE) to ".",
        Regex("\\bperiod\\b", RegexOption.IGNORE_CASE) to ".",
        Regex("\\bquestion mark\\b", RegexOption.IGNORE_CASE) to "?",
        Regex("\\bexclamation mark\\b", RegexOption.IGNORE_CASE) to "!",
        Regex("\\bcolon\\b", RegexOption.IGNORE_CASE) to ":",
        Regex("\\bsemicolon\\b", RegexOption.IGNORE_CASE) to ";"
    )

    private val spaceBeforePunctRegex = Regex("\\s+([,.:;?!])")
    private val spaceAfterPunctRegex = Regex("([,.:;?!])(?=[^\\s\\d\\n])")
    private val spacesAroundNewlineRegex = Regex("[ \\t]*\\n[ \\t]*")
    private val horizontalSpacesRegex = Regex("[^\\S\\r\\n]+")
    private val sentenceCapRegex = Regex("([.!?]\\s+)([a-z])")
    private val newlineCapRegex = Regex("(\\n+)([a-z])")

    fun clean(rawText: String?): String {
        if (rawText.isNullOrBlank()) return ""

        var text = rawText.trim()

        for ((pattern, replacement) in replacements) {
            text = pattern.replace(text, replacement)
        }

        text = spaceBeforePunctRegex.replace(text, "$1")
        text = spaceAfterPunctRegex.replace(text, "$1 ")
        text = spacesAroundNewlineRegex.replace(text, "\n")
        text = horizontalSpacesRegex.replace(text, " ").trim()

        if (text.isNotEmpty() && text[0].isLowerCase()) {
            text = text[0].uppercaseChar() + text.substring(1)
        }

        text = sentenceCapRegex.replace(text) { m ->
            m.groupValues[1] + m.groupValues[2].uppercase()
        }
        text = newlineCapRegex.replace(text) { m ->
            m.groupValues[1] + m.groupValues[2].uppercase()
        }

        if (text.isNotEmpty() && text.last().isLetterOrDigit()) {
            text += "."
        }

        return text
    }
}
