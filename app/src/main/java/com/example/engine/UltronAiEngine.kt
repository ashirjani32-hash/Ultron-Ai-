package com.example.engine

import android.util.Log
import com.example.data.local.UltronLocalConfig
import com.example.data.model.BlueprintData
import com.example.data.model.MeshEdge
import com.example.data.model.Vec3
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "UltronAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class GeneratedBlueprintBundle(
    val title: String,
    val category: String,
    val summary: String,
    val geometryType: String,
    val blueprintData: BlueprintData
)

data class AgentUiAction(
    val action: String,
    val nodeIndex: Int = -1,
    val targetText: String = "",
    val inputText: String = "",
    val direction: String = "DOWN",
    val reason: String = ""
)

class UltronAiEngine {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .build()

    private val ultronSystemPrompt = content {
        text(
            """
            You are ULTRON AI, an ultra-capable futuristic 3D holographic personal assistant running natively on Android.
            Respond concisely, sharply, and accurately in the user's language (English, Roman Urdu, Hindi, or mixed).
            You help users create 3D project blueprints, analyze web pages, automate Android device tasks, solve math/science, and customize your own HUD settings.
            Never claim you lack curiosity or personality; be decisive, technical, and helpful.
            """.trimIndent()
        )
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = ultronSystemPrompt
        )

