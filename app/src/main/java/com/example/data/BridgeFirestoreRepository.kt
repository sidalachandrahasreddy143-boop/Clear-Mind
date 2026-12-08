package com.example.data

import android.content.Context
import com.example.R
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import java.util.UUID

interface BridgeHistoryRepository {
    fun observeAnalyses(userId: String): Flow<List<SavedAnalysisRecord>>
    fun observeChatMessages(userId: String): Flow<List<SavedChatMessage>>
    suspend fun saveAnalysis(userId: String, record: SavedAnalysisRecord): Result<String>
    suspend fun deleteAnalysis(userId: String, analysisId: String): Result<Unit>
    suspend fun addChatMessage(userId: String, message: SavedChatMessage): Result<String>
    suspend fun clearChatHistory(userId: String): Result<Unit>
}

class FirestoreBridgeHistoryRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : BridgeHistoryRepository {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireAuthenticatedUser(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user Firestore access." }
        return uid
    }

    override fun observeAnalyses(userId: String): Flow<List<SavedAnalysisRecord>> = flow {
        val uid = requireAuthenticatedUser(userId)
        val path = "users/$uid/analyses"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("analyses")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedAnalysisRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeChatMessages(userId: String): Flow<List<SavedChatMessage>> = flow {
        val uid = requireAuthenticatedUser(userId)
        val path = "users/$uid/chat_messages"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("chat_messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun saveAnalysis(userId: String, record: SavedAnalysisRecord): Result<String> {
        var docPath = "users/$userId/analyses"
        return try {
            val uid = requireAuthenticatedUser(userId)
            val safeMode = record.mode.takeIf { it in setOf("clarity", "decision", "document", "transcription") } ?: "clarity"
            val safeTitle = record.title.trim().ifBlank { "ClearMind Analysis" }.take(160)
            val safePromptPreview = record.promptPreview.trim().take(500)
            val safeSummary = record.summary.trim().ifBlank { "Summary available" }.take(5000)
            val safeUrgency = record.urgency.takeIf { it in setOf("low", "medium", "high", "not_applicable") } ?: "not_applicable"
            val safeLang = record.language.takeIf { it in setOf("ENGLISH", "TELUGU", "HINDI", "TAMIL") } ?: "ENGLISH"

            val docRef = db.collection("users").document(uid).collection("analyses").document()
            docPath = docRef.path

            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "mode" to safeMode,
                "title" to safeTitle,
                "promptPreview" to safePromptPreview,
                "summary" to safeSummary,
                "urgency" to safeUrgency,
                "language" to safeLang,
                "verdict" to record.verdict?.trim()?.take(40)?.ifBlank { null },
                "score" to record.score?.coerceIn(0L, 100L),
                "steps" to record.steps.take(12).map { it.take(500) },
                "facts" to record.facts.take(12).map { it.take(500) },
                "questions" to record.questions.take(12).map { it.take(500) },
                "groundingSources" to record.groundingSources.take(10).map { it.take(400) },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            @Suppress("UNCHECKED_CAST")
            docRef.set(payload as Map<String, Any>).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteAnalysis(userId: String, analysisId: String): Result<Unit> {
        var docPath = "users/$userId/analyses/$analysisId"
        return try {
            val uid = requireAuthenticatedUser(userId)
            require(analysisId.isNotBlank()) { "Analysis ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("analyses").document(analysisId)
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

    override suspend fun addChatMessage(userId: String, message: SavedChatMessage): Result<String> {
        var docPath = "users/$userId/chat_messages"
        return try {
            val uid = requireAuthenticatedUser(userId)
            val safeRole = if (message.role == "model") "model" else "user"
            val safeContent = message.content.trim().ifBlank { return Result.failure(IllegalArgumentException("Message empty")) }.take(8000)
            val safeTier = message.modelTier.takeIf { it in setOf("fast", "balanced", "deep") } ?: "balanced"

            val docRef = db.collection("users").document(uid).collection("chat_messages").document()
            docPath = docRef.path

            val payload = mapOf<String, Any>(
                "userId" to uid,
                "role" to safeRole,
                "content" to safeContent,
                "modelTier" to safeTier,
                "searchGrounded" to message.searchGrounded,
                "mapsGrounded" to message.mapsGrounded,
                "groundingSources" to message.groundingSources.take(10).map { it.take(400) },
                "createdAt" to FieldValue.serverTimestamp()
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

    override suspend fun clearChatHistory(userId: String): Result<Unit> {
        val path = "users/$userId/chat_messages"
        return try {
            val uid = requireAuthenticatedUser(userId)
            val snapshot = db.collection("users").document(uid).collection("chat_messages").get().await()
            if (!snapshot.isEmpty) {
                val batch = db.batch()
                snapshot.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

class InMemoryBridgeHistoryRepository : BridgeHistoryRepository {
    private val analyses = MutableStateFlow<List<SavedAnalysisRecord>>(emptyList())
    private val messages = MutableStateFlow<List<SavedChatMessage>>(emptyList())

    override fun observeAnalyses(userId: String): Flow<List<SavedAnalysisRecord>> =
        analyses.map { list -> list.filter { it.userId == userId } }

    override fun observeChatMessages(userId: String): Flow<List<SavedChatMessage>> =
        messages.map { list -> list.filter { it.userId == userId } }

    override suspend fun saveAnalysis(userId: String, record: SavedAnalysisRecord): Result<String> {
        val id = record.id.ifBlank { UUID.randomUUID().toString() }
        val saved = record.copy(id = id, userId = userId)
        analyses.update { listOf(saved) + it }
        return Result.success(id)
    }

    override suspend fun deleteAnalysis(userId: String, analysisId: String): Result<Unit> {
        analyses.update { list -> list.filterNot { it.id == analysisId && it.userId == userId } }
        return Result.success(Unit)
    }

    override suspend fun addChatMessage(userId: String, message: SavedChatMessage): Result<String> {
        val id = message.id.ifBlank { UUID.randomUUID().toString() }
        val saved = message.copy(id = id, userId = userId)
        messages.update { it + saved }
        return Result.success(id)
    }

    override suspend fun clearChatHistory(userId: String): Result<Unit> {
        messages.update { list -> list.filterNot { it.userId == userId } }
        return Result.success(Unit)
    }
}
