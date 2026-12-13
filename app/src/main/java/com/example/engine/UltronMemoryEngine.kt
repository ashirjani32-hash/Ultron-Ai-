package com.example.engine

import org.json.JSONArray
import org.json.JSONObject

data class UltronMacro(
    val name: String,
    val steps: List<String>
)

class UltronMemoryEngine(private val fileVault: UltronFileVault) {

    fun loadMemoryFacts(): List<String> {
        fileVault.ensureInitialized()
        val raw = fileVault.readFile("memory/USER.md")
        if (raw.isBlank()) return emptyList()
        return raw.lines()
            .map { it.trim().removePrefix("- ").trim() }
            .filter { it.isNotBlank() && !it.startsWith("#") }
    }

    fun addMemoryFact(fact: String): List<String> {
        fileVault.ensureInitialized()
        val clean = fact.trim().take(240)
        if (clean.isBlank()) return loadMemoryFacts()
        val current = loadMemoryFacts().toMutableList()
        if (current.none { it.equals(clean, ignoreCase = true) }) {
            current.add(clean)
        }
        val md = buildString {
            appendLine("# ULTRON OPERATOR MEMORY")
            current.takeLast(30).forEach { appendLine("- $it") }
        }
        fileVault.createFile("memory/USER.md", md)
        return current.takeLast(30)
    }

    fun deleteMemoryFact(index: Int): List<String> {
        fileVault.ensureInitialized()
        val current = loadMemoryFacts().toMutableList()
        if (index in current.indices) {
            current.removeAt(index)
            val md = buildString {
                appendLine("# ULTRON OPERATOR MEMORY")
                current.forEach { appendLine("- $it") }
            }
            fileVault.createFile("memory/USER.md", md)
        }
        return current
    }

    fun loadMacros(): List<UltronMacro> {
        fileVault.ensureInitialized()
        val raw = fileVault.readFile("memory/MACROS.json")
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val name = obj.optString("name").trim()
                val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
                val steps = (0 until stepsArr.length()).mapNotNull { j ->
                    stepsArr.optString(j)?.takeIf { it.isNotBlank() }
                }
                if (name.isNotBlank() && steps.isNotEmpty()) UltronMacro(name, steps) else null
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveMacro(name: String, steps: List<String>): List<UltronMacro> {
        fileVault.ensureInitialized()
        val cleanName = name.trim().lowercase().take(48)
        val cleanSteps = steps.map { it.trim() }.filter { it.isNotBlank() }
        if (cleanName.isBlank() || cleanSteps.isEmpty()) return loadMacros()

        val list = loadMacros().filterNot { it.name.equals(cleanName, ignoreCase = true) }.toMutableList()
        list.add(UltronMacro(cleanName, cleanSteps))

        val outArr = JSONArray()
        list.forEach { m ->
            outArr.put(JSONObject().apply {
                put("name", m.name)
                put("steps", JSONArray(m.steps))
            })
        }
        fileVault.createFile("memory/MACROS.json", outArr.toString(2))
        return list
    }

    fun findMacro(nameQuery: String): UltronMacro? {
        val q = nameQuery.trim().lowercase()
        return loadMacros().firstOrNull { it.name.equals(q, ignoreCase = true) || it.name.contains(q) }
    }

    fun buildContextPrompt(): String {
        val facts = loadMemoryFacts()
        val macros = loadMacros()
        if (facts.isEmpty() && macros.isEmpty()) return ""
        return buildString {
            if (facts.isNotEmpty()) {
                appendLine("PERSISTENT OPERATOR MEMORY:")
                facts.takeLast(12).forEach { appendLine("- $it") }
            }
            if (macros.isNotEmpty()) {
                appendLine("SAVED OPERATOR MACROS:")
                macros.takeLast(8).forEach { appendLine("- ${it.name}: ${it.steps.joinToString(" -> ")}") }
            }
        }.trim()
    }
}
