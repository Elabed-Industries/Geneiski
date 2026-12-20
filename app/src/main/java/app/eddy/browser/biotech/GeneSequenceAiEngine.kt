package app.eddy.browser.biotech

import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.io.IOException

data class GeneChatTurn(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val thoughtTrace: String = "",
    val modelLabel: String = "",
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
)

/**
 * Firebase AI Logic (Gemini) engine for intelligent conversational insights and summarization
 * of DNA/RNA/FASTA gene sequences grounded in deterministic BioComputation metrics.
 */
object GeneSequenceAiEngine {

    private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
    private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L

    private val systemInstruction: Content = content("system") {
        text(
            """
            You are a molecular biology and bioinformatics specialist inside STARK BioGen.
            Analyze gene sequences using ONLY the provided deterministic metrics (length, GC%, AT%, Tm,
            ORFs, restriction enzyme cut sites, Frame-1 translation, and forward/reverse primers) plus
            well-established molecular biology principles.
            Format answers with crisp Markdown headings and bullet points. Never fabricate accession IDs,
            clinical variant classifications, or wet-lab results. When asked about ADMET or druggability,
            distinguish nucleotide sequence features from small-molecule properties and note which external
            tools (ProTox-3.0, ADMETlab 3.0, ADMET-AI) should evaluate derived peptides or ligands.
            """.trimIndent(),
        )
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.25f
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                    includeThoughts = true
                }
            },
            systemInstruction = systemInstruction,
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.25f
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                    includeThoughts = false
                }
            },
            systemInstruction = systemInstruction,
        )
    }

    suspend fun summarizeSequence(
        analysis: DnaAnalysisResult,
        streamingEnabled: Boolean,
        onModelSelected: (String) -> Unit,
        onThoughtDelta: (String) -> Unit,
        onAnswerDelta: (String) -> Unit,
    ): Result<String> {
        val prompt = buildString {
            appendLine("Summarize the following analyzed genetic sequence in a concise, lab-ready brief:")
            appendLine(formatSequenceDossier(analysis))
            appendLine()
            appendLine("Include:")
            appendLine("1. Sequence composition & thermodynamic stability (GC%, Tm)")
            appendLine("2. Coding potential & ORF interpretation (including Frame-1 motif)")
            appendLine("3. Cloning & PCR primer assessment (restriction sites, primer GC/Tm balance)")
            appendLine("4. Recommended next experiments (e.g., BLAST/UniProt validation or ADMET check on derived ligands/peptides)")
        }
        return executeWithFailover(
            promptContent = content("user") { text(prompt) },
            streamingEnabled = streamingEnabled,
            onModelSelected = onModelSelected,
            onThoughtDelta = onThoughtDelta,
            onAnswerDelta = onAnswerDelta,
        )
    }

    suspend fun askFollowUp(
        analysis: DnaAnalysisResult,
        history: List<GeneChatTurn>,
        question: String,
        streamingEnabled: Boolean,
        onModelSelected: (String) -> Unit,
        onThoughtDelta: (String) -> Unit,
        onAnswerDelta: (String) -> Unit,
    ): Result<String> {
        val transcript = history
            .filter { !it.isError && it.text.isNotBlank() }
            .takeLast(8)
            .joinToString("\n\n") { turn ->
                val role = if (turn.isUser) "User" else "Assistant"
                "$role: ${turn.text.take(1200)}"
            }
        val prompt = buildString {
            appendLine("Ground your answer in this analyzed sequence:")
            appendLine(formatSequenceDossier(analysis))
            if (transcript.isNotBlank()) {
                appendLine()
                appendLine("Recent conversation:")
                appendLine(transcript)
            }
            appendLine()
            appendLine("User question: ${question.trim()}")
        }
        return executeWithFailover(
            promptContent = content("user") { text(prompt) },
            streamingEnabled = streamingEnabled,
            onModelSelected = onModelSelected,
            onThoughtDelta = onThoughtDelta,
            onAnswerDelta = onAnswerDelta,
        )
    }

    private suspend fun executeWithFailover(
        promptContent: Content,
        streamingEnabled: Boolean,
        onModelSelected: (String) -> Unit,
        onThoughtDelta: (String) -> Unit,
        onAnswerDelta: (String) -> Unit,
    ): Result<String> {
        return try {
            onModelSelected(PRIMARY_MODEL_NAME)
            val answer = withTimeout(PRIMARY_TIMEOUT_MS) {
                invokeModel(primaryModel, promptContent, streamingEnabled, onThoughtDelta, onAnswerDelta)
            }
            Result.success(answer)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            attemptFallback(promptContent, streamingEnabled, onModelSelected, onThoughtDelta, onAnswerDelta)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                return Result.failure(e)
            }
            attemptFallback(promptContent, streamingEnabled, onModelSelected, onThoughtDelta, onAnswerDelta)
        }
    }

    private suspend fun attemptFallback(
        promptContent: Content,
        streamingEnabled: Boolean,
        onModelSelected: (String) -> Unit,
        onThoughtDelta: (String) -> Unit,
        onAnswerDelta: (String) -> Unit,
    ): Result<String> {
        return try {
            onModelSelected("$FALLBACK_MODEL_NAME (fallback)")
            val answer = withTimeout(FALLBACK_TIMEOUT_MS) {
                invokeModel(fallbackModel, promptContent, streamingEnabled, onThoughtDelta, onAnswerDelta)
            }
            Result.success(answer)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Result.failure(IllegalStateException("Gemini request timed out on both primary and fallback models."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun invokeModel(
        model: GenerativeModel,
        promptContent: Content,
        streamingEnabled: Boolean,
        onThoughtDelta: (String) -> Unit,
        onAnswerDelta: (String) -> Unit,
    ): String {
        val fullAnswer = StringBuilder()
        if (streamingEnabled) {
            model.generateContentStream(promptContent).collect { chunk ->
                val parts = chunk.candidates.firstOrNull()?.content?.parts.orEmpty()
                if (parts.isNotEmpty()) {
                    for (part in parts) {
                        val tp = part as? TextPart ?: continue
                        if (tp.text.isEmpty()) continue
                        if (tp.isThought) onThoughtDelta(tp.text)
                        else {
                            fullAnswer.append(tp.text)
                            onAnswerDelta(tp.text)
                        }
                    }
                } else {
                    val delta = chunk.text.orEmpty()
                    if (delta.isNotEmpty()) {
                        fullAnswer.append(delta)
                        onAnswerDelta(delta)
                    }
                }
            }
        } else {
            val response = model.generateContent(promptContent)
            val parts = response.candidates.firstOrNull()?.content?.parts.orEmpty()
            if (parts.isNotEmpty()) {
                for (part in parts) {
                    val tp = part as? TextPart ?: continue
                    if (tp.isThought) onThoughtDelta(tp.text)
                    else fullAnswer.append(tp.text)
                }
            } else {
                fullAnswer.append(response.text.orEmpty())
            }
            if (fullAnswer.isNotEmpty()) onAnswerDelta(fullAnswer.toString())
        }
        return fullAnswer.toString().trim().ifEmpty {
            error("Gemini returned an empty response for this sequence.")
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is QuotaExceededException || e is RequestTimeoutException || e is ServerException || e is IOException) {
            return true
        }
        val msg = e.message.orEmpty().lowercase()
        // Never fall back on auth, billing, App Check, or invalid argument errors
        if ("400" in msg || "401" in msg || "403" in msg || "app check" in msg || "appcheck" in msg || "invalid argument" in msg) {
            return false
        }
        return "429" in msg || "500" in msg || "502" in msg || "503" in msg || "504" in msg ||
            "timeout" in msg || "deadline" in msg || "unavailable" in msg || "overloaded" in msg
    }

    private fun formatSequenceDossier(r: DnaAnalysisResult): String = buildString {
        appendLine("Header: ${r.header.ifBlank { "Untitled sequence" }}")
        appendLine("Length: ${r.lengthBp} bp | GC: ${r.gcPercent}% | AT: ${r.atPercent}% | Tm: ${r.tmCelsius}°C")
        appendLine("ORFs (frames 1-3, ≥6 aa): ${r.orfCount} (longest ${r.longestOrfAa} aa)")
        appendLine("Frame-1 translation (first 120 aa): ${r.frame1Translation.take(120)}")
        if (r.restrictionCuts.isNotEmpty()) {
            val cuts = r.restrictionCuts.joinToString(", ") { "${it.enzyme}(@${it.positions.take(4).joinToString("/")})" }
            appendLine("Restriction cut sites: $cuts")
        } else {
            appendLine("Restriction cut sites: none from standard 12-enzyme panel")
        }
        r.forwardPrimer?.let {
            appendLine("Forward primer: ${it.sequence} (${it.lengthBp} nt, GC ${it.gcPercent}%, Tm ${it.tmCelsius}°C)")
        }
        r.reversePrimer?.let {
            appendLine("Reverse primer: ${it.sequence} (${it.lengthBp} nt, GC ${it.gcPercent}%, Tm ${it.tmCelsius}°C)")
        }
        appendLine("Sequence excerpt (5'->3', first 360 nt): ${r.cleanedSequence.take(360)}")
    }
}
