package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import com.example.data.model.BlueprintData
import com.example.data.model.MeshEdge
import com.example.data.model.Vec3
import com.example.ui.theme.HologramPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object HologramMeshes {
    fun meshForType(type: String, custom: BlueprintData? = null): Pair<List<Vec3>, List<MeshEdge>> {
        if (custom != null && custom.vertices.size >= 4 && custom.edges.isNotEmpty()) {
            return custom.vertices to custom.edges
        }
        return when (type.uppercase()) {
            "PYRAMID_PRISM" -> {
                val verts = listOf(
                    Vec3(0f, -1.0f, 0f),
                    Vec3(0.9f, 0.7f, 0.9f),
                    Vec3(-0.9f, 0.7f, 0.9f),
                    Vec3(-0.9f, 0.7f, -0.9f),
                    Vec3(0.9f, 0.7f, -0.9f),
                    Vec3(0f, 0.15f, 0f),
                    Vec3(0f, 1.0f, 0f)
                )
                val edges = listOf(
                    MeshEdge(0, 1, true), MeshEdge(0, 2, true), MeshEdge(0, 3, true), MeshEdge(0, 4, true),
                    MeshEdge(1, 2), MeshEdge(2, 3), MeshEdge(3, 4), MeshEdge(4, 1),
                    MeshEdge(1, 6), MeshEdge(2, 6), MeshEdge(3, 6), MeshEdge(4, 6),
                    MeshEdge(0, 5, true), MeshEdge(5, 6, true)
                )
                verts to edges
            }

            "TORUS_REACTOR" -> {
                val verts = mutableListOf<Vec3>()
                val edges = mutableListOf<MeshEdge>()
                val rings = 8
                val segs = 10
                val majorR = 0.78f
                val minorR = 0.30f
                for (i in 0 until rings) {
                    val theta = (2.0 * PI * i / rings).toFloat()
                    for (j in 0 until segs) {
                        val phi = (2.0 * PI * j / segs).toFloat()
                        val r = majorR + minorR * cos(phi)
                        verts.add(Vec3(r * cos(theta), minorR * sin(phi), r * sin(theta)))
                    }
                }
                for (i in 0 until rings) {
                    val nextI = (i + 1) % rings
                    for (j in 0 until segs) {
                        val nextJ = (j + 1) % segs
                        val cur = i * segs + j
                        edges.add(MeshEdge(cur, i * segs + nextJ, j % 3 == 0))
                        edges.add(MeshEdge(cur, nextI * segs + j, i % 2 == 0))
                    }
                }
                verts to edges
            }

            "HEX_DOME" -> {
                val verts = mutableListOf<Vec3>()
                val edges = mutableListOf<MeshEdge>()
                verts.add(Vec3(0f, -0.95f, 0f)) // top apex
                val layers = listOf(-0.45f to 0.65f, 0.15f to 0.95f, 0.65f to 0.88f)
                layers.forEach { (y, rad) ->
                    for (k in 0 until 6) {
                        val a = (PI / 3.0 * k).toFloat()
                        verts.add(Vec3(rad * cos(a), y, rad * sin(a)))
                    }
                }
                // Connect apex to layer 0
                for (k in 0 until 6) {
                    edges.add(MeshEdge(0, 1 + k, true))
                }
                // Connect rings & verticals
                for (layer in 0 until 3) {
                    val base = 1 + layer * 6
                    for (k in 0 until 6) {
                        val next = (k + 1) % 6
                        edges.add(MeshEdge(base + k, base + next, layer == 1))
                        if (layer < 2) {
                            edges.add(MeshEdge(base + k, base + 6 + k, false))
                            edges.add(MeshEdge(base + k, base + 6 + next, false))
                        }
                    }
                }
                verts to edges
            }

            "DRONE_FRAME" -> {
                val verts = listOf(
                    // Central fuselage box (0..7)
                    Vec3(-0.28f, -0.14f, -0.35f), Vec3(0.28f, -0.14f, -0.35f),
                    Vec3(0.28f, -0.14f, 0.35f), Vec3(-0.28f, -0.14f, 0.35f),
                    Vec3(-0.22f, 0.14f, -0.30f), Vec3(0.22f, 0.14f, -0.30f),
                    Vec3(0.22f, 0.14f, 0.30f), Vec3(-0.22f, 0.14f, 0.30f),
                    // 4 rotor hubs (8..11)
                    Vec3(-0.92f, -0.18f, -0.85f), Vec3(0.92f, -0.18f, -0.85f),
                    Vec3(0.92f, -0.18f, 0.85f), Vec3(-0.92f, -0.18f, 0.85f),
                    // Rotor tips / ring markers (12..19)
                    Vec3(-1.18f, -0.22f, -0.85f), Vec3(-0.66f, -0.22f, -0.85f),
                    Vec3(1.18f, -0.22f, -0.85f), Vec3(0.66f, -0.22f, -0.85f),
                    Vec3(1.18f, -0.22f, 0.85f), Vec3(0.66f, -0.22f, 0.85f),
                    Vec3(-1.18f, -0.22f, 0.85f), Vec3(-0.66f, -0.22f, 0.85f)
                )
                val edges = listOf(
                    MeshEdge(0, 1, true), MeshEdge(1, 2, true), MeshEdge(2, 3, true), MeshEdge(3, 0, true),
                    MeshEdge(4, 5), MeshEdge(5, 6), MeshEdge(6, 7), MeshEdge(7, 4),
                    MeshEdge(0, 4), MeshEdge(1, 5), MeshEdge(2, 6), MeshEdge(3, 7),
                    // Arms
                    MeshEdge(0, 8, true), MeshEdge(1, 9, true), MeshEdge(2, 10, true), MeshEdge(3, 11, true),
                    // Rotor blades
                    MeshEdge(12, 13, true), MeshEdge(14, 15, true), MeshEdge(16, 17, true), MeshEdge(18, 19, true)
                )
                verts to edges
            }

            "CIRCUIT_TOWER" -> {
                val verts = listOf(
                    // Outer tall prism
                    Vec3(-0.55f, -0.95f, -0.55f), Vec3(0.55f, -0.95f, -0.55f),
                    Vec3(0.55f, -0.95f, 0.55f), Vec3(-0.55f, -0.95f, 0.55f),
                    Vec3(-0.68f, 0.85f, -0.68f), Vec3(0.68f, 0.85f, -0.68f),
                    Vec3(0.68f, 0.85f, 0.68f), Vec3(-0.68f, 0.85f, 0.68f),
                    // Mid wafer
                    Vec3(-0.62f, 0f, -0.62f), Vec3(0.62f, 0f, -0.62f),
                    Vec3(0.62f, 0f, 0.62f), Vec3(-0.62f, 0f, 0.62f),
                    // Core spire
                    Vec3(0f, -1.15f, 0f), Vec3(0f, 0.95f, 0f)
                )
                val edges = listOf(
                    MeshEdge(0, 1, true), MeshEdge(1, 2, true), MeshEdge(2, 3, true), MeshEdge(3, 0, true),
                    MeshEdge(4, 5), MeshEdge(5, 6), MeshEdge(6, 7), MeshEdge(7, 4),
                    MeshEdge(0, 4, true), MeshEdge(1, 5, true), MeshEdge(2, 6, true), MeshEdge(3, 7, true),
                    MeshEdge(8, 9, true), MeshEdge(9, 10, true), MeshEdge(10, 11, true), MeshEdge(11, 8, true),
                    MeshEdge(12, 13, true)
                )
                verts to edges
            }

            "GYRO_REACTOR" -> {
                val verts = mutableListOf<Vec3>()
                val edges = mutableListOf<MeshEdge>()
                val segs = 12
                // 3 orthogonal gyro rings (XY, XZ, YZ planes)
                val radii = listOf(0.95f, 0.72f, 0.48f)
                // Ring 0: XY plane
                for (i in 0 until segs) {
                    val a = (2.0 * PI * i / segs).toFloat()
                    verts.add(Vec3(radii[0] * cos(a), radii[0] * sin(a), 0f))
                }
                // Ring 1: XZ plane
                for (i in 0 until segs) {
                    val a = (2.0 * PI * i / segs).toFloat()
                    verts.add(Vec3(radii[1] * cos(a), 0f, radii[1] * sin(a)))
                }
                // Ring 2: YZ plane
                for (i in 0 until segs) {
                    val a = (2.0 * PI * i / segs).toFloat()
                    verts.add(Vec3(0f, radii[2] * cos(a), radii[2] * sin(a)))
                }
                // Inner octahedron core (indices 36..41)
                val c = 0.24f
                verts.addAll(
                    listOf(
                        Vec3(0f, -c, 0f), Vec3(c, 0f, 0f), Vec3(0f, 0f, c),
                        Vec3(-c, 0f, 0f), Vec3(0f, 0f, -c), Vec3(0f, c, 0f)
                    )
                )
                for (r in 0 until 3) {
                    val base = r * segs
                    for (i in 0 until segs) {
                        edges.add(MeshEdge(base + i, base + ((i + 1) % segs), r != 1))
                    }
                }
                // Cross-gimbals
                edges.add(MeshEdge(0, 12, true)); edges.add(MeshEdge(6, 18, true))
                edges.add(MeshEdge(15, 24, true)); edges.add(MeshEdge(21, 30, true))
                // Octahedron core edges
                val o = 36
                for (i in 1..4) {
                    val next = if (i == 4) 1 else i + 1
                    edges.add(MeshEdge(o, o + i, true))
                    edges.add(MeshEdge(o + 5, o + i, true))
                    edges.add(MeshEdge(o + i, o + next, true))
                }
                verts to edges
            }

            "ULTRON_BUST" -> {
                val verts = listOf(
                    // Crown & brow crest (0..5)
                    Vec3(0f, -0.95f, 0.1f), Vec3(-0.34f, -0.82f, 0f), Vec3(0.34f, -0.82f, 0f),
                    Vec3(-0.46f, -0.45f, 0.25f), Vec3(0f, -0.34f, 0.42f), Vec3(0.46f, -0.45f, 0.25f),
                    // Cheek & jaw plate (6..9)
                    Vec3(-0.38f, -0.02f, 0.24f), Vec3(0.38f, -0.02f, 0.24f),
                    Vec3(-0.18f, 0.28f, 0.34f), Vec3(0.18f, 0.28f, 0.34f),
                    // Back cranium (10..11)
                    Vec3(-0.36f, -0.48f, -0.36f), Vec3(0.36f, -0.48f, -0.36f),
                    // Armored shoulders & chest reactor (12..16)
                    Vec3(-0.92f, 0.62f, -0.05f), Vec3(0.92f, 0.62f, -0.05f),
                    Vec3(-0.48f, 0.92f, 0.22f), Vec3(0.48f, 0.92f, 0.22f),
                    Vec3(0f, 0.66f, 0.38f)
                )
                val edges = listOf(
                    // Head silhouette
                    MeshEdge(0, 1, true), MeshEdge(0, 2, true),
                    MeshEdge(1, 3, true), MeshEdge(2, 5, true),
                    MeshEdge(3, 4, true), MeshEdge(4, 5, true),
                    MeshEdge(0, 4, false),
                    // Cheek & jaw
                    MeshEdge(3, 6, true), MeshEdge(5, 7, true),
                    MeshEdge(6, 8, true), MeshEdge(7, 9, true), MeshEdge(8, 9, true),
                    // Visor eye slits
                    MeshEdge(3, 7, false), MeshEdge(5, 6, false),
                    // Rear helmet
                    MeshEdge(1, 10, false), MeshEdge(2, 11, false),
                    MeshEdge(10, 11, false), MeshEdge(6, 10, false), MeshEdge(7, 11, false),
                    // Shoulders & chest core
                    MeshEdge(8, 12, true), MeshEdge(9, 13, true),
                    MeshEdge(12, 14, true), MeshEdge(13, 15, true),
                    MeshEdge(14, 15, true),
                    MeshEdge(8, 16, true), MeshEdge(9, 16, true),
                    MeshEdge(14, 16, true), MeshEdge(15, 16, true)
                )
                verts to edges
            }

            else -> {
                // CUBE_CORE — Signature nested holographic cube + internal data wireframe (matches reference screenshot!)
                val s = 0.74f
                val inner = 0.38f
                val verts = listOf(
                    // Outer cube (0..7)
                    Vec3(-s, -s, -s), Vec3(s, -s, -s), Vec3(s, s, -s), Vec3(-s, s, -s),
                    Vec3(-s, -s, s), Vec3(s, -s, s), Vec3(s, s, s), Vec3(-s, s, s),
                    // Inner suspended blueprint core (8..15)
                    Vec3(-inner, -inner, -inner), Vec3(inner, -inner, -inner),
                    Vec3(inner, inner, -inner), Vec3(-inner, inner, -inner),
                    Vec3(-inner, -inner, inner), Vec3(inner, -inner, inner),
                    Vec3(inner, inner, inner), Vec3(-inner, inner, inner)
                )
                val edges = listOf(
                    MeshEdge(0, 1, true), MeshEdge(1, 2, true), MeshEdge(2, 3, true), MeshEdge(3, 0, true),
                    MeshEdge(4, 5, true), MeshEdge(5, 6, true), MeshEdge(6, 7, true), MeshEdge(7, 4, true),
                    MeshEdge(0, 4, true), MeshEdge(1, 5, true), MeshEdge(2, 6, true), MeshEdge(3, 7, true),
                    // Inner cube
                    MeshEdge(8, 9), MeshEdge(9, 10), MeshEdge(10, 11), MeshEdge(11, 8),
                    MeshEdge(12, 13), MeshEdge(13, 14), MeshEdge(14, 15), MeshEdge(15, 12),
                    MeshEdge(8, 12), MeshEdge(9, 13), MeshEdge(10, 14), MeshEdge(11, 15),
                    // Quantum diagonal struts
                    MeshEdge(0, 8), MeshEdge(2, 10), MeshEdge(5, 13), MeshEdge(7, 15)
                )
                verts to edges
            }
        }
    }
}

