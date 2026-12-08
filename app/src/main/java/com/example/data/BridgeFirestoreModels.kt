package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class SavedAnalysisRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mode: String = "clarity",
    val title: String = "",
    val promptPreview: String = "",
    val summary: String = "",
    val urgency: String = "not_applicable",
    val language: String = "ENGLISH",
    val verdict: String? = null,
    val score: Long? = null,
    val steps: List<String> = emptyList(),
    val facts: List<String> = emptyList(),
    val questions: List<String> = emptyList(),
    val groundingSources: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val content: String = "",
    val modelTier: String = "balanced",
    val searchGrounded: Boolean = false,
    val mapsGrounded: Boolean = false,
    val groundingSources: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)
