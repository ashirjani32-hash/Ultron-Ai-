package com.example.engine

import com.example.data.model.BlueprintData
import com.example.data.model.MeshEdge
import com.example.data.model.UltronSettings
import com.example.data.model.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class SelfModifyResult(
    val updates: Map<String, Any>,
    val confirmationMessage: String,
    val localSleepToggle: Boolean? = null,
    val localOfflineToggle: Boolean? = null,
    val localOverlayToggle: Boolean? = null
)

object OfflineCoreEngine {

    fun parseSelfModifyCommand(input: String, current: UltronSettings): SelfModifyResult? {
        val lower = input.lowercase().trim()

        // Sleep / Off / Shutdown hologram
        if (lower.contains("sleep") || lower.contains("band ho") || lower.contains("turn off") ||
            lower.matches(Regex(".*\\b(ultron|altron)\\s+off\\b.*")) || lower == "off"
        ) {
            return SelfModifyResult(
                updates = emptyMap(),
                confirmationMessage = "Stealth standby activated. Hologram dimmed; wake-word 'Ultron' remains active in background.",
                localSleepToggle = true
            )
        }

        // Wake / On
        if (lower.contains("wake up") || lower.contains("activate") || lower.contains("on ho") ||
            lower.matches(Regex(".*\\b(ultron|altron)\\s+on\\b.*"))
        ) {
            return SelfModifyResult(
                updates = emptyMap(),
                confirmationMessage = "Ultron Core online at full power. All neural systems operational.",
                localSleepToggle = false
            )
        }

        // Theme self-modification
        when {
            lower.contains("crimson") || lower.contains("red theme") || lower.contains("laal") ->
                return SelfModifyResult(
                    updates = mapOf("hologramTheme" to "CRIMSON_GOLD"),
                    confirmationMessage = "Self-modification complete: Hologram matrix shifted to Ultron Crimson & Gold."
                )
            lower.contains("emerald") || lower.contains("green theme") || lower.contains("hara") ->
                return SelfModifyResult(
                    updates = mapOf("hologramTheme" to "EMERALD_CYBER"),
                    confirmationMessage = "Self-modification complete: Hologram matrix shifted to Bio-Matrix Emerald."
                )
            lower.contains("arctic") || lower.contains("blue theme") || lower.contains("neela") ->
                return SelfModifyResult(
                    updates = mapOf("hologramTheme" to "ARCTIC_BLUE"),
                    confirmationMessage = "Self-modification complete: Hologram matrix shifted to Stark Arctic Blue."
                )
            lower.contains("amber") || lower.contains("gold theme") || lower.contains("yellow") ->
                return SelfModifyResult(
                    updates = mapOf("hologramTheme" to "AMBER_CYAN"),
                    confirmationMessage = "Self-modification complete: Hologram matrix restored to Solar Amber & Cyan."
                )
        }

        // Overlay opacity self-modification (e.g. "opacity 50%", "visibility 30%")
        val opacityMatch = Regex("(?:opacity|visibility|transparent|invisible)\\s*(?:to|=)?\\s*(\\d{1,3})").find(lower)
        if (opacityMatch != null) {
            val pct = opacityMatch.groupValues[1].toIntOrNull()?.coerceIn(10, 100) ?: 50
            return SelfModifyResult(
                updates = mapOf("overlayOpacityPercent" to pct.toLong()),
                confirmationMessage = "Self-modification complete: Floating 3D hologram overlay visibility set to $pct%."
            )
        }

        // Rotation speed
        if (lower.contains("speed up") || lower.contains("spin faster") || lower.contains("fast rotation")) {
            val nextSpeed = (current.rotationSpeed + 0.6).coerceAtMost(3.0)
            return SelfModifyResult(
                updates = mapOf("rotationSpeed" to nextSpeed),
                confirmationMessage = "Self-modification complete: Hologram rotation velocity increased to ${"%.1f".format(nextSpeed)}x."
            )
        }
        if (lower.contains("slow down") || lower.contains("spin slower") || lower.contains("slow rotation")) {
            val nextSpeed = (current.rotationSpeed - 0.5).coerceAtLeast(0.2)
            return SelfModifyResult(
                updates = mapOf("rotationSpeed" to nextSpeed),
                confirmationMessage = "Self-modification complete: Hologram rotation velocity calibrated to ${"%.1f".format(nextSpeed)}x."
            )
        }

        // Noise gate self-modification
        val noiseMatch = Regex("noise\\s*(?:gate|filter|cancel|level)?\\s*(?:to|=)?\\s*(\\d{1,3})").find(lower)
        if (noiseMatch != null) {
            val lvl = noiseMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 100) ?: 60
            return SelfModifyResult(
                updates = mapOf("noiseGateLevel" to lvl.toLong()),
                confirmationMessage = "Self-modification complete: Ambient noise suppression threshold updated to $lvl%."
            )
        }

