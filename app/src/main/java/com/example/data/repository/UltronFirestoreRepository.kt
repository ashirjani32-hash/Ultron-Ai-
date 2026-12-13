package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.CommandLog
import com.example.data.model.HologramProject
import com.example.data.model.UltronSettings
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class UltronFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user write." }
        return uid
    }

    fun observeSettings(userId: String): Flow<UltronSettings> = flow {
        val uid = requireUserId(userId)
        val docRef = db.collection("users").document(uid)
            .collection("config").document("settings")
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UltronSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: UltronSettings(userId = uid)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureSettingsInitialized(userId: String): Result<Unit> {
        val docPath = "users/$userId/config/settings"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid)
                .collection("config").document("settings")
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "wakeWordEnabled" to true,
                    "wakeWord" to "ultron",
                    "noiseGateLevel" to 45L,
                    "silentMicFeedback" to true,
                    "overlayOpacityPercent" to 50L,
                    "alwaysOnLockscreen" to true,
                    "activeProvider" to "GEMINI_FIREBASE",
                    "customEndpoint" to "",
                    "hologramTheme" to "AMBER_CYAN",
                    "autoSelfModify" to true,
                    "rotationSpeed" to 1.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateSettings(userId: String, updates: Map<String, Any>): Result<Unit> {
        val docPath = "users/$userId/config/settings"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid)
                .collection("config").document("settings")
            val existing = docRef.get().await()
            if (!existing.exists()) {
                ensureSettingsInitialized(uid).getOrThrow()
            }
            val safeUpdates = updates.toMutableMap()
            safeUpdates.remove("userId")
            safeUpdates.remove("createdAt")
            safeUpdates["updatedAt"] = FieldValue.serverTimestamp()
            docRef.update(safeUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeProjects(userId: String): Flow<List<HologramProject>> = flow {
        val uid = requireUserId(userId)
        val colRef = db.collection("users").document(uid).collection("projects")
        emitAll(
            colRef.orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        HologramProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, colRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveProject(userId: String, project: HologramProject): Result<String> {
        var docPath = "users/$userId/projects"
        return try {
            val uid = requireUserId(userId)
            val colRef = db.collection("users").document(uid).collection("projects")
            val docRef = if (project.id.isNotBlank()) colRef.document(project.id) else colRef.document()
            docPath = docRef.path
            val safeTitle = project.title.trim().ifBlank { "Untitled Blueprint" }.take(120)
            val safePrompt = project.prompt.trim().ifBlank { safeTitle }.take(1000)
            val safeSummary = project.summary.trim().take(2000)
            val safeJson = project.blueprintJson.ifBlank { "{}" }.take(25000)
            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "prompt" to safePrompt,
                "category" to project.category,
                "summary" to safeSummary,
                "geometryType" to project.geometryType,
                "blueprintJson" to safeJson,
                "primaryColorHex" to project.primaryColorHex.take(16),
                "accentColorHex" to project.accentColorHex.take(16),
                "savedToGallery" to project.savedToGallery,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markProjectSavedToGallery(
        userId: String,
        projectId: String,
        saved: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId/projects/$projectId"
        return try {
            val uid = requireUserId(userId)
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            db.collection("users").document(uid).collection("projects").document(projectId)
                .update(
                    mapOf(
                        "savedToGallery" to saved,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(userId: String, projectId: String): Result<Unit> {
        val docPath = "users/$userId/projects/$projectId"
        return try {
            val uid = requireUserId(userId)
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            db.collection("users").document(uid).collection("projects").document(projectId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeCommands(userId: String): Flow<List<CommandLog>> = flow {
        val uid = requireUserId(userId)
        val colRef = db.collection("users").document(uid).collection("commands")
        emitAll(
            colRef.orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(60)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CommandLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).reversed()
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, colRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun addCommand(
        userId: String,
        role: String,
        mode: String,
        content: String,
        projectId: String? = null
    ): Result<Unit> {
        var docPath = "users/$userId/commands"
        return try {
            val uid = requireUserId(userId)
            val safeContent = content.trim().ifBlank { "..." }.take(8000)
            val docRef = db.collection("users").document(uid).collection("commands").document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "role" to role,
                "mode" to mode,
                "content" to safeContent,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (!projectId.isNullOrBlank()) {
                payload["projectId"] = projectId.take(128)
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCommand(userId: String, commandId: String): Result<Unit> {
        val docPath = "users/$userId/commands/$commandId"
        return try {
            val uid = requireUserId(userId)
            require(commandId.isNotBlank()) { "Command ID must not be blank" }
            db.collection("users").document(uid).collection("commands").document(commandId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
