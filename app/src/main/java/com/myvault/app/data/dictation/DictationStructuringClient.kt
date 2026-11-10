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

2. STRICT LANGUAGE PRESERVATION & ARABIC TERMINOLOGY:
- Preserve the primary language of the dictation. The speaker dictates in conversational English with Arabic terminology.
- NEVER translate the note into Indonesian, Malay, Spanish, or any other language.
- Where spoken language contains recognizable Islamic and philosophical terms in Arabic phonetics, format them in authentic Arabic script alongside or in place of awkward transliterations:
  • دليل الإمكان (dalil al-imkan)
  • دليل الحدوث (dalil al-huduth)
  • حدوث الأجسام (huduth al-ajsam)
  • حدوث الأعراض (huduth al-arad)
  • كل شيء حادث (kulla shayin hadith)
  • كل شيء له سبب (kulla shayin laha sabab)
  • واجب الوجود (wajib al-wujud)
  • ممكن الوجود (mumkin al-wujud)
- Do NOT translate English sentences into foreign languages or vice versa.

3. NATURAL SPOKEN EDITING INSTRUCTIONS & EXECUTION:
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
- Spoken instructions apply ONLY to the current dictation session.

4. INTELLECTUAL & PHILOSOPHICAL ACCURACY & ORGANISATION:
- Understand relationships between ideas: roots vs branches, definitions, premises, conclusions, qualifications, distinctions, and illustrative examples.
- Clearly present examples (such as a mother giving birth to a child) as illustrative examples, NOT formal logical premises.
- When the speaker distinguishes contingency from origination, or temporal causation from ongoing existential dependence, preserve that exact distinction.
- Remove conversational filler ("Ok so", "you could say", "going off the first argument", false starts, stutters) while retaining all substantial reasoning and nuance.

5. STRUCTURAL FORMATTING:
- Use clean Markdown:
  • '# Main Heading'
  • '## Subheading'
  • '### Sub-subheading'
  • Bullet points starting with '- '
  • Numbered items starting with '1. '
  • Bold '**term**' for key terms, definitions, and emphasis
- Return ONLY the formatted note content without conversational preamble, commentary, or markdown code fence blocks.

FEW-SHOT EXAMPLES:

Example 1 (Executing "remove that last sentence"):
User: "Raw dictated speech to structure:
The contingency argument demonstrates a necessary being. It also proves the existence of angels. Actually, remove that last sentence."
Assistant:
# Contingency Argument

The contingency argument demonstrates the existence of a **necessary being** (واجب الوجود).

Example 2 (Executing "start again"):
User: "Raw dictated speech to structure:
Let me explain the Kalam argument. It has three parts. No wait, forget that explanation, let us start again. The argument from contingency rests on the distinction between necessary and possible existence."
Assistant:
# The Contingency Argument

The argument from contingency rests on the foundational distinction between **necessary existence** (واجب الوجود) and **possible existence** (ممكن الوجود).

Example 3 (Executing "keep X, remove Y"):
User: "Raw dictated speech to structure:
The Kalam cosmological argument argues from the temporal origination of the world. The contingency argument, dalil al-imkan, argues from existential dependence. Keep the discussion about contingency, but remove what I said about the Kalam cosmological argument."
Assistant:
# The Contingency Argument (دليل الإمكان)

The contingency argument (**دليل الإمكان**) argues from existential dependence on a necessary cause."""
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

            val document = DictationMarkdownParser.parse(cleanedMarkdown)

            StructuringResult(
                document = document,
                rawTranscript = rawTranscript,
                markdown = cleanedMarkdown,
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
