package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONArray
import org.json.JSONObject

@Keep
@IgnoreExtraProperties
data class UltronSettings(
    @DocumentId val id: String = "settings",
    val userId: String = "",
    val wakeWordEnabled: Boolean = true,
    val wakeWord: String = "ultron",
    val noiseGateLevel: Long = 45L,
    val silentMicFeedback: Boolean = true,
    val overlayOpacityPercent: Long = 50L,
    val alwaysOnLockscreen: Boolean = true,
    val activeProvider: String = "GEMINI_FIREBASE",
    val customEndpoint: String = "",
    val hologramTheme: String = "AMBER_CYAN",
    val autoSelfModify: Boolean = true,
    val rotationSpeed: Double = 1.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HologramProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val prompt: String = "",
    val category: String = "OTHER",
    val summary: String = "",
    val geometryType: String = "CUBE_CORE",
    val blueprintJson: String = "{}",
    val primaryColorHex: String = "#FFB300",
    val accentColorHex: String = "#00E5FF",
    val savedToGallery: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommandLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "USER",
    val mode: String = "ONLINE_GEMINI",
    val content: String = "",
    val projectId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class Vec3(val x: Float, val y: Float, val z: Float)

data class MeshEdge(val from: Int, val to: Int, val highlight: Boolean = false)

data class BlueprintData(
    val title: String,
    val dimensions: String,
    val geometryType: String,
    val vertices: List<Vec3>,
    val edges: List<MeshEdge>,
    val components: List<String>,
    val materials: List<String>,
    val buildSteps: List<String>,
    val technicalSpec: String
) {
    fun toJsonString(): String {
        val root = JSONObject()
        root.put("title", title)
        root.put("dimensions", dimensions)
        root.put("geometryType", geometryType)
        val vArr = JSONArray()
        vertices.forEach { v ->
            vArr.put(JSONArray().apply {
                put(v.x.toDouble())
                put(v.y.toDouble())
                put(v.z.toDouble())
            })
        }
        root.put("vertices", vArr)
        val eArr = JSONArray()
        edges.forEach { e ->
            eArr.put(JSONArray().apply {
                put(e.from)
                put(e.to)
                put(if (e.highlight) 1 else 0)
            })
        }
        root.put("edges", eArr)
        root.put("components", JSONArray(components))
        root.put("materials", JSONArray(materials))
        root.put("buildSteps", JSONArray(buildSteps))
        root.put("technicalSpec", technicalSpec)
        return root.toString()
    }

    companion object {
        fun fromJsonString(raw: String, fallbackGeometry: String = "CUBE_CORE"): BlueprintData {
            return try {
                val obj = JSONObject(raw)
                val vArr = obj.optJSONArray("vertices")
                val verts = mutableListOf<Vec3>()
                if (vArr != null) {
                    for (i in 0 until vArr.length()) {
                        val pt = vArr.optJSONArray(i) ?: continue
                        if (pt.length() >= 3) {
                            verts.add(
                                Vec3(
                                    pt.optDouble(0, 0.0).toFloat(),
                                    pt.optDouble(1, 0.0).toFloat(),
                                    pt.optDouble(2, 0.0).toFloat()
                                )
                            )
                        }
                    }
                }
                val eArr = obj.optJSONArray("edges")
                val edgeList = mutableListOf<MeshEdge>()
                if (eArr != null) {
                    for (i in 0 until eArr.length()) {
                        val edge = eArr.optJSONArray(i) ?: continue
                        if (edge.length() >= 2) {
                            val from = edge.optInt(0, 0)
                            val to = edge.optInt(1, 0)
                            val hl = edge.optInt(2, 0) == 1
                            if (from in verts.indices && to in verts.indices) {
                                edgeList.add(MeshEdge(from, to, hl))
                            }
                        }
                    }
                }
                fun readStrList(key: String): List<String> {
                    val arr = obj.optJSONArray(key) ?: return emptyList()
                    return (0 until arr.length()).mapNotNull { idx ->
                        arr.optString(idx)?.takeIf { it.isNotBlank() }
                    }
                }
                BlueprintData(
                    title = obj.optString("title", "Hologram Blueprint"),
                    dimensions = obj.optString("dimensions", "120 × 120 × 120 mm"),
                    geometryType = obj.optString("geometryType", fallbackGeometry),
                    vertices = verts,
                    edges = edgeList,
                    components = readStrList("components"),
                    materials = readStrList("materials"),
                    buildSteps = readStrList("buildSteps"),
                    technicalSpec = obj.optString("technicalSpec", "")
                )
            } catch (_: Exception) {
                BlueprintData(
                    title = "Neural Core Mesh",
                    dimensions = "100 × 100 × 100 mm",
                    geometryType = fallbackGeometry,
                    vertices = emptyList(),
                    edges = emptyList(),
                    components = emptyList(),
                    materials = emptyList(),
                    buildSteps = emptyList(),
                    technicalSpec = ""
                )
            }
        }
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
