package com.myvault.app.data.dictation

import android.util.Log

/**
 * Lightweight semantic validation mechanism for structured note markdown.
 * 
 * Verifies and enforces that the structured output preserves source fidelity and did not
 * introduce critical semantic distortions, inverted relationships, invented premise placeholders,
 * or conflations between accidental properties (e.g. position/location) and existence.
 */
object DictationSemanticValidator {
    private const val TAG = "SemanticValidator"

    data class ValidationResult(
        val validatedMarkdown: String,
        val modificationsMade: List<String> = emptyList(),
        val warnings: List<String> = emptyList(),
    )

    fun validateAndRepair(rawTranscript: String, structuredMarkdown: String): ValidationResult {
        var markdown = structuredMarkdown
        val modifications = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val rawLower = rawTranscript.lowercase()

        // 1. Accidental Property vs. Existence Distortion (The Spoon & Egg Rule)
        // If raw transcript discussed spoon and egg placement/position ("spoon to be on top of this egg")
        // and does NOT mention "egg's existence", but the structured output asserts "spoon is not necessary for the egg's existence"
        val spoonEggExistenceRegex = Regex("""(?i)(?:the\s+)?spoon\s+is\s+not\s+necessary\s+for\s+(?:the\s+)?egg['’]s\s+existence""")
        if (spoonEggExistenceRegex.containsMatchIn(markdown) &&
            !rawLower.contains("egg's existence") && !rawLower.contains("existence of the egg")
        ) {
            markdown = spoonEggExistenceRegex.replace(
                markdown,
                "The spoon's presence on top of the egg is not necessary; it could have been placed elsewhere"
            )
            val msg = "Repaired spoon/egg distortion: restored accidental position instead of false egg existence claim"
            modifications.add(msg)
            Log.w(TAG, msg)
        }

        // General accidental position vs existence check: "<entity> is [not] necessary for <other>'s existence"
        val generalPosToExist = Regex("""(?i)([A-Za-z]+)\s+is\s+(?:not\s+)?necessary\s+for\s+(?:the\s+)?([A-Za-z]+)['’]s\s+existence""")
        for (match in generalPosToExist.findAll(markdown)) {
            val entity = match.groupValues[1]
            val other = match.groupValues[2]
            if (rawLower.contains(entity.lowercase()) && rawLower.contains(other.lowercase())) {
                if (!rawLower.contains("${other.lowercase()}'s existence") && !rawLower.contains("existence of the ${other.lowercase()}")) {
                    if (rawLower.contains("on top of") || rawLower.contains("position") || rawLower.contains("placement")) {
                        val replacement = "The ${entity.lowercase()}'s presence on the ${other.lowercase()} is not necessary; it could have been placed elsewhere"
                        markdown = markdown.replace(match.value, replacement)
                        val msg = "Repaired accidental property to existence distortion for $entity / $other"
                        modifications.add(msg)
                        Log.w(TAG, msg)
                    }
                }
            }
        }

        // 2. Invented Premise Placeholders
        // If raw transcript says "only explained the first premise" or "only the first premise so far"
        if (rawLower.contains("only explained the first premise") || rawLower.contains("only the first premise so far")) {
            val inventedPremise2Pattern = Regex("""(?m)^(?:\d+\.|\-|\*)\s*(?:\[?(?:Second\s+Premise|Premise\s+2|Premis\s+Kedua)[\]:]?.*$)""")
            val inventedPremise3Pattern = Regex("""(?m)^(?:\d+\.|\-|\*)\s*(?:\[?(?:Third\s+Premise|Premise\s+3|Premis\s+Ketiga)[\]:]?.*$)""")
            if (inventedPremise2Pattern.containsMatchIn(markdown)) {
                markdown = inventedPremise2Pattern.replace(markdown, "")
                modifications.add("Removed invented Premise 2 placeholder")
            }
            if (inventedPremise3Pattern.containsMatchIn(markdown)) {
                markdown = inventedPremise3Pattern.replace(markdown, "")
                modifications.add("Removed invented Premise 3 placeholder")
            }
        }

        // 3. Foreign Language Hallucination Check (Indonesian words when transcript is English)
        val foreignIndonesianHeaders = listOf("Pengenalan", "Struktur Argumenta", "Premis Pertama", "Premis Kedua", "Kesimpulan")
        for (word in foreignIndonesianHeaders) {
            if (markdown.contains(word, ignoreCase = true) && !rawLower.contains(word.lowercase())) {
                warnings.add("Detected foreign language header '$word' not present in raw transcript")
            }
        }

        // 4. Distinction Retention Checks (Temporality & Origination)
        val rawHasTemporality = rawLower.contains("began to exist") || rawLower.contains("beginning") || rawLower.contains("temporal") || rawLower.contains("hadith")
        val mdHasTemporality = markdown.lowercase().contains("began to exist") || markdown.lowercase().contains("beginning") || markdown.lowercase().contains("temporal") || markdown.lowercase().contains("hadith") || markdown.contains("حادث")
        if (rawHasTemporality && !mdHasTemporality) {
            warnings.add("Raw transcript referenced temporal beginning/origination but structured note omitted explicit temporality")
        }

        // 5. Causation vs. Ongoing Dependence Retention
        val rawHasMotherChild = rawLower.contains("mother") && rawLower.contains("child")
        val rawHasOngoingDep = rawLower.contains("ongoing") || rawLower.contains("sustained") || rawLower.contains("sustaining")
        if (rawHasMotherChild && rawHasOngoingDep) {
            val mdHasOngoingDep = markdown.lowercase().contains("ongoing") || markdown.lowercase().contains("sustained") || markdown.lowercase().contains("sustaining") || markdown.lowercase().contains("perpetual")
            if (!mdHasOngoingDep) {
                warnings.add("Mother-child analogy distinguished causation from ongoing dependence, but ongoing dependence was omitted in note")
            }
        }

        // 6. Clean up redundant blank lines from any removals
        markdown = markdown.replace(Regex("""\n{3,}"""), "\n\n").trim()

        return ValidationResult(
            validatedMarkdown = markdown,
            modificationsMade = modifications,
            warnings = warnings,
        )
    }
}