private fun rotatePoint(v: Vec3, rx: Float, ry: Float, rz: Float): Vec3 {
    // Rotate X
    val cosX = cos(rx)
    val sinX = sin(rx)
    val y1 = v.y * cosX - v.z * sinX
    val z1 = v.y * sinX + v.z * cosX
    val x1 = v.x

    // Rotate Y
    val cosY = cos(ry)
    val sinY = sin(ry)
    val x2 = x1 * cosY + z1 * sinY
    val z2 = -x1 * sinY + z1 * cosY
    val y2 = y1

    // Rotate Z
    val cosZ = cos(rz)
    val sinZ = sin(rz)
    val x3 = x2 * cosZ - y2 * sinZ
    val y3 = x2 * sinZ + y2 * cosZ
    return Vec3(x3, y3, z2)
}

@Composable
fun Hologram3DCanvas(
    palette: HologramPalette,
    geometryType: String = "CUBE_CORE",
    blueprintData: BlueprintData? = null,
    rotationSpeed: Float = 1.0f,
    audioAmplitude: Float = 0f,
    isThinking: Boolean = false,
    isSleeping: Boolean = false,
    interactive: Boolean = true,
    animate: Boolean = true,
    alphaMultiplier: Float = 1f,
    modifier: Modifier = Modifier
) {
    var autoTime by remember { mutableFloatStateOf(0f) }
    var manualYaw by remember { mutableFloatStateOf(0.55f) }
    var manualPitch by remember { mutableFloatStateOf(0.38f) }

    LaunchedEffect(animate, rotationSpeed, isThinking, isSleeping) {
        if (!animate) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                    val speedFactor = when {
                        isSleeping -> 0.18f
                        isThinking -> rotationSpeed * 2.4f
                        else -> rotationSpeed
                    }
                    autoTime += dt * speedFactor
                }
                lastNanos = nanos
            }
        }
    }

    val (vertices, edges) = remember(geometryType, blueprintData) {
        HologramMeshes.meshForType(geometryType, blueprintData)
    }

    val renderCache = remember(vertices.size, edges.size) {
        HologramRenderCache(vertices.size, edges.size)
    }

    val dragModifier = if (interactive) {
        modifier.pointerInput(Unit) {
            detectDragGestures { change, dragAmount ->
                change.consume()
                manualYaw += dragAmount.x * 0.008f
                manualPitch = (manualPitch + dragAmount.y * 0.008f).coerceIn(-1.4f, 1.4f)
            }
        }
    } else {
        modifier
    }

    Canvas(modifier = dragModifier.fillMaxSize()) {
        drawHologramStage(
            cache = renderCache,
            palette = palette,
            vertices = vertices,
            edges = edges,
            time = autoTime,
            pitch = manualPitch + sin(autoTime * 0.65f) * 0.14f,
            yaw = manualYaw + autoTime * 0.72f,
            roll = sin(autoTime * 0.45f) * 0.16f,
            audioAmplitude = audioAmplitude,
            isThinking = isThinking,
            isSleeping = isSleeping,
            alphaMultiplier = alphaMultiplier
        )
    }
}

