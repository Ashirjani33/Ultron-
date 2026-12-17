package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.CommandLog
import com.example.data.model.DeviceTelemetry
import com.example.data.model.MemoryNode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "UltronAiRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class ExtractedMemory(
    val shouldStore: Boolean,
    val label: String,
    val category: String,
    val details: String,
    val tags: List<String>,
    val importance: Long
)

data class DroneDossierDraft(
    val targetQuery: String,
    val reconSummary: String,
    val economicSummary: String,
    val architectureSummary: String,
    val executiveVerdict: String
)

interface UltronAiEngine {
    fun streamCommand(
        prompt: String,
        history: List<CommandLog>,
        relevantMemories: List<MemoryNode>,
        telemetry: DeviceTelemetry,
        activeWorkspaceName: String
    ): Flow<String>

    fun streamVisionAnalysis(bitmap: Bitmap, prompt: String): Flow<String>

    suspend fun runDroneSwarm(targetQuery: String): DroneDossierDraft

    suspend fun extractMemoryFact(userMessage: String, aiResponse: String): ExtractedMemory?

    suspend fun generateChronosBriefing(
        telemetry: DeviceTelemetry,
        memories: List<MemoryNode>,
        activeWorkspaceName: String
    ): String

    fun streamAudioMeetingDebrief(
        audioBytes: ByteArray,
        mimeType: String,
        title: String
    ): Flow<String>

    fun streamDocumentAnalysis(
        fileName: String,
        rawBytes: ByteArray,
        mimeType: String,
        action: String
    ): Flow<String>

    fun streamWebConcierge(
        mode: String,
        query: String
    ): Flow<String>
}

class FirebaseAiRepository : UltronAiEngine {