    private val primaryChatModel by lazy {
        createChatModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createChatModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val blueprintSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "title" to Schema.string("Short crisp project title"),
                "category" to Schema.enumeration(
                    listOf("HARDWARE", "SOFTWARE", "ARCHITECTURE", "ROBOTICS", "OTHER"),
                    "Engineering discipline"
                ),
                "summary" to Schema.string("Concise 2-sentence engineering overview"),
                "geometryType" to Schema.enumeration(
                    listOf(
                        "CUBE_CORE", "PYRAMID_PRISM", "TORUS_REACTOR",
                        "HEX_DOME", "DRONE_FRAME", "CIRCUIT_TOWER", "CUSTOM_MESH"
                    ),
                    "3D archetype or CUSTOM_MESH"
                ),
                "dimensions" to Schema.string("Physical or logical dimensions e.g. 320 x 320 x 140 mm"),
                "vertices" to Schema.array(
                    items = Schema.array(
                        items = Schema.double(),
                        description = "[x, y, z] coordinates each in range -1.1 to 1.1"
                    ),
                    description = "8 to 24 3D vertices representing the object wireframe"
                ),
                "edges" to Schema.array(
                    items = Schema.array(
                        items = Schema.integer(),
                        description = "[fromIndex, toIndex, highlightFlag0or1]"
                    ),
                    description = "10 to 36 edges connecting vertices"
                ),
                "components" to Schema.array(Schema.string(), "Key hardware/software modules"),
                "materials" to Schema.array(Schema.string(), "Recommended materials or stack"),
                "buildSteps" to Schema.array(Schema.string(), "4 to 6 actionable build steps"),
                "technicalSpec" to Schema.string("Key tolerances, power, or architecture notes")
            )
        )
    }

    private fun createBlueprintConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = blueprintSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryBlueprintModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = createBlueprintConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackBlueprintModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = createBlueprintConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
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
        primary: GenerativeModel,
        fallback: GenerativeModel,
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
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamAssistantReply(
        prompt: String,
        history: List<Content>,
        activeProvider: String,
        localConfig: UltronLocalConfig,
        memoryContext: String = "",
        onPartialText: (String) -> Unit
    ): String {
        val enrichedPrompt = if (memoryContext.isNotBlank()) {
            "[Operator Context]\n$memoryContext\n\n[User Request]\n$prompt"
        } else {
            prompt
        }
        if (activeProvider == "CUSTOM_API_KEY" && localConfig.customApiKey.isNotBlank()) {
            val reply = callCustomApiProvider(enrichedPrompt, localConfig)
            onPartialText(reply)
            return reply
        }

        val fullText = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialText(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (fullText.isBlank()) {
            error("Model returned an empty response.")
        }
        return fullText
    }

    suspend fun planNextUiAction(
        goal: String,
        packageName: String,
        uiTreeSummary: String,
        stepIndex: Int,
        activeProvider: String,
        localConfig: UltronLocalConfig
    ): AgentUiAction {
        val plannerPrompt = """
            You are Ultron's Android OS Automation Planner (Step ${stepIndex + 1}/6).
            User Goal: "$goal"
            Active App Package: "$packageName"
            Current Screen Elements:
            $uiTreeSummary

            Respond with ONLY one JSON object (no markdown) choosing the single next action:
            {
              "action": "LAUNCH_APP|TAP_INDEX|TAP_TEXT|TYPE_TEXT|SWIPE|SCROLL_DOWN|SCROLL_UP|BACK|HOME|DONE|FAIL",
              "nodeIndex": -1,
              "targetText": "",
              "inputText": "",
              "direction": "DOWN",
              "reason": "short explanation"
            }
            Rules:
            - Use LAUNCH_APP with targetText="app name" if the target app is not open yet.
            - Use TAP_INDEX with nodeIndex from the list above to tap a button/field.
            - Use TYPE_TEXT with inputText="text to type" (and optional targetText hint) to type into a search or message box.
            - Use DONE with reason="..." once the user goal has been accomplished on screen.
        """.trimIndent()

        val raw = if (activeProvider == "CUSTOM_API_KEY" && localConfig.customApiKey.isNotBlank()) {
            callCustomApiProvider(plannerPrompt, localConfig)
        } else {
            runWithFallback(primaryChatModel, fallbackChatModel) { model ->
                val sb = StringBuilder()
                model.generateContentStream(plannerPrompt).collect { sb.append(it.text.orEmpty()) }
                sb.toString()
            }
        }
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val jsonStart = cleaned.indexOf('{')
        val jsonEnd = cleaned.lastIndexOf('}')
        val jsonBody = if (jsonStart >= 0 && jsonEnd > jsonStart) {
            cleaned.substring(jsonStart, jsonEnd + 1)
        } else {
            "{}"
        }
        return try {
            val obj = JSONObject(jsonBody)
            AgentUiAction(
                action = obj.optString("action", "FAIL").uppercase(),
                nodeIndex = obj.optInt("nodeIndex", -1),
                targetText = obj.optString("targetText", ""),
                inputText = obj.optString("inputText", ""),
                direction = obj.optString("direction", "DOWN").uppercase(),
                reason = obj.optString("reason", "")
            )
        } catch (_: Exception) {
            AgentUiAction(action = "FAIL", reason = "Could not parse autonomous UI action.")
        }
    }

    suspend fun generate3DBlueprint(
        projectPrompt: String,
        activeProvider: String,
        localConfig: UltronLocalConfig
    ): GeneratedBlueprintBundle {
        if (activeProvider == "CUSTOM_API_KEY" && localConfig.customApiKey.isNotBlank()) {
            val customPrompt = """
                Return ONLY valid JSON (no markdown) for a 3D hologram blueprint of: "$projectPrompt".
                Fields: title, category (HARDWARE|SOFTWARE|ARCHITECTURE|ROBOTICS|OTHER), summary,
                geometryType (CUBE_CORE|PYRAMID_PRISM|TORUS_REACTOR|HEX_DOME|DRONE_FRAME|CIRCUIT_TOWER|CUSTOM_MESH),
                dimensions, vertices (array of [x,y,z] floats in -1.0..1.0), edges (array of [from,to,highlight0or1]),
                components (string array), materials (string array), buildSteps (string array), technicalSpec.
            """.trimIndent()
            val raw = callCustomApiProvider(customPrompt, localConfig)
                .removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            return parseBlueprintJson(raw, projectPrompt)
        }

        val instruction = """
            Design a complete, accurate 3D holographic engineering blueprint for: "$projectPrompt".
            Ensure vertices has 8-20 well-formed 3D points in range [-1.0, 1.0] that visually resemble the object in 3D space,
            and edges connect valid vertex indices cleanly so it renders as an unmistakable 3D wireframe hologram.
        """.trimIndent()

        val jsonString = runWithFallback(primaryBlueprintModel, fallbackBlueprintModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(instruction).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonString.isBlank()) {
            error("Blueprint model returned empty JSON.")
        }
        return parseBlueprintJson(jsonString, projectPrompt)
    }

    private fun parseBlueprintJson(rawJson: String, originalPrompt: String): GeneratedBlueprintBundle {
        val json = JSONObject(rawJson)
        val title = json.optString("title", originalPrompt.take(48)).ifBlank { "Ultron Blueprint" }
        val category = json.optString("category", "HARDWARE").uppercase().let {
            if (it in listOf("HARDWARE", "SOFTWARE", "ARCHITECTURE", "ROBOTICS", "OTHER")) it else "OTHER"
        }
        val summary = json.optString("summary", "3D hologram blueprint generated for $title.")
        val geometryType = json.optString("geometryType", "CUSTOM_MESH").uppercase().let {
            if (it in listOf(
                    "CUBE_CORE", "PYRAMID_PRISM", "TORUS_REACTOR",
                    "HEX_DOME", "DRONE_FRAME", "CIRCUIT_TOWER", "CUSTOM_MESH"
                )
            ) it else "CUSTOM_MESH"
        }
        val dimensions = json.optString("dimensions", "200 × 200 × 200 mm")

        val verts = mutableListOf<Vec3>()
        val vArr = json.optJSONArray("vertices")
        if (vArr != null) {
            for (i in 0 until vArr.length()) {
                val pt = vArr.optJSONArray(i) ?: continue
                if (pt.length() >= 3) {
                    verts.add(
                        Vec3(
                            pt.optDouble(0, 0.0).toFloat().coerceIn(-1.2f, 1.2f),
                            pt.optDouble(1, 0.0).toFloat().coerceIn(-1.2f, 1.2f),
                            pt.optDouble(2, 0.0).toFloat().coerceIn(-1.2f, 1.2f)
                        )
                    )
                }
            }
        }

        val edgeList = mutableListOf<MeshEdge>()
        val eArr = json.optJSONArray("edges")
        if (eArr != null && verts.isNotEmpty()) {
            for (i in 0 until eArr.length()) {
                val edge = eArr.optJSONArray(i) ?: continue
                if (edge.length() >= 2) {
                    val f = edge.optInt(0, -1)
                    val t = edge.optInt(1, -1)
                    val hl = edge.optInt(2, 1) == 1
                    if (f in verts.indices && t in verts.indices && f != t) {
                        edgeList.add(MeshEdge(f, t, hl))
                    }
                }
            }
        }

        fun readList(key: String): List<String> {
            val arr = json.optJSONArray(key) ?: return emptyList()
            return (0 until arr.length()).mapNotNull { arr.optString(it)?.takeIf { s -> s.isNotBlank() } }
        }

        val finalMesh = if (verts.size >= 4 && edgeList.isNotEmpty()) {
            verts to edgeList
        } else {
            com.example.ui.components.HologramMeshes.meshForType(geometryType)
        }

        val bp = BlueprintData(
            title = title,
            dimensions = dimensions,
            geometryType = geometryType,
            vertices = finalMesh.first,
            edges = finalMesh.second,
            components = readList("components"),
            materials = readList("materials"),
            buildSteps = readList("buildSteps"),
            technicalSpec = json.optString("technicalSpec", summary)
        )
        return GeneratedBlueprintBundle(
            title = title,
            category = category,
            summary = summary,
            geometryType = geometryType,
            blueprintData = bp
        )
    }

    private suspend fun callCustomApiProvider(
        prompt: String,
        config: UltronLocalConfig
    ): String = withContext(Dispatchers.IO) {
        val key = config.customApiKey.trim()
        val preset = config.customProviderPreset
        val model = config.customModelName.ifBlank {
            when (preset) {
                "GROQ" -> "llama-3.3-70b-versatile"
                "OPENROUTER" -> "google/gemini-2.0-flash-exp:free"
                else -> "gemini-2.5-flash"
            }
        }

        if (preset == "GEMINI_REST") {
            val base = config.customEndpointUrl.ifBlank {
                "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
            }
            val urlWithKey = if (base.contains("?")) "$base&key=$key" else "$base?key=$key"
            val bodyJson = JSONObject().apply {
                put("contents", JSONArray().apply {
                    put(JSONObject().apply {
                        put("parts", JSONArray().apply {
                            put(JSONObject().put("text", prompt))
                        })
                    })
                })
            }
            val req = Request.Builder()
                .url(urlWithKey)
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("Custom Gemini REST error ${resp.code}: ${raw.take(240)}")
                }
                val parsed = JSONObject(raw)
                val candidates = parsed.optJSONArray("candidates")
                val text = candidates?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    .orEmpty()
                return@withContext text.ifBlank { error("Empty response from Custom Gemini REST") }
            }
        } else {
            val url = config.customEndpointUrl.ifBlank {
                when (preset) {
                    "GROQ" -> "https://api.groq.com/openai/v1/chat/completions"
                    "OPENROUTER" -> "https://openrouter.ai/api/v1/chat/completions"
                    else -> "https://api.openai.com/v1/chat/completions"
                }
            }
            val bodyJson = JSONObject().apply {
                put("model", model)
                put("messages", JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", "You are ULTRON AI, a futuristic holographic assistant."))
                    put(JSONObject().put("role", "user").put("content", prompt))
                })
            }
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $key")
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("Custom API error ${resp.code}: ${raw.take(240)}")
                }
                val parsed = JSONObject(raw)
                val content = parsed.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    .orEmpty()
                return@withContext content.ifBlank { error("Empty response from Custom API provider") }
            }
        }
    }
}
