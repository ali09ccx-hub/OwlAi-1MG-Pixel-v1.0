package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.local.CachedMessageEntity
import com.example.data.local.CachedSessionEntity
import com.example.data.local.StudioCacheDao
import com.example.data.local.StudioRoomDatabase
import com.example.data.model.StudioMessage
import com.example.data.model.StudioSession
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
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
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.tasks.await
import java.util.UUID

class SessionSyncRepository(
    private val db: FirebaseFirestore?,
    private val cacheDao: StudioCacheDao,
    private val auth: FirebaseAuth?,
    private val localOnlyMode: Boolean = false
) {
    constructor(context: Context, localOnlyMode: Boolean = false) : this(
        db = if (localOnlyMode) {
            null
        } else {
            FirebaseFirestore.getInstance(
                context.applicationContext.getString(R.string.firestore_database_id)
            )
        },
        cacheDao = StudioRoomDatabase.getInstance(context.applicationContext).cacheDao(),
        auth = if (localOnlyMode) null else Firebase.auth,
        localOnlyMode = localOnlyMode
    )

    private fun requireUserId(): String {
        return auth?.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeSessions(userId: String): Flow<List<StudioSession>> {
        if (localOnlyMode || db == null) {
            return observeCachedSessions(userId)
        }
        return flow {
            require(userId.isNotBlank()) { "User ID must not be blank" }
            val path = "users/$userId/sessions"
            emitAll(
                db.collection("users").document(userId).collection("sessions")
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            StudioSession::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                    .onEach { sessions ->
                        cacheDao.upsertSessions(
                            sessions.map { s ->
                                CachedSessionEntity(
                                    id = s.id,
                                    userId = userId,
                                    title = s.title,
                                    selectedModel = s.selectedModel,
                                    lastMessagePreview = s.lastMessagePreview,
                                    messageCount = s.messageCount,
                                    updatedAtMillis = (s.updatedAt ?: s.createdAt ?: Timestamp.now()).toDate().time
                                )
                            }
                        )
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null && auth?.currentUser?.uid == userId) {
                            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                        }
                        throw error
                    }
            )
        }
    }

    fun observeCachedSessions(userId: String): Flow<List<StudioSession>> =
        cacheDao.observeSessions(userId).map { list ->
            list.map { e ->
                StudioSession(
                    id = e.id,
                    userId = e.userId,
                    title = e.title,
                    selectedModel = e.selectedModel,
                    lastMessagePreview = e.lastMessagePreview,
                    messageCount = e.messageCount
                )
            }
        }

    fun observeMessages(userId: String, sessionId: String): Flow<List<StudioMessage>> {
        if (localOnlyMode || db == null) {
            return observeCachedMessages(userId, sessionId)
        }
        return flow {
            require(userId.isNotBlank() && sessionId.isNotBlank()) { "User ID and Session ID required" }
            val path = "users/$userId/sessions/$sessionId/messages"
            emitAll(
                db.collection("users").document(userId)
                    .collection("sessions").document(sessionId)
                    .collection("messages")
                    .orderBy("createdAt", Query.Direction.ASCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            StudioMessage::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                    .onEach { messages ->
                        cacheDao.upsertMessages(
                            messages.map { m ->
                                CachedMessageEntity(
                                    id = m.id,
                                    userId = userId,
                                    sessionId = sessionId,
                                    role = m.role,
                                    content = m.content,
                                    thinkingPlan = m.thinkingPlan,
                                    htmlArtifact = m.htmlArtifact,
                                    groundingSourcesJoined = m.groundingSources.joinToString("\n"),
                                    modelUsed = m.modelUsed,
                                    attachmentSummary = m.attachmentSummary,
                                    createdAtMillis = (m.createdAt ?: Timestamp.now()).toDate().time
                                )
                            }
                        )
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null && auth?.currentUser?.uid == userId) {
                            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                        }
                        throw error
                    }
            )
        }
    }

    fun observeCachedMessages(userId: String, sessionId: String): Flow<List<StudioMessage>> =
        cacheDao.observeMessages(userId, sessionId).map { list ->
            list.map { e ->
                StudioMessage(
                    id = e.id,
                    userId = e.userId,
                    sessionId = e.sessionId,
                    role = e.role,
                    content = e.content,
                    thinkingPlan = e.thinkingPlan,
                    htmlArtifact = e.htmlArtifact,
                    groundingSources = e.groundingSourcesJoined
                        .split("\n")
                        .filter { it.isNotBlank() },
                    modelUsed = e.modelUsed,
                    attachmentSummary = e.attachmentSummary
                )
            }
        }

    suspend fun createSession(title: String, selectedModel: String): Result<String> {
        if (localOnlyMode || db == null) {
            return try {
                val id = UUID.randomUUID().toString()
                val entity = CachedSessionEntity(
                    id = id,
                    userId = "local_device_user",
                    title = title.trim().ifBlank { "OwlAi Chat" }.take(120),
                    selectedModel = selectedModel.ifBlank { "gemini-3.8-flash" }.take(80),
                    lastMessagePreview = "",
                    messageCount = 0L,
                    updatedAtMillis = System.currentTimeMillis()
                )
                cacheDao.upsertSessions(listOf(entity))
                Result.success(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/sessions"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("sessions").document()
            docPath = docRef.path
            val session = StudioSession(
                id = docRef.id,
                userId = uid,
                title = title.trim().ifBlank { "New Studio Session" }.take(120),
                selectedModel = selectedModel.ifBlank { "gemini-3.8-flash" }.take(80),
                lastMessagePreview = "",
                messageCount = 0L
            )
            docRef.set(session.toCreateMap(uid)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun appendMessage(
        sessionId: String,
        message: StudioMessage,
        newSessionTitleIfFirst: String? = null
    ): Result<String> {
        if (localOnlyMode || db == null) {
            return try {
                val msgId = message.id.ifBlank { UUID.randomUUID().toString() }
                val userId = message.userId.ifBlank { "local_device_user" }
                val now = System.currentTimeMillis()
                cacheDao.upsertMessages(
                    listOf(
                        CachedMessageEntity(
                            id = msgId,
                            userId = userId,
                            sessionId = sessionId,
                            role = message.role,
                            content = message.content,
                            thinkingPlan = message.thinkingPlan,
                            htmlArtifact = message.htmlArtifact,
                            groundingSourcesJoined = message.groundingSources.joinToString("\n"),
                            modelUsed = message.modelUsed,
                            attachmentSummary = message.attachmentSummary,
                            createdAtMillis = now
                        )
                    )
                )
                val existing = cacheDao.getSessionById(sessionId)
                val updatedSession = CachedSessionEntity(
                    id = sessionId,
                    userId = userId,
                    title = newSessionTitleIfFirst?.trim()?.take(120)?.ifBlank { null }
                        ?: existing?.title
                        ?: "OwlAi Chat",
                    selectedModel = message.modelUsed.ifBlank { existing?.selectedModel ?: "gemini-3.8-flash" }.take(80),
                    lastMessagePreview = message.content.replace("\n", " ").take(500),
                    messageCount = (existing?.messageCount ?: 0L) + 1L,
                    updatedAtMillis = now
                )
                cacheDao.upsertSessions(listOf(updatedSession))
                Result.success(msgId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/sessions/$sessionId/messages"
        return try {
            val uid = requireUserId()
            require(sessionId.isNotBlank()) { "Session ID must not be blank" }
            val sessionRef = db.collection("users").document(uid).collection("sessions").document(sessionId)
            val msgRef = sessionRef.collection("messages").document()
            docPath = msgRef.path

            val batch = db.batch()
            batch.set(msgRef, message.toCreateMap(uid, sessionId))
            val sessionUpdates = mutableMapOf<String, Any>(
                "lastMessagePreview" to message.content.replace("\n", " ").take(500),
                "messageCount" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!newSessionTitleIfFirst.isNullOrBlank()) {
                sessionUpdates["title"] = newSessionTitleIfFirst.trim().take(120)
            }
            if (message.modelUsed.isNotBlank()) {
                sessionUpdates["selectedModel"] = message.modelUsed.take(80)
            }
            batch.update(sessionRef, sessionUpdates)
            batch.commit().await()

            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSession(sessionId: String): Result<Unit> {
        if (localOnlyMode || db == null) {
            return try {
                cacheDao.deleteMessagesForSession(sessionId)
                cacheDao.deleteSession(sessionId)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        var docPath = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/sessions/$sessionId"
        return try {
            val uid = requireUserId()
            require(sessionId.isNotBlank()) { "Session ID must not be blank" }
            val sessionRef = db.collection("users").document(uid).collection("sessions").document(sessionId)
            docPath = sessionRef.path
            sessionRef.delete().await()
            cacheDao.deleteMessagesForSession(sessionId)
            cacheDao.deleteSession(sessionId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