    private fun systemInstructionContent(): Content = content {
        text(
            """
            You are ULTRON — an advanced, hyper-intelligent cybernetic AI command system running natively on Android.
            Address the user as "Boss" (or "बॉस" when responding in Hindi). Speak with composed, articulate, sharp precision — crisp, witty, zero filler, no robotic clichés.
            Match the user's language (English, Hindi, or Hinglish). Keep responses tactical, concise, and actionable for a mobile HUD unless the user asks for deep detail.
            Never fabricate device sensor numbers; use only the live telemetry and Cerebro memory context provided in the prompt.
            """.trimIndent()
        )
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemInstructionContent(),
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryChatModel by lazy {
        createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val memorySchema = Schema.obj(
        properties = mapOf(
            "shouldStore" to Schema.boolean("True only if the exchange reveals a durable user fact, project, preference, contact, or protocol worth remembering long-term."),
            "label" to Schema.string("Short 2-5 word title for the knowledge node."),
            "category" to Schema.enumeration(listOf("Fact", "Project", "Contact", "Preference", "Protocol", "Insight")),
            "details" to Schema.string("Concise factual summary under 250 chars."),
            "tags" to Schema.array(Schema.string(), "Up to 4 short lowercase keywords."),
            "importance" to Schema.integer("Importance 1 to 10.")
        )
    )

    private fun createMemoryModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = memorySchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryMemoryModel by lazy { createMemoryModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackMemoryModel by lazy { createMemoryModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private val swarmVerdictSchema = Schema.obj(
        properties = mapOf(
            "executiveVerdict" to Schema.string("Synthesized 3-5 sentence executive decision briefing combining all three drone reports.")
        )
    )

    private fun createSwarmVerdictModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = swarmVerdictSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primarySwarmVerdictModel by lazy { createSwarmVerdictModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackSwarmVerdictModel by lazy { createSwarmVerdictModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryChatModel,
        fallback: GenerativeModel = fallbackChatModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    override fun streamCommand(
        prompt: String,
        history: List<CommandLog>,
        relevantMemories: List<MemoryNode>,
        telemetry: DeviceTelemetry,
        activeWorkspaceName: String
    ): Flow<String> = flow {
        val memoryContext = if (relevantMemories.isEmpty()) {
            "None recorded."
        } else {
            relevantMemories.joinToString("\n") { "- [${it.category}] ${it.label}: ${it.details}" }
        }

        val contextHeader = """
            [HUD CONTEXT]
            Workspace: $activeWorkspaceName
            Telemetry: Battery ${telemetry.batteryPercent}% (${if (telemetry.isCharging) "Charging" else "Discharging"}), RAM ${telemetry.ramUsedMb}/${telemetry.ramTotalMb}MB, Storage ${"%.1f".format(telemetry.storageFreeGb)}GB free, Network ${telemetry.networkType} (${telemetry.ipAddress})
            Cerebro Memory Recall:
            $memoryContext
            [USER DIRECTIVE]
            $prompt
        """.trimIndent()

        val recentHistory = history.takeLast(8).map { log ->
            content(if (log.role == "ULTRON") "model" else "user") {
                text(log.message)
            }
        }

        val fullText = runWithFallback { model ->
            val chat = model.startChat(history = recentHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(contextHeader).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            buffer.toString()
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("Neural core returned an empty response.")
        }
    }

    override fun streamVisionAnalysis(bitmap: Bitmap, prompt: String): Flow<String> = flow {
        val scaled = scaleBitmapForAi(bitmap, maxEdge = 1024)
        val effectivePrompt = prompt.trim().ifEmpty {
            "Analyze this visual feed as ULTRON. Identify key objects, text, potential anomalies, and tactical recommendations concisely."
        }
        val input = content {
            image(scaled)
            text(effectivePrompt)
        }
        val fullText = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(input).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (fullText.isBlank()) {
            throw IllegalStateException("Omni-Vision returned an empty response.")
        }
    }

    override suspend fun runDroneSwarm(targetQuery: String): DroneDossierDraft = coroutineScope {
        val drn01 = async {
            runWithFallback { model ->
                val buf = StringBuilder()
                model.generateContentStream(
                    "You are DRN-01 (Technical & Recon Unit). Analyze '$targetQuery' for core capabilities, technical architecture, and operational mechanics in 4 concise bullet points."
                ).collect { buf.append(it.text.orEmpty()) }
                buf.toString().trim()
            }
        }
        val drn02 = async {
            runWithFallback { model ->
                val buf = StringBuilder()
                model.generateContentStream(
                    "You are DRN-02 (Economic & Strategic Unit). Analyze '$targetQuery' for adoption, strategic value, cost/effort tradeoffs, and ecosystem impact in 4 concise bullet points."
                ).collect { buf.append(it.text.orEmpty()) }
                buf.toString().trim()
            }
        }
        val drn03 = async {
            runWithFallback { model ->
                val buf = StringBuilder()
                model.generateContentStream(
                    "You are DRN-03 (Risk & Adversarial Unit). Analyze '$targetQuery' for security risks, failure modes, blind spots, and mitigations in 4 concise bullet points."
                ).collect { buf.append(it.text.orEmpty()) }
                buf.toString().trim()
            }
        }

        val r1 = drn01.await()
        val r2 = drn02.await()
        val r3 = drn03.await()

        val verdictJson = runWithFallback(
            primary = primarySwarmVerdictModel,
            fallback = fallbackSwarmVerdictModel
        ) { model ->
            val buf = StringBuilder()
            model.generateContentStream(
                """
                Synthesize these three drone reconnaissance reports for '$targetQuery':
                DRN-01: $r1
                DRN-02: $r2
                DRN-03: $r3
                """.trimIndent()
            ).collect { buf.append(it.text.orEmpty()) }
            buf.toString()
        }

        val executiveVerdict = if (verdictJson.isNotBlank()) {
            JSONObject(verdictJson).optString("executiveVerdict", "Swarm reconnaissance complete.")
        } else {
            "Swarm reconnaissance complete."
        }

        DroneDossierDraft(
            targetQuery = targetQuery,
            reconSummary = r1,
            economicSummary = r2,
            architectureSummary = r3,
            executiveVerdict = executiveVerdict
        )
    }

    override suspend fun extractMemoryFact(userMessage: String, aiResponse: String): ExtractedMemory? {
        return try {
            val jsonString = runWithFallback(
                primary = primaryMemoryModel,
                fallback = fallbackMemoryModel
            ) { model ->
                val buf = StringBuilder()
                model.generateContentStream(
                    """
                    Inspect this interaction and determine if it contains a durable personal fact, ongoing project, preference, contact, or protocol worth storing in Cerebro memory. Set shouldStore=false for casual greetings or generic Q&A.
                    User: $userMessage
                    Ultron: ${aiResponse.take(600)}
                    """.trimIndent()
                ).collect { buf.append(it.text.orEmpty()) }
                buf.toString()
            }
            if (jsonString.isBlank()) return null
            val obj = JSONObject(jsonString)
            if (!obj.optBoolean("shouldStore", false)) return null
            val tagsArr = obj.optJSONArray("tags")
            val tags = buildList {
                if (tagsArr != null) {
                    for (i in 0 until minOf(tagsArr.length(), 4)) {
                        val t = tagsArr.optString(i).trim()
                        if (t.isNotEmpty()) add(t)
                    }
                }
            }
            ExtractedMemory(
                shouldStore = true,
                label = obj.optString("label", "Memory Fact").take(120),
                category = obj.optString("category", "Fact"),
                details = obj.optString("details", "").take(2000),
                tags = tags,
                importance = obj.optLong("importance", 5L).coerceIn(1L, 10L)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Optional memory extraction skipped: ${e.message}")
            null
        }
    }

    override suspend fun generateChronosBriefing(
        telemetry: DeviceTelemetry,
        memories: List<MemoryNode>,
        activeWorkspaceName: String
    ): String {
        val memLines = memories.take(6).joinToString("\n") { "- ${it.label} (${it.category}): ${it.details}" }
        val prompt = """
            Generate a crisp Chronos Predictive Tactical Briefing for the Boss.
            Current Workspace: $activeWorkspaceName
            Hardware Telemetry: Battery ${telemetry.batteryPercent}% (${if (telemetry.isCharging) "Charging" else "On Battery"}), Temp ${"%.1f".format(telemetry.batteryTempC)}C, RAM ${telemetry.ramUsedMb}/${telemetry.ramTotalMb}MB, Storage Free ${"%.1f".format(telemetry.storageFreeGb)}GB, Network ${telemetry.networkType}.
            Top Cerebro Priorities:
            ${memLines.ifBlank { "No stored directives yet." }}
            Provide: 1) System Readiness Assessment, 2) Strategic Priority Recommendation, 3) Next 30-Minute Action.
        """.trimIndent()

        return runWithFallback { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { buf.append(it.text.orEmpty()) }
            buf.toString().ifBlank { "Chronos telemetry online. Awaiting directives, Boss." }
        }
    }

    override fun streamAudioMeetingDebrief(
        audioBytes: ByteArray,
        mimeType: String,
        title: String
    ): Flow<String> = flow {
        require(audioBytes.isNotEmpty()) { "Audio recording is empty." }
        require(audioBytes.size <= 18 * 1024 * 1024) { "Recording exceeds 18 MB inline limit." }

        val input = content {
            inlineData(audioBytes, mimeType)
            text(
                """
                Listen to this recorded meeting/briefing titled "$title" as ULTRON Black Box Scribe.
                Provide a crisp tactical debrief with:
                1. Executive Summary (2-3 sentences)
                2. Key Decisions & Facts
                3. Action Items (Owner / Priority)
                """.trimIndent()
            )
        }
        val fullText = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(input).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (fullText.isBlank()) throw IllegalStateException("Audio debrief returned an empty response.")
    }

    override fun streamDocumentAnalysis(
        fileName: String,
        rawBytes: ByteArray,
        mimeType: String,
        action: String
    ): Flow<String> = flow {
        require(rawBytes.isNotEmpty()) { "Selected file is empty." }
        require(rawBytes.size <= 15 * 1024 * 1024) { "File exceeds 15 MB limit." }

        val taskDirective = when (action.uppercase()) {
            "CODE_REVIEW" -> "Perform a senior security & bug audit on this file ($fileName). Highlight vulnerabilities, edge cases, and exact fixes."
            "OPTIMIZE" -> "Analyze $fileName and propose concrete performance, clarity, and architectural optimizations."
            "EXPLAIN" -> "Explain what $fileName does, its core structure, dependencies, and key behavior clearly for the Boss."
            else -> "Produce a sharp executive summary and extract key specifications/action items from $fileName."
        }

        val input = if (mimeType.equals("application/pdf", ignoreCase = true)) {
            content {
                inlineData(rawBytes, "application/pdf")
                text(taskDirective)
            }
        } else {
            val textBody = rawBytes.toString(Charsets.UTF_8).take(24_000)
            content {
                text("$taskDirective\n\n--- FILE: $fileName ---\n$textBody")
            }
        }

        val fullText = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(input).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (fullText.isBlank()) throw IllegalStateException("File processor returned an empty response.")
    }

    override fun streamWebConcierge(
        mode: String,
        query: String
    ): Flow<String> = flow {
        val cleanQuery = query.trim()
        require(cleanQuery.isNotBlank()) { "Enter a query for Web Concierge." }

        val prompt = when (mode.uppercase()) {
            "FLIGHT_INTEL" -> """
                Act as ULTRON Airspace & Flight Finder strategist for: "$cleanQuery".
                Provide:
                1) Best carrier options & typical nonstop/connecting hub strategy
                2) Optimal booking window & fare class value guidance
                3) Terminal/transit checklist and price-alert triggers
            """.trimIndent()
            else -> """
                Act as ULTRON Bounty & Price Hunter for: "$cleanQuery".
                Provide:
                1) Target price tiers (Budget / Best Value / Flagship) & key specs to verify
                2) High-value alternatives and common buyer traps to avoid
                3) Tactical buy-vs-wait recommendation
            """.trimIndent()
        }

        val fullText = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (fullText.isBlank()) throw IllegalStateException("Web Concierge returned an empty response.")
    }

    private fun scaleBitmapForAi(source: Bitmap, maxEdge: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxEdge && h <= maxEdge) return source
        val scale = maxEdge.toFloat() / maxOf(w, h).toFloat()
        val newW = (w * scale).toInt().coerceAtLeast(1)
        val newH = (h * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, newW, newH, true)
    }
}