private class HologramRenderCache(vertexCount: Int, edgeCount: Int) {
    val projX = FloatArray(vertexCount.coerceAtLeast(1))
    val projY = FloatArray(vertexCount.coerceAtLeast(1))
    val projZ = FloatArray(vertexCount.coerceAtLeast(1))
    val edgeOrder = IntArray(edgeCount.coerceAtLeast(1)) { it }
    val edgeDepths = FloatArray(edgeCount.coerceAtLeast(1))
    val conePath = Path()

    var cachedW = -1f
    var cachedH = -1f
    var cachedPrimary = Color.Unspecified
    var cachedSecondary = Color.Unspecified
    var cachedGlow = Color.Unspecified
    var cachedAlpha = -1f

    var ambientBrush: Brush? = null
    var coneBrush: Brush? = null
    var baseDiscBrush: Brush? = null
}

private fun DrawScope.drawHologramStage(
    cache: HologramRenderCache,
    palette: HologramPalette,
    vertices: List<Vec3>,
    edges: List<MeshEdge>,
    time: Float,
    pitch: Float,
    yaw: Float,
    roll: Float,
    audioAmplitude: Float,
    isThinking: Boolean,
    isSleeping: Boolean,
    alphaMultiplier: Float
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val minDim = min(w, h)
    val center = Offset(w / 2f, h * 0.45f)
    val pedestalCenter = Offset(w / 2f, h * 0.74f)
    val masterAlpha = (if (isSleeping) 0.28f else 1f) * alphaMultiplier.coerceIn(0.05f, 1f)

    // Rebuild cached gradients & cone path only when canvas size, palette, or masterAlpha changes
    if (cache.cachedW != w || cache.cachedH != h ||
        cache.cachedPrimary != palette.primary ||
        cache.cachedSecondary != palette.secondary ||
        cache.cachedGlow != palette.glow ||
        cache.cachedAlpha != masterAlpha
    ) {
        cache.cachedW = w
        cache.cachedH = h
        cache.cachedPrimary = palette.primary
        cache.cachedSecondary = palette.secondary
        cache.cachedGlow = palette.glow
        cache.cachedAlpha = masterAlpha

        cache.ambientBrush = Brush.radialGradient(
            colors = listOf(
                palette.primary.copy(alpha = 0.22f * masterAlpha),
                palette.secondary.copy(alpha = 0.10f * masterAlpha),
                Color.Transparent
            ),
            center = center,
            radius = minDim * 0.65f
        )

        cache.conePath.reset()
        cache.conePath.moveTo(pedestalCenter.x - minDim * 0.16f, pedestalCenter.y)
        cache.conePath.lineTo(center.x - minDim * 0.34f, center.y - minDim * 0.18f)
        cache.conePath.lineTo(center.x + minDim * 0.34f, center.y - minDim * 0.18f)
        cache.conePath.lineTo(pedestalCenter.x + minDim * 0.16f, pedestalCenter.y)
        cache.conePath.close()

        cache.coneBrush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                palette.secondary.copy(alpha = 0.08f * masterAlpha),
                palette.primary.copy(alpha = 0.24f * masterAlpha)
            ),
            startY = center.y - minDim * 0.20f,
            endY = pedestalCenter.y
        )

        cache.baseDiscBrush = Brush.radialGradient(
            colors = listOf(
                palette.glow.copy(alpha = 0.72f * masterAlpha),
                palette.primary.copy(alpha = 0.28f * masterAlpha),
                Color.Transparent
            ),
            center = pedestalCenter,
            radius = minDim * 0.22f
        )
    }

    // 1. Ambient atmospheric radial field
    cache.ambientBrush?.let { brush ->
        drawCircle(
            brush = brush,
            radius = minDim * 0.65f,
            center = center
        )
    }

    // 2. Volumetric projection cone from LED base to hologram core
    cache.coneBrush?.let { brush ->
        drawPath(path = cache.conePath, brush = brush)
    }

    // 3. LED Holographic Emitter Pedestal Rings (perspective ellipses)
    val ringFracs = floatArrayOf(0.42f, 0.34f, 0.25f, 0.17f, 0.10f)
    for (idx in ringFracs.indices) {
        val rx = minDim * ringFracs[idx]
        val ry = rx * 0.25f
        val ringColor = if (idx >= 2) palette.primary else palette.secondary
        val pulse = 1f + sin(time * 3f + idx) * 0.03f + audioAmplitude * 0.06f
        val topLeft = Offset(pedestalCenter.x - rx * pulse, pedestalCenter.y - ry * pulse)
        val ovalSize = androidx.compose.ui.geometry.Size(rx * 2f * pulse, ry * 2f * pulse)
        drawOval(
            color = ringColor.copy(alpha = (0.28f + idx * 0.12f) * masterAlpha),
            topLeft = topLeft,
            size = ovalSize,
            style = Stroke(width = if (idx >= 3) 4.5f else 2.2f)
        )
    }

    // Glowing LED base core disc
    cache.baseDiscBrush?.let { brush ->
        drawOval(
            brush = brush,
            topLeft = Offset(pedestalCenter.x - minDim * 0.20f, pedestalCenter.y - minDim * 0.055f),
            size = androidx.compose.ui.geometry.Size(minDim * 0.40f, minDim * 0.11f)
        )
    }

    // 4. Outer Orbital Arcs & Dome Halo surrounding the 3D object
    val domeRadius = minDim * 0.36f * (1f + audioAmplitude * 0.07f)
    drawCircle(
        color = palette.secondary.copy(alpha = 0.22f * masterAlpha),
        radius = domeRadius,
        center = center,
        style = Stroke(width = 2.0f)
    )
    drawArc(
        color = palette.primary.copy(alpha = 0.65f * masterAlpha),
        startAngle = (time * 48f) % 360f,
        sweepAngle = 110f,
        useCenter = false,
        topLeft = Offset(center.x - domeRadius * 1.12f, center.y - domeRadius * 1.12f),
        size = androidx.compose.ui.geometry.Size(domeRadius * 2.24f, domeRadius * 2.24f),
        style = Stroke(width = 3.2f, cap = StrokeCap.Round)
    )
    drawArc(
        color = palette.secondary.copy(alpha = 0.60f * masterAlpha),
        startAngle = ((-time * 36f) + 180f) % 360f,
        sweepAngle = 95f,
        useCenter = false,
        topLeft = Offset(center.x - domeRadius * 1.05f, center.y - domeRadius * 1.05f),
        size = androidx.compose.ui.geometry.Size(domeRadius * 2.10f, domeRadius * 2.10f),
        style = Stroke(width = 2.4f, cap = StrokeCap.Round)
    )

    // 5. Floating Hologram Telemetry Particles
    for (p in 0 until 20) {
        val angle = p * 0.78f + time * (0.4f + (p % 3) * 0.2f)
        val dist = minDim * (0.18f + (p % 7) * 0.045f)
        val px = center.x + cos(angle) * dist
        val py = center.y + sin(angle * 1.3f) * dist * 0.72f - ((time * 18f + p * 11f) % (minDim * 0.18f))
        val pColor = if (p % 2 == 0) palette.glow else palette.secondary
        drawCircle(
            color = pColor.copy(alpha = (0.35f + (p % 4) * 0.14f) * masterAlpha),
            radius = if (p % 3 == 0) 3.2f else 1.8f,
            center = Offset(px, py)
        )
    }

    // 6. Project & Render the 3D Mesh in Perspective using zero-allocation buffers
    val meshScale = minDim * (0.21f + audioAmplitude * 0.03f)
    val cameraDist = 3.4f
    val floatOffsetY = sin(time * 1.8f) * (minDim * 0.018f)

    val cosX = cos(pitch)
    val sinX = sin(pitch)
    val cosY = cos(yaw)
    val sinY = sin(yaw)
    val cosZ = cos(roll)
    val sinZ = sin(roll)

    val vCount = min(vertices.size, cache.projX.size)
    for (i in 0 until vCount) {
        val v = vertices[i]
        val y1 = v.y * cosX - v.z * sinX
        val z1 = v.y * sinX + v.z * cosX
        val x2 = v.x * cosY + z1 * sinY
        val z2 = -v.x * sinY + z1 * cosY
        val x3 = x2 * cosZ - y1 * sinZ
        val y3 = x2 * sinZ + y1 * cosZ
        val zFactor = cameraDist / (cameraDist - z2).coerceAtLeast(0.8f)
        cache.projX[i] = center.x + x3 * meshScale * zFactor
        cache.projY[i] = center.y + floatOffsetY + y3 * meshScale * zFactor
        cache.projZ[i] = z2
    }

    val eCount = min(edges.size, cache.edgeOrder.size)
    for (i in 0 until eCount) {
        val edge = edges[i]
        cache.edgeOrder[i] = i
        cache.edgeDepths[i] = if (edge.from < vCount && edge.to < vCount) {
            (cache.projZ[edge.from] + cache.projZ[edge.to]) * 0.5f
        } else 0f
    }

    // Simple in-place insertion sort on small edge count (zero object allocation!)
    for (i in 1 until eCount) {
        val keyIdx = cache.edgeOrder[i]
        val keyDepth = cache.edgeDepths[keyIdx]
        var j = i - 1
        while (j >= 0 && cache.edgeDepths[cache.edgeOrder[j]] > keyDepth) {
            cache.edgeOrder[j + 1] = cache.edgeOrder[j]
            j--
        }
        cache.edgeOrder[j + 1] = keyIdx
    }

    for (i in 0 until eCount) {
        val edge = edges[cache.edgeOrder[i]]
        if (edge.from !in 0 until vCount || edge.to !in 0 until vCount) continue
        val p1 = Offset(cache.projX[edge.from], cache.projY[edge.from])
        val p2 = Offset(cache.projX[edge.to], cache.projY[edge.to])
        val depthNorm = (((cache.projZ[edge.from] + cache.projZ[edge.to]) * 0.5f + 1.2f) / 2.4f).coerceIn(0.25f, 1.0f)
        val baseColor = when {
            isThinking -> if (edge.highlight) palette.secondary else palette.primary
            edge.highlight -> palette.primary
            else -> palette.secondary
        }
        // Outer soft neon bloom stroke
        drawLine(
            color = baseColor.copy(alpha = depthNorm * 0.30f * masterAlpha),
            start = p1,
            end = p2,
            strokeWidth = if (edge.highlight) 9f else 6f,
            cap = StrokeCap.Round
        )
        // Sharp bright inner laser edge
        drawLine(
            color = (if (edge.highlight) palette.glow else baseColor).copy(alpha = depthNorm * 0.92f * masterAlpha),
            start = p1,
            end = p2,
            strokeWidth = if (edge.highlight) 3.2f else 1.8f,
            cap = StrokeCap.Round
        )
    }

    // Render glowing vertex nodes
    for (i in 0 until vCount) {
        val depthNorm = ((cache.projZ[i] + 1.2f) / 2.4f).coerceIn(0.3f, 1f)
        drawCircle(
            color = palette.glow.copy(alpha = depthNorm * 0.95f * masterAlpha),
            radius = 3.8f * depthNorm,
            center = Offset(cache.projX[i], cache.projY[i])
        )
    }
}

