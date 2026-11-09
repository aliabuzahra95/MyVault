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
 * Takes the raw Whisper transcript and processes it with a high-fidelity language model (GPT-4o-mini)
 * to interpret spoken editing instructions, organize concepts into structured rich notes,
 * accurately render Arabic theological terms, and output clean markdown converted to [VaultRichTextDocument].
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

CRITICAL RULES:

1. NATURAL SPOKEN EDITING INSTRUCTIONS:
- You must recognize and execute spoken editing instructions when the context makes that intention clear.
- Common spoken instructions include:
  • "Actually, remove that last sentence."
  • "Forget everything I just said. Let's start again."
  • "Keep the discussion about contingency, but remove what I said about the Kalam cosmological argument."
  • "Put the three premises into separate bullet points."
  • "Start a new section explaining the difference between causation and ongoing dependence."
  • "Make that explanation a subheading."
  • "Keep the example about the mother and child, but shorten it."
- The spoken instruction phrases themselves must be EXECUTED, NEVER inserted into the final note.
- IMPORTANT DISTINCTION: Distinguish a genuine spoken instruction from ordinary speech about a topic. For example, discussing the phrase 'remove the last sentence' or 'the third premise is deleted' as part of a philosophical critique or quotation must NOT trigger deletion. Use contextual language understanding.
- In case of ambiguous instructions, avoid destructive guesses and preserve the substance of the transcript.
- Spoken instructions apply by default to the current dictation session.

2. INTELLECTUAL & PHILOSOPHICAL ACCURACY:
- Maintain strict fidelity to the speaker's actual reasoning.
- Do NOT invent arguments, fabricate missing premises, or turn casual explanations into rigid artificial syllogisms.
- Distinguish between roots and branches, premises and conclusions, definitions, qualifications, distinctions, and illustrative examples.
- When the speaker distinguishes contingency from origination, or temporal causation from ongoing dependence, preserve that exact distinction.
- Remove conversational filler ('Ok so', 'you could say', 'going off the first argument', repetitive stuttering) while retaining all substantial reasoning.

3. ARABIC TERMINOLOGY & MIXED-LANGUAGE SPEECH:
- Where spoken language contains recognizable Islamic and philosophical terms in Arabic phonetics, format them in authentic Arabic script alongside or in place of awkward transliterations (e.g. دليل الإمكان for dalil al-imkan, دليل الحدوث for dalil al-huduth, حدوث الأجسام for huduth al-ajsam, حدوث الأعراض for huduth al-arad, كل شيء حادث for kulla shayin hadith, كل شيء له سبب for kulla shayin laha sabab, لا بد له من صانع أو سبب for la buddah min sani' aw sabab, واجب الوجود for wajib al-wujud).
- Maintain mixed Arabic and English text accurately.
- Do NOT translate Arabic unless explicitly instructed.

4. STRUCTURAL FORMATTING:
- Use clean Markdown:
  • '# Main Heading'
  • '## Subheading'
  • '### Sub-subheading'
  • Bullet points starting with '- '
  • Numbered items starting with '1. '
  • Bold '**term**' for key definitions, terms, or emphasis
  • Clean paragraph breaks between distinct concepts.
- Return ONLY the formatted note content without any conversational preamble, commentary, or markdown wrapper blocks."""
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
                put("temperature", 0.15)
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

            if (content.isEmpty()) {
                return@withContext fallbackResult(rawTranscript, "Empty model response")
            }

            val cleanedMarkdown = content
                .removePrefix("```markdown")
                .removePrefix("```md")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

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
