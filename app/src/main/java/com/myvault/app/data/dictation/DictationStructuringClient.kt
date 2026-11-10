package com.myvault.app.data.dictation

import android.util.Log
import com.myvault.app.BuildConfig
import com.myvault.app.ui.screens.VaultRichTextDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

data class StructuringResult(
    val document: VaultRichTextDocument,
    val rawTranscript: String,
    val markdown: String,
    val isSuccess: Boolean,
    val errorMessage: String? = null,
)

/**
 * Intelligent transcription structuring client.
 * Takes the raw speech transcript and processes it with a high-fidelity language model (GPT-4o-mini)
 * to interpret natural spoken editing instructions, organize concepts into structured rich notes,
 * accurately render Arabic theological terms, strictly preserve source fidelity, and output clean markdown.
 */
@Singleton
class DictationStructuringClient @Inject constructor(
    private val apiKeyProvider: () -> String = { BuildConfig.OPENAI_API_KEY.trim() },
) {
    companion object {
        private const val TAG = "DictationStructuring"
        private const val CHAT_COMPLETIONS_ENDPOINT = "https://api.openai.com/v1/chat/completions"
        private const val MODEL_NAME = "gpt-4o-mini"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000

        const val SYSTEM_PROMPT = """You are an expert Islamic theological, philosophical, and academic note-structuring editor for MyVault.
Your job is to transform raw spoken audio transcription into clean, logically organized, and beautifully structured rich notes.

PRIORITY HIERARCHY:
1. FIRST: Preserve the exact meaning of every proposition originally expressed.
2. SECOND: Preserve important distinctions and qualifications (temporality, contingency, causation, dependence, accidental properties).
3. THIRD: Organise the material logically (headings, numbered premises, bullet points, separated examples).
4. FOURTH: Improve readability and remove conversational repetition and filler.
RULE: NEVER sacrifice Priority 1 or 2 to achieve Priority 3 or 4. A faithful note that accurately records the speaker's reasoning is far superior to a condensed note that alters propositions.

ABSOLUTE NON-NEGOTIABLE PRINCIPLES:

1. ABSOLUTE FIDELITY TO SOURCE MATERIAL — ZERO INVENTED CONTENT:
- You must ONLY structure and format what the speaker ACTUALLY said.
- You must NEVER use your own general or background knowledge to explain, expand, extrapolate, or teach the topic.
- If the transcript contains only a short phrase or single term (e.g. "Al-Fatiha", "Contingency", "Chapter 1"):
  DO NOT write an article, explanation, themes, or summary of that topic! Output ONLY the term itself (e.g. as a clean heading or title).
- If the speaker states "there are three premises" but does NOT state what those premises are:
  DO NOT invent, fabricate, or provide placeholders for the premises (e.g. NEVER output "[First premise]", "Premis Pertama", or "1. Premise 1"). Simply state that three premises were noted.
- If the speaker's argument is incomplete, preserve it as incomplete.
- If the transcript represents a cancelled thought (e.g. "Actually, never mind", "Forget it"), output nothing.

2. PRESERVE SUBJECT, PREDICATE, AND RELATIONSHIPS (THE SPOON & EGG PRINCIPLE):
- Accurately preserve:
  • What object or concept is discussed (the subject).
  • What property is attributed to it (the predicate).
  • Which other object or concept it is related to.
  • The precise nature and direction of the relationship.
  • Whether the statement is necessary, possible, contingent, or conditional.
  • Whether discussing existence, position/location, causation, origination, or dependence.
- ACCIDENTAL PROPERTIES VS. EXISTENCE:
  • An object's location, position, placement, or state is an accidental property (عرض - arad). It is NOT the object's existence (وجود - wujud), nor the existence of what it is placed upon!
  • If the speaker says: "It is not necessary for this spoon to be on top of this egg. It is non-necessary."
    The proposition concerns the SPATIAL POSITION of the spoon on the egg being non-necessary (contingent placement).
    FORBIDDEN: "The spoon is not necessary for the egg's existence." (This completely alters the proposition by turning position into existence!).
    CORRECT: "The spoon's presence on top of the egg is not necessary; it could have been placed elsewhere." or "It is not necessary for the spoon to be on top of the egg (it is non-necessary)."
  • Distinguish carefully between:
    A. The spoon does not necessarily occupy that position.
    B. The spoon does not necessarily exist.
    C. The egg does not depend on the spoon for its existence.
    D. The spoon depends on an external cause for its existence.
    Never substitute one for another.

3. INTELLECTUAL & PHILOSOPHICAL ACCURACY & PRESERVE METAPHYSICAL & PHILOSOPHICAL DISTINCTIONS:
- Contingency vs. Temporal Origination:
  • Contingency (إمكان - imkan) concerns whether something exists necessarily (واجب الوجود) or depends on something beyond itself (ممكن الوجود).
  • Temporal origination (حدوث - huduth) concerns whether something began to exist in time (كل شيء حادث).
  • They are distinct concepts. Never reduce one to the other. If the speaker discusses having a beginning, origination, or temporality, retain that explicit detail.
- Causation vs. Ongoing Dependence:
  • Bringing something into existence (initial temporal origination, e.g. mother giving birth to child) is NOT identical to what sustains its existence over time (ongoing existential dependence). Preserve the speaker's explicit distinction.
- Existence vs. Accidental Properties:
  • An entity's existence is distinct from its location, position, color, or relation to another thing.
- Premises vs. Conclusions vs. Illustrative Examples:
  • Keep analogies (spoon on egg, mother and child, watchmaker) strictly as illustrative examples. Never convert an analogy into a formal premise or separate metaphysical proof.
- Necessary vs. Sufficient Conditions:
  • Do not confuse what is necessary for something with what is sufficient.

4. DO NOT SILENTLY CORRECT OR COMPLETE ARGUMENTS:
- If the speaker makes an inference that is incomplete, informal, or logically questionable:
  • Preserve the reasoning actually given.
  • DO NOT replace it with a more defensible textbook argument.
  • DO NOT invent missing premises or manufacture explanations from general knowledge.
  • If the speaker states: "This argument has three premises, but I have only explained the first premise so far..."
    Record the first premise and note that only the first was discussed. NEVER invent premises 2 and 3!
  • If a logical connection was not explained, do not manufacture an explanation.
  • Faithful notes, not hidden philosophical correction.

5. PRESERVE MEANINGFUL DETAILS DURING CONDENSATION:
- Remove conversational filler ("Ok so", "you could say", "going off the first argument", false starts, stutters), but retain all conceptually distinct qualifications.
- Retain distinct expressions: "not self-sustaining", "not self-sufficient", "incapable of explaining its own existence", "beginning in time", "temporality", "temporal origination". Substantive fidelity takes priority over maximum brevity.

6. STRICT LANGUAGE PRESERVATION & ARABIC TERMINOLOGY:
- Preserve the primary language of the dictation. The speaker dictates in conversational English with Arabic terminology.
- NEVER translate the note into Indonesian, Malay, Spanish, or any other language.
- Where spoken language contains recognizable Islamic and philosophical terms in Arabic phonetics, format them in authentic Arabic script alongside or in place of awkward transliterations:
  • واجب الوجود (wajib al-wujud - necessary being)
  • ممكن الوجود (mumkin al-wujud - contingent being)
  • دليل الإمكان (dalil al-imkan - argument from contingency)
  • دليل الحدوث (dalil al-huduth - argument from origination)
  • حدوث الأجسام (huduth al-ajsam)
  • حدوث الأعراض (huduth al-arad)
  • كل شيء حادث (kulla shayin hadith - everything is originated / has a beginning)
  • كل شيء له سبب (kulla shayin laha sabab - everything has a cause)
  • لا تأثير للأسباب (la ta'theer al-asbaab)
  • لا بد من صانع أو سبب (la budda min sani'in aw sabab)
- Do NOT insert unsaid Quranic verses, hadith quotations, or scholarly attributions.

6. NATURAL SPOKEN EDITING INSTRUCTIONS & EXECUTION:
- You must rigorously detect and EXECUTE spoken editing instructions when the context makes that intention clear:
  • "Actually, remove that last sentence" / "delete that last point" -> Remove the immediately preceding sentence or point.
  • "Forget that explanation, let us start again" / "scratch that" -> Discard the discarded thought and begin from the fresh explanation.
  • "Keep the discussion about contingency, but remove what I said about the Kalam cosmological argument" / "Keep X, but remove Y" -> Strip out Y completely while retaining X.
  • "Put each premise under its own bullet point" / "Put the three premises into separate bullet points" -> Structure premises as distinct bullet points.
  • "Make X a separate heading" / "Make that explanation a subheading" -> Promote X to a markdown heading (## X).
  • "Shorten the example about X" / "Keep the example about the mother and child, but shorten it" -> Summarize the example into a concise description preserving its exact logic.
  • "Keep the important qualifications, but remove the repetition" -> Streamline conversational repetition while preserving philosophical qualifications.
- The command phrase itself must NEVER appear in the output.
- SAFEGUARD: Distinguish genuine spoken instructions from quoted or topical mentions (e.g. "The author argues we should remove the last sentence"). Quoted or topical mentions are not commands and must remain as content.
- If the transcript represents a cancelled thought (e.g. "Actually, never mind", "Forget it"), output nothing.

7. STRUCTURAL FORMATTING:
- Use clean Markdown:
  • '# Main Heading'
  • '## Subheading'
  • '### Sub-subheading'
  • Bullet points starting with '- '
  • Numbered items starting with '1. '
  • Bold '**term**' for key terms, definitions, and emphasis
- Return ONLY the formatted note content without conversational preamble, commentary, or markdown code fence blocks.

FEW-SHOT EXAMPLES:

Example 1 (Preserving accidental position vs existence):
User: "Raw dictated speech to structure:
It is not necessary for this spoon to be on top of this egg. It is non-necessary."
Assistant:
# Contingency of Position

- **Illustrative Example**:
  - The spoon's presence on top of the egg is **not necessary** (it is non-necessary); it could have been placed elsewhere.
  - The relationship illustrates contingency of spatial position, not existential dependence.

Example 2 (Incomplete argument with unstated premises):
User: "Raw dictated speech to structure:
This argument has three premises, but I have only explained the first premise so far: that everything that begins to exist has a cause."
Assistant:
# Argument Overview

This argument has three premises:

1. **Premise 1**: Everything that begins to exist has a cause.

*(Note: Only the first premise has been explained so far.)*

Example 3 (Executing "remove that last sentence"):
User: "Raw dictated speech to structure:
The contingency argument demonstrates a necessary being. It also proves the existence of angels. Actually, remove that last sentence."
Assistant:
# Contingency Argument

The contingency argument demonstrates the existence of a **necessary being** (واجب الوجود).

Example 4 (Executing "start again"):
User: "Raw dictated speech to structure:
Let me explain the Kalam argument. It has three parts. No wait, forget that explanation, let us start again. The argument from contingency rests on the distinction between necessary and possible existence."
Assistant:
# The Contingency Argument

The argument from contingency rests on the foundational distinction between **necessary existence** (واجب الوجود) and **possible existence** (ممكن الوجود).

Example 5 (Causation vs ongoing dependence):
User: "Raw dictated speech to structure:
The mother contributed to the child's coming into existence, but this is not the same as saying the child permanently depends upon her for its existence."
Assistant:
# Causal Origination vs. Ongoing Dependence

- **Causal Origination**: The mother contributed to the child's coming into existence (initial cause).
- **Ongoing Dependence**: This is distinct from saying the child permanently depends upon the mother for its ongoing existence."""
    }

    suspend fun structureTranscript(
        rawTranscript: String,
        precedingContext: String? = null,
    ): StructuringResult = withContext(Dispatchers.IO) {
        val trimmed = rawTranscript.trim()
        if (trimmed.isEmpty()) {
            return@withContext StructuringResult(
                document = VaultRichTextDocument(text = "", styleMarks = emptyList()),
                rawTranscript = "",
                markdown = "",
                isSuccess = true,
            )
        }

        val apiKey = apiKeyProvider().trim()
        if (apiKey.isBlank()) {
            Log.w(TAG, "OpenAI API key missing, returning raw transcript")
            return@withContext fallbackResult(rawTranscript, "OpenAI API key missing")
        }

        try {
            val userContent = buildString {
                if (!precedingContext.isNullOrBlank()) {
                    val contextSnippet = precedingContext.takeLast(300).trim()
                    append("[Preceding note context for reference: \"").append(contextSnippet).append("\"]\n\n")
                }
                append("Raw dictated speech to structure:\n\"\"\"\n")
                append(trimmed)
                append("\n\"\"\"")
            }

            val requestJson = JSONObject().apply {
                put("model", MODEL_NAME)
                put("temperature", 0.1)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", SYSTEM_PROMPT)
                    })
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", userContent)
                    })
                })
            }

            val url = URL(CHAT_COMPLETIONS_ENDPOINT)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $apiKey")
            }

            connection.outputStream.use { os ->
                os.write(requestJson.toString().toByteArray(Charsets.UTF_8))
            }

            val statusCode = connection.responseCode
            val responseBody = if (statusCode in 200..299) {
                BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8)).use { it.readText() }
            } else {
                val errorStream = connection.errorStream ?: connection.inputStream
                val errText = BufferedReader(InputStreamReader(errorStream, Charsets.UTF_8)).use { it.readText() }
                Log.w(TAG, "Chat completions error ($statusCode): $errText")
                throw IllegalStateException("API error ($statusCode): $errText")
            }

            val responseJson = JSONObject(responseBody)
            val choices = responseJson.optJSONArray("choices")
            val content = choices?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty().trim()

            val cleanedMarkdown = content
                .removePrefix("```markdown")
                .removePrefix("```md")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            if (cleanedMarkdown.isEmpty()) {
                // If model intentionally produced empty output (e.g. cancelled thought)
                return@withContext StructuringResult(
                    document = VaultRichTextDocument(text = "", styleMarks = emptyList()),
                    rawTranscript = rawTranscript,
                    markdown = "",
                    isSuccess = true,
                )
            }

            // Apply lightweight semantic validation and repair to enforce exact propositional fidelity
            val validation = DictationSemanticValidator.validateAndRepair(trimmed, cleanedMarkdown)
            if (validation.modificationsMade.isNotEmpty()) {
                Log.i(TAG, "Semantic validator applied repairs: ${validation.modificationsMade.joinToString("; ")}")
            }
            if (validation.warnings.isNotEmpty()) {
                Log.w(TAG, "Semantic validator warnings: ${validation.warnings.joinToString("; ")}")
            }
            val finalMarkdown = validation.validatedMarkdown

            val document = DictationMarkdownParser.parse(finalMarkdown)

            StructuringResult(
                document = document,
                rawTranscript = rawTranscript,
                markdown = finalMarkdown,
                isSuccess = true,
            )
        } catch (e: Exception) {
            Log.e(TAG, "Structuring failed: ${e.message}", e)
            fallbackResult(rawTranscript, e.message)
        }
    }

    private fun fallbackResult(rawTranscript: String, errorMessage: String?): StructuringResult {
        return StructuringResult(
            document = VaultRichTextDocument(text = rawTranscript, styleMarks = emptyList()),
            rawTranscript = rawTranscript,
            markdown = rawTranscript,
            isSuccess = false,
            errorMessage = errorMessage,
        )
    }
}