/**
 * Renders a high-resolution 1080x1080 holographic blueprint card bitmap for saving to the device Gallery.
 */
fun renderBlueprintToBitmap(
    title: String,
    category: String,
    summary: String,
    blueprint: BlueprintData,
    palette: HologramPalette
): Bitmap {
    val size = 1080
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)

    // Deep obsidian background
    canvas.drawColor(0xFF04070D.toInt())

    val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.secondary.copy(alpha = 0.12f).toArgb()
        strokeWidth = 1.5f
    }
    for (g in 0..size step 54) {
        canvas.drawLine(g.toFloat(), 0f, g.toFloat(), size.toFloat(), gridPaint)
        canvas.drawLine(0f, g.toFloat(), size.toFloat(), g.toFloat(), gridPaint)
    }

    val (verts, edges) = HologramMeshes.meshForType(blueprint.geometryType, blueprint)
    val cx = size / 2f
    val cy = size * 0.45f
    val scale = size * 0.22f
    val projected = verts.map { v ->
        val r = rotatePoint(v, 0.42f, 0.68f, 0.12f)
        val zf = 3.4f / (3.4f - r.z).coerceAtLeast(0.8f)
        Offset(cx + r.x * scale * zf, cy + r.y * scale * zf)
    }

    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = palette.primary.copy(alpha = 0.55f).toArgb()
        strokeWidth = 3f
    }
    canvas.drawOval(cx - 260f, size * 0.72f - 62f, cx + 260f, size * 0.72f + 62f, ringPaint)
    ringPaint.color = palette.secondary.copy(alpha = 0.45f).toArgb()
    canvas.drawOval(cx - 330f, size * 0.72f - 82f, cx + 330f, size * 0.72f + 82f, ringPaint)

    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 10f
    }
    val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 3.5f
    }
    edges.forEach { edge ->
        val p1 = projected[edge.from]
        val p2 = projected[edge.to]
        val c = if (edge.highlight) palette.primary else palette.secondary
        glowPaint.color = c.copy(alpha = 0.30f).toArgb()
        edgePaint.color = (if (edge.highlight) palette.glow else c).toArgb()
        canvas.drawLine(p1.x, p1.y, p2.x, p2.y, glowPaint)
        canvas.drawLine(p1.x, p1.y, p2.x, p2.y, edgePaint)
    }

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.glow.toArgb()
        textSize = 44f
        isFakeBoldText = true
    }
    val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.secondary.toArgb()
        textSize = 26f
    }
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE6EEF8.toInt()
        textSize = 24f
    }

    canvas.drawText("ULTRON AI // 3D HOLOGRAM BLUEPRINT", 56f, 76f, metaPaint)
    canvas.drawText(title.take(36), 56f, 130f, titlePaint)
    canvas.drawText("CATEGORY: $category   •   DIM: ${blueprint.dimensions}", 56f, 890f, metaPaint)
    canvas.drawText(summary.take(78), 56f, 940f, bodyPaint)
    if (blueprint.components.isNotEmpty()) {
        canvas.drawText("CORE PARTS: ${blueprint.components.take(4).joinToString(" • ").take(72)}", 56f, 985f, bodyPaint)
    }
    canvas.drawText("MESH: ${verts.size} VERTICES / ${edges.size} VECTORS", 56f, 1030f, metaPaint)
    return bitmap
}
