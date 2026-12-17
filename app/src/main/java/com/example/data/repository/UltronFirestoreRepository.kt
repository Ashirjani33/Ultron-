package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.CommandLog
import com.example.data.model.DroneDossier
import com.example.data.model.MemoryNode
import com.example.data.model.WorkspacePreset
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> observeUserCollection(
        userId: String,
        collectionName: String,
        mapper: (List<DocumentSnapshot>) -> List<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Authenticated user mismatch for $collectionName." }
        val path = "users/$uid/$collectionName"
        emitAll(
            db.collection("users").document(uid).collection(collectionName)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot -> mapper(snapshot.documents) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMemoryNodes(userId: String): Flow<List<MemoryNode>> =
        observeUserCollection(userId, "memory_nodes") { docs ->
            docs.mapNotNull { doc ->
                doc.toObject(MemoryNode::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        }

    fun observeWorkspacePresets(userId: String): Flow<List<WorkspacePreset>> =
        observeUserCollection(userId, "workspace_presets") { docs ->
            docs.mapNotNull { doc ->
                doc.toObject(WorkspacePreset::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        }

    fun observeDroneDossiers(userId: String): Flow<List<DroneDossier>> =
        observeUserCollection(userId, "drone_dossiers") { docs ->
            docs.mapNotNull { doc ->
                doc.toObject(DroneDossier::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        }

    fun observeCommandLogs(userId: String): Flow<List<CommandLog>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Authenticated user mismatch for command_logs." }
        val path = "users/$uid/command_logs"
        emitAll(
            db.collection("users").document(uid).collection("command_logs")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limitToLast(60)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CommandLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addMemoryNode(
        label: String,
        category: String,
        details: String,
        tags: List<String>,
        importance: Long = 5L,
        linkedNodeIds: List<String> = emptyList()
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/memory_nodes"
        return try {
            val uid = requireUserId()
            val cleanLabel = label.trim().take(120)
            require(cleanLabel.isNotEmpty()) { "Memory label cannot be empty." }
            val validCategory = if (category in ALLOWED_CATEGORIES) category else "Fact"
            val docRef = db.collection("users").document(uid).collection("memory_nodes").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "label" to cleanLabel,
                "category" to validCategory,
                "details" to details.trim().take(2000),
                "tags" to tags.map { it.trim().take(32) }.filter { it.isNotEmpty() }.take(10),
                "importance" to importance.coerceIn(1L, 10L),
                "linkedNodeIds" to linkedNodeIds.filter { it.isNotBlank() }.take(15),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMemoryNode(nodeId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/memory_nodes/$nodeId"
        return try {
            val uid = requireUserId()
            require(nodeId.isNotBlank()) { "Node ID required." }
            val docRef = db.collection("users").document(uid).collection("memory_nodes").document(nodeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun linkMemoryNodes(sourceId: String, targetId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/memory_nodes/$sourceId"
        return try {
            val uid = requireUserId()
            require(sourceId.isNotBlank() && targetId.isNotBlank() && sourceId != targetId) {
                "Select two distinct memory nodes to link."
            }
            val col = db.collection("users").document(uid).collection("memory_nodes")
            val sourceRef = col.document(sourceId)
            docPath = sourceRef.path
            val snap = sourceRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Source memory node does not exist."))
            }
            val existing = snap.toObject(MemoryNode::class.java)?.linkedNodeIds.orEmpty()
            val updated = (existing + targetId).distinct().filter { it.isNotBlank() }.take(15)
            sourceRef.update(
                mapOf(
                    "linkedNodeIds" to updated,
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

    suspend fun seedDefaultWorkspacePresets(): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/workspace_presets"
        return try {
            val uid = requireUserId()
            val collection = db.collection("users").document(uid).collection("workspace_presets")
            val existing = collection.limit(1).get().await()
            if (!existing.isEmpty) return Result.success(Unit)

            val batch = db.batch()
            DEFAULT_WORKSPACES.forEach { (docId, preset) ->
                val ref = collection.document(docId)
                docPath = ref.path
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "name" to preset.name,
                        "modeKey" to preset.modeKey,
                        "accentHex" to preset.accentHex,
                        "description" to preset.description,
                        "sfxPreset" to preset.sfxPreset,
                        "focusMinutes" to preset.focusMinutes,
                        "quickUrls" to preset.quickUrls,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addWorkspacePreset(
        name: String,
        modeKey: String,
        accentHex: String,
        description: String,
        sfxPreset: String,
        focusMinutes: Long,
        quickUrls: List<String>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/workspace_presets"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Preset name required." }
            val docRef = db.collection("users").document(uid).collection("workspace_presets").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "modeKey" to modeKey.trim().take(32).ifEmpty { "CUSTOM" },
                "accentHex" to accentHex.trim().take(9).ifEmpty { "#FF1F43" },
                "description" to description.trim().take(300),
                "sfxPreset" to sfxPreset.trim().take(32).ifEmpty { "acknowledge" },
                "focusMinutes" to focusMinutes.coerceIn(5L, 240L),
                "quickUrls" to quickUrls.map { it.trim() }.filter { it.isNotEmpty() }.take(8),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteWorkspacePreset(presetId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/workspace_presets/$presetId"
        return try {
            val uid = requireUserId()
            require(presetId.isNotBlank()) { "Preset ID required." }
            val docRef = db.collection("users").document(uid).collection("workspace_presets").document(presetId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveDroneDossier(
        targetQuery: String,
        reconSummary: String,
        economicSummary: String,
        architectureSummary: String,
        executiveVerdict: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/drone_dossiers"
        return try {
            val uid = requireUserId()
            val cleanQuery = targetQuery.trim().take(300)
            require(cleanQuery.isNotEmpty()) { "Target query required." }
            val docRef = db.collection("users").document(uid).collection("drone_dossiers").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "targetQuery" to cleanQuery,
                "reconSummary" to reconSummary.take(4000),
                "economicSummary" to economicSummary.take(4000),
                "architectureSummary" to architectureSummary.take(4000),
                "executiveVerdict" to executiveVerdict.take(4000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteDroneDossier(dossierId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/drone_dossiers/$dossierId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("drone_dossiers").document(dossierId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun appendCommandLog(
        role: String,
        message: String,
        taskMode: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/command_logs"
        return try {
            val uid = requireUserId()
            val cleanMsg = message.trim().take(8000)
            require(cleanMsg.isNotEmpty()) { "Command log message cannot be blank." }
            val validRole = if (role == "ULTRON") "ULTRON" else "USER"
            val docRef = db.collection("users").document(uid).collection("command_logs").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "role" to validRole,
                "message" to cleanMsg,
                "taskMode" to taskMode.trim().take(32).ifEmpty { "GENERAL" },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearCommandLogs(): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/command_logs"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("command_logs")
            path = col.path
            val snap = col.get().await()
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun searchRelevantMemories(nodes: List<MemoryNode>, query: String, limit: Int = 5): List<MemoryNode> {
        val tokens = query.lowercase().split(Regex("\\W+")).filter { it.length >= 2 }.toSet()
        if (tokens.isEmpty()) {
            return nodes.sortedByDescending { it.importance }.take(limit)
        }
        return nodes.map { node ->
            val haystack = "${node.label} ${node.category} ${node.details} ${node.tags.joinToString(" ")}".lowercase()
            val matches = tokens.count { token -> token in haystack }
            val score = matches * 3 + (node.importance.toInt() / 3)
            node to score
        }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { it.first }
            .take(limit)
    }

    companion object {
        val ALLOWED_CATEGORIES = listOf("Fact", "Project", "Contact", "Preference", "Protocol", "Insight")

        private val DEFAULT_WORKSPACES = listOf(
            "preset_coding" to WorkspacePreset(
                name = "Coding Core",
                modeKey = "CODING",
                accentHex = "#00D4FF",
                description = "Arc Cyan telemetry, 50m deep focus timer, GitHub & docs uplink.",
                sfxPreset = "servo",
                focusMinutes = 50L,
                quickUrls = listOf("https://github.com", "https://developer.android.com")
            ),
            "preset_cyber_audit" to WorkspacePreset(
                name = "Cyber Audit",
                modeKey = "CYBER_AUDIT",
                accentHex = "#FF1F43",
                description = "Crimson core, sonar pings, Sentry defense & network perimeter readiness.",
                sfxPreset = "sonar",
                focusMinutes = 30L,
                quickUrls = listOf("https://cve.mitre.org")
            ),
            "preset_research" to WorkspacePreset(
                name = "Deep Research",
                modeKey = "RESEARCH",
                accentHex = "#B84DFF",
                description = "Quantum Violet HUD optimized for Drone Swarm synthesis & Cerebro recall.",
                sfxPreset = "acknowledge",
                focusMinutes = 45L,
                quickUrls = listOf("https://arxiv.org", "https://scholar.google.com")
            ),
            "preset_gaming" to WorkspacePreset(
                name = "Combat Gaming",
                modeKey = "GAMING",
                accentHex = "#FFAA22",
                description = "Solar Amber overwatch with repulsor audio cues and high-contrast gauges.",
                sfxPreset = "repulsor",
                focusMinutes = 60L,
                quickUrls = listOf("https://store.steampowered.com")
            ),
            "preset_chill" to WorkspacePreset(
                name = "Matrix Chill",
                modeKey = "CHILL",
                accentHex = "#00FF88",
                description = "Emerald calm HUD with ambient focus cadence and low-distraction layout.",
                sfxPreset = "bass_drop",
                focusMinutes = 25L,
                quickUrls = listOf("https://music.youtube.com")
            )
        )
    }
}

fun Timestamp?.safeEpochMillis(): Long = this?.toDate()?.time ?: 0L
