package com.example.engine

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class VaultFile(
    val name: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedFormatted: String
)

class UltronFileVault(context: Context) {
    private val rootDir = File(context.applicationContext.filesDir, "ultron_vault")
    @Volatile
    private var initialized = false

    fun ensureInitialized() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            if (!rootDir.exists()) rootDir.mkdirs()
            if (rootDir.listFiles().isNullOrEmpty()) {
                File(rootDir, "blueprints").mkdirs()
                File(rootDir, "notes").mkdirs()
                File(rootDir, "ultron_manifest.txt").writeText(
                    "ULTRON AI WORKSPACE VAULT\nInitialized for local & blueprint file operations (Create, Read, Move, Rename, Delete).\n"
                )
            }
            initialized = true
        }
    }

    private fun safeResolve(relativePath: String): File {
        val clean = relativePath.trim().trimStart('/')
        val target = File(rootDir, clean).canonicalFile
        val rootCanon = rootDir.canonicalFile
        require(target.path == rootCanon.path || target.path.startsWith(rootCanon.path + File.separator)) {
            "Path escapes Ultron vault."
        }
        return target
    }

    fun listFiles(subPath: String = ""): List<VaultFile> {
        val dir = if (subPath.isBlank()) rootDir else safeResolve(subPath)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        val fmt = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault())
        return (dir.listFiles()?.toList() ?: emptyList())
            .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
            .map { f ->
                val rel = f.relativeTo(rootDir).path
                VaultFile(
                    name = f.name,
                    relativePath = rel,
                    isDirectory = f.isDirectory,
                    sizeBytes = if (f.isDirectory) (f.listFiles()?.size?.toLong() ?: 0L) else f.length(),
                    lastModifiedFormatted = fmt.format(Date(f.lastModified()))
                )
            }
    }

    fun createFile(relativePath: String, content: String): VaultFile {
        val target = safeResolve(relativePath)
        target.parentFile?.mkdirs()
        target.writeText(content)
        val fmt = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault())
        return VaultFile(
            name = target.name,
            relativePath = target.relativeTo(rootDir).path,
            isDirectory = false,
            sizeBytes = target.length(),
            lastModifiedFormatted = fmt.format(Date(target.lastModified()))
        )
    }

    fun createFolder(relativePath: String): Boolean {
        val target = safeResolve(relativePath)
        return target.mkdirs()
    }

    fun readFile(relativePath: String): String {
        val target = safeResolve(relativePath)
        return if (target.exists() && target.isFile) target.readText() else ""
    }

    fun moveOrRenameFile(fromPath: String, toPath: String): Boolean {
        val src = safeResolve(fromPath)
        val dst = safeResolve(toPath)
        if (!src.exists()) return false
        dst.parentFile?.mkdirs()
        return src.renameTo(dst)
    }

    fun deleteFile(relativePath: String): Boolean {
        val target = safeResolve(relativePath)
        if (!target.exists() || target.canonicalFile == rootDir.canonicalFile) return false
        return target.deleteRecursively()
    }

    fun saveBlueprintJsonFile(title: String, json: String): VaultFile {
        val slug = title.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(36)
            .ifBlank { "blueprint" }
        return createFile("blueprints/${slug}.json", json)
    }

    fun tryHandleFileCommand(rawInput: String): String? {
        val lower = rawInput.lowercase().trim()
        if (lower == "list files" || lower == "show files" || lower == "vault files") {
            val files = listFiles("")
            return if (files.isEmpty()) {
                "Ultron Vault is empty."
            } else {
                "Ultron Vault Contents:\n" + files.joinToString("\n") {
                    if (it.isDirectory) "📁 ${it.name}/" else "📄 ${it.name} (${it.sizeBytes} B)"
                }
            }
        }
        val createMatch = Regex("^create file\\s+([^\\s]+)(?:\\s+(?:with|content)\\s+(.+))?$", RegexOption.IGNORE_CASE).find(rawInput.trim())
        if (createMatch != null) {
            val name = createMatch.groupValues[1]
            val body = createMatch.groupValues.getOrNull(2).orEmpty().ifBlank { "// Created by Ultron AI" }
            val created = createFile(name, body)
            return "File created in Ultron Vault: ${created.relativePath} (${created.sizeBytes} bytes)."
        }
        val deleteMatch = Regex("^delete file\\s+([^\\s]+)$", RegexOption.IGNORE_CASE).find(rawInput.trim())
        if (deleteMatch != null) {
            val target = deleteMatch.groupValues[1]
            val ok = deleteFile(target)
            return if (ok) "Deleted '$target' from Ultron Vault." else "File '$target' not found."
        }
        val moveMatch = Regex("^(?:move|rename) file\\s+([^\\s]+)\\s+to\\s+([^\\s]+)$", RegexOption.IGNORE_CASE).find(rawInput.trim())
        if (moveMatch != null) {
            val from = moveMatch.groupValues[1]
            val to = moveMatch.groupValues[2]
            val ok = moveOrRenameFile(from, to)
            return if (ok) "Moved '$from' → '$to' in Ultron Vault." else "Unable to move '$from'."
        }
        return null
    }
}