        // Silent mic toggle
        if (lower.contains("silent mic") || lower.contains("mute mic beep") || lower.contains("no mic sound")) {
            return SelfModifyResult(
                updates = mapOf("silentMicFeedback" to true),
                confirmationMessage = "Self-modification complete: Silent microphone capture enabled — zero mic chimes."
            )
        }

        // Offline / Online mode switch
        if (lower.contains("switch to offline") || lower.contains("go offline") || lower.contains("offline mode")) {
            return SelfModifyResult(
                updates = mapOf("activeProvider" to "OFFLINE_CORE"),
                confirmationMessage = "Switched to Offline Neural Core. Math, science, device control, and blueprint synthesis remain ready.",
                localOfflineToggle = true
            )
        }
        if (lower.contains("switch to online") || lower.contains("go online") || lower.contains("gemini mode")) {
            return SelfModifyResult(
                updates = mapOf("activeProvider" to "GEMINI_FIREBASE"),
                confirmationMessage = "Switched to Online Gemini Neural Cloud.",
                localOfflineToggle = false
            )
        }

        return null
    }

    fun answerOffline(query: String): String {
        val q = query.trim()
        val lower = q.lowercase()

        // 1. Check math expression
        val mathCandidate = extractMathExpression(q)
        if (mathCandidate != null) {
            val evaluated = evaluateMath(mathCandidate)
            if (evaluated != null) {
                val formatted = if (evaluated % 1.0 == 0.0 && abs(evaluated) < 1e15) {
                    evaluated.toLong().toString()
                } else {
                    "%.6f".format(evaluated).trimEnd('0').trimEnd('.')
                }
                return "Offline Neural Core Calculation:\n$mathCandidate = $formatted"
            }
        }

        // 2. Unit conversions
        val conv = tryUnitConversion(lower)
        if (conv != null) return "Offline Unit Conversion:\n$conv"

        // 3. Built-in Science, Physics, Chemistry, Space, Computing Core
        val scienceKnowledge = mapOf(
            listOf("newton", "motion", "laws of motion") to
                "Newton's Laws of Motion:\n1. Inertia: A body stays at rest or uniform motion unless acted on by net force (F = 0 => a = 0).\n2. F = m × a (Force equals mass times acceleration).\n3. Action-Reaction: Every action has an equal and opposite reaction.",
            listOf("relativity", "einstein", "e=mc2", "e = mc") to
                "Einstein's Mass-Energy Equivalence:\nE = mc² where c = 299,792,458 m/s (speed of light in vacuum). Small mass yields immense energy.",
            listOf("ohm", "voltage", "resistance", "current") to
                "Ohm's Law & Electrical Power:\nV = I × R (Voltage = Current × Resistance)\nP = V × I = I²R = V²/R (Power in Watts).",
            listOf("gravity", "gravitation", "g =") to
                "Universal Gravitation:\nF = G × (m₁m₂)/r² where G ≈ 6.6743×10⁻¹¹ N·m²/kg². Earth's surface gravity g ≈ 9.80665 m/s².",
            listOf("pythagoras", "pythagorean", "hypotenuse") to
                "Pythagorean Theorem:\na² + b² = c², where c is the hypotenuse of a right triangle.",
            listOf("quadratic", "roots") to
                "Quadratic Formula:\nx = (-b ± √(b² - 4ac)) / (2a) for ax² + bx + c = 0.",
            listOf("photosynthesis") to
                "Photosynthesis Reaction:\n6CO₂ + 6H₂O + Light Energy → C₆H₁₂O₆ (Glucose) + 6O₂.",
            listOf("periodic", "water", "h2o", "oxygen", "hydrogen", "carbon") to
                "Key Chemistry Constants:\n• Water: H₂O (18.015 g/mol)\n• Avogadro's Number: 6.02214076×10²³ mol⁻¹\n• Ideal Gas Law: PV = nRT (R = 8.314 J/mol·K).",
            listOf("speed of light", "light speed") to
                "Speed of Light in Vacuum: c = 299,792,458 meters/second (~3×10⁸ m/s).",
            listOf("kinetic", "potential energy") to
                "Mechanical Energy:\n• Kinetic Energy: KE = ½mv²\n• Gravitational Potential Energy: PE = mgh.",
            listOf("binary", "bits", "byte") to
                "Digital Computing Core:\n1 Byte = 8 bits • 1 KB = 1024 B • 1 MB = 1024 KB • 1 GB = 1024 MB."
        )

        for ((keywords, answer) in scienceKnowledge) {
            if (keywords.any { lower.contains(it) }) {
                return "Offline Science Core:\n$answer"
            }
        }

        // 4. General offline fallback guidance
        return "Offline Neural Core Active: I can solve math/scientific equations (e.g., 'sqrt(144) + 25*3'), unit conversions ('100 km to miles', '37 c to f'), physics/chemistry laws, device controls (flashlight, alarm, apps, screen control), and 3D blueprint synthesis. Connect to the internet or Gemini Cloud for live web knowledge."
    }

    fun synthesizeOfflineBlueprint(prompt: String): BlueprintData {
        val lower = prompt.lowercase()
        val (geo, category) = when {
            lower.contains("drone") || lower.contains("uav") || lower.contains("quad") || lower.contains("fly") ->
                "DRONE_FRAME" to "ROBOTICS"
            lower.contains("reactor") || lower.contains("engine") || lower.contains("turbine") || lower.contains("ring") || lower.contains("arc") ->
                "TORUS_REACTOR" to "HARDWARE"
            lower.contains("dome") || lower.contains("house") || lower.contains("building") || lower.contains("base") || lower.contains("shield") ->
                "HEX_DOME" to "ARCHITECTURE"
            lower.contains("pyramid") || lower.contains("prism") || lower.contains("crystal") || lower.contains("beacon") ->
                "PYRAMID_PRISM" to "HARDWARE"
            lower.contains("server") || lower.contains("tower") || lower.contains("pc") || lower.contains("chip") || lower.contains("circuit") ->
                "CIRCUIT_TOWER" to "SOFTWARE"
            else -> "CUBE_CORE" to "HARDWARE"
        }

        val cleanTitle = prompt.trim()
            .replace(Regex("^(create|build|make|design|mujhe|bana do|banao)\\s+", RegexOption.IGNORE_CASE), "")
            .replaceFirstChar { it.uppercase() }
            .take(48)
            .ifBlank { "Ultron Holo-Matrix Core" }

        val (verts, edges) = com.example.ui.components.HologramMeshes.meshForType(geo)
        return BlueprintData(
            title = cleanTitle,
            dimensions = "240 × 240 × 180 mm",
            geometryType = geo,
            vertices = verts,
            edges = edges,
            components = listOf(
                "Primary Structural Chassis ($geo)",
                "Quantum Telemetry Controller MCU",
                "High-Efficiency Power Bus & Thermal Sink",
                "Optical Sensor & Stabilizer Array"
            ),
            materials = listOf(
                "Aerospace Grade 7075 Aluminum / Carbon Composite",
                "Graphene-Copper Conductive Traces",
                "Reinforced Polycarbonate Holo-Shield"
            ),
            buildSteps = listOf(
                "1. Initialize base structural frame and align primary axis nodes.",
                "2. Mount core processing unit and route shielded power lines.",
                "3. Calibrate gyroscopic / optical sensors to ±0.05 mm tolerance.",
                "4. Run diagnostic stress test and verify holographic telemetry."
            ),
            technicalSpec = "Synthesized locally by Ultron Offline Blueprint Engine (${category}) — ${verts.size} 3D vertices, ${edges.size} structural vectors."
        )
    }

    private fun extractMathExpression(raw: String): String? {
        val cleaned = raw.lowercase()
            .replace("calculate", "")
            .replace("solve", "")
            .replace("what is", "")
            .replace("kitna hota hai", "")
            .replace("=", "")
            .replace("×", "*")
            .replace("÷", "/")
            .trim()
        val hasOperatorOrFunc = cleaned.contains(Regex("[+\\-*/^%()]|\\b(sqrt|sin|cos|tan|log|ln|abs)\\b"))
        val hasDigit = cleaned.contains(Regex("\\d"))
        return if (hasOperatorOrFunc && hasDigit) cleaned else null
    }

    private fun tryUnitConversion(lower: String): String? {
        val m = Regex("(-?\\d+(?:\\.\\d+)?)\\s*(km|kilometers?|miles?|mi|kg|kilograms?|lbs?|pounds?|c|celsius|f|fahrenheit|m|meters?|ft|feet)\\s+(?:to|in|into|me)\\s+(km|kilometers?|miles?|mi|kg|kilograms?|lbs?|pounds?|c|celsius|f|fahrenheit|m|meters?|ft|feet)").find(lower)
            ?: return null
        val v = m.groupValues[1].toDoubleOrNull() ?: return null
        val from = m.groupValues[2]
        val to = m.groupValues[3]
        val result = when {
            from.startsWith("km") && (to.startsWith("mi")) -> v * 0.621371
            from.startsWith("mi") && to.startsWith("km") -> v * 1.60934
            from.startsWith("kg") && (to.startsWith("lb") || to.startsWith("pound")) -> v * 2.20462
            (from.startsWith("lb") || from.startsWith("pound")) && to.startsWith("kg") -> v / 2.20462
            (from == "c" || from.startsWith("cel")) && (to == "f" || to.startsWith("fah")) -> (v * 9.0 / 5.0) + 32.0
            (from == "f" || from.startsWith("fah")) && (to == "c" || to.startsWith("cel")) -> (v - 32.0) * 5.0 / 9.0
            (from == "m" || from.startsWith("met")) && (to == "ft" || to.startsWith("feet")) -> v * 3.28084
            (from == "ft" || from.startsWith("feet")) && (to == "m" || to.startsWith("met")) -> v / 3.28084
            else -> return null
        }
        return "$v $from = ${"%.4f".format(result).trimEnd('0').trimEnd('.')} $to"
    }

    private fun evaluateMath(expr: String): Double? {
        return try {
            object {
                var pos = -1
                var ch = 0
                fun nextChar() {
                    ch = if (++pos < expr.length) expr[pos].code else -1
                }
                fun eat(charToEat: Int): Boolean {
                    while (ch == ' '.code) nextChar()
                    if (ch == charToEat) {
                        nextChar()
                        return true
                    }
                    return false
                }
                fun parse(): Double {
                    nextChar()
                    val x = parseExpression()
                    if (pos < expr.length) throw IllegalArgumentException("Unexpected char: ${ch.toChar()}")
                    return x
                }
                fun parseExpression(): Double {
                    var x = parseTerm()
                    while (true) {
                        x = when {
                            eat('+'.code) -> x + parseTerm()
                            eat('-'.code) -> x - parseTerm()
                            else -> return x
                        }
                    }
                }
                fun parseTerm(): Double {
                    var x = parseFactor()
                    while (true) {
                        x = when {
                            eat('*'.code) -> x * parseFactor()
                            eat('/'.code) -> x / parseFactor()
                            eat('%'.code) -> x % parseFactor()
                            else -> return x
                        }
                    }
                }
                fun parseFactor(): Double {
                    if (eat('+'.code)) return parseFactor()
                    if (eat('-'.code)) return -parseFactor()
                    var x: Double
                    val startPos = pos
                    if (eat('('.code)) {
                        x = parseExpression()
                        eat(')'.code)
                    } else if (ch in '0'.code..'9'.code || ch == '.'.code) {
                        while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
                        x = expr.substring(startPos, pos).toDouble()
                    } else if (ch in 'a'.code..'z'.code) {
                        while (ch in 'a'.code..'z'.code) nextChar()
                        val func = expr.substring(startPos, pos)
                        x = when (func) {
                            "pi" -> PI
                            "e" -> Math.E
                            else -> {
                                val arg = parseFactor()
                                when (func) {
                                    "sqrt" -> sqrt(arg)
                                    "sin" -> sin(Math.toRadians(arg))
                                    "cos" -> cos(Math.toRadians(arg))
                                    "tan" -> tan(Math.toRadians(arg))
                                    "log" -> log10(arg)
                                    "ln" -> ln(arg)
                                    "abs" -> abs(arg)
                                    else -> throw IllegalArgumentException("Unknown function: $func")
                                }
                            }
                        }
                    } else {
                        throw IllegalArgumentException("Unexpected: ${ch.toChar()}")
                    }
                    if (eat('^'.code)) x = x.pow(parseFactor())
                    return x
                }
            }.parse()
        } catch (_: Exception) {
            null
        }
    }
}
