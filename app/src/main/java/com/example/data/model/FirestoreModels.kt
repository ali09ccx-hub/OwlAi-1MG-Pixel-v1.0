package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class StudioSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Studio Session",
    val selectedModel: String = "gemini-3.8-flash",
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "title" to title.trim().ifBlank { "New Studio Session" }.take(120),
        "selectedModel" to selectedModel.ifBlank { "gemini-3.8-flash" }.take(80),
        "lastMessagePreview" to lastMessagePreview.take(500),
        "messageCount" to messageCount.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class StudioMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val role: String = "user",
    val content: String = "",
    val thinkingPlan: String = "",
    val htmlArtifact: String = "",
    val groundingSources: List<String> = emptyList(),
    val modelUsed: String = "",
    val attachmentSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String, targetSessionId: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "sessionId" to targetSessionId,
        "role" to if (role == "model") "model" else "user",
        "content" to content.take(100000),
        "thinkingPlan" to thinkingPlan.take(50000),
        "htmlArtifact" to htmlArtifact.take(250000),
        "groundingSources" to groundingSources.take(20),
        "modelUsed" to modelUsed.take(80),
        "attachmentSummary" to attachmentSummary.take(500),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}
