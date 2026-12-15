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
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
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

    private fun <T> wrapFirestoreStream(
        userId: String,
        path: String,
        flow: Flow<T>
    ): Flow<T> = flow.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
        throw error
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid"
        emitAll(
            wrapFirestoreStream(
                userId = uid,
                path = path,
                flow = db.collection("users").document(uid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    suspend fun syncUserProfile(
        displayName: String,
        email: String?,
        photoUrl: String?,
        preferredTheme: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val safeName = displayName.trim().ifBlank { "مستخدم AboRaHaF Ai" }.take(80)
            val safeEmail = email?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
            val safePhoto = photoUrl?.trim()?.take(500)?.takeIf { it.isNotEmpty() }
            val safeTheme = if (preferredTheme == "light") "light" else "dark"

            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to safePhoto,
                    "preferredTheme" to safeTheme,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            } else {
                val updatePayload = mapOf(
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to safePhoto,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateThemePreference(userId: String, isDark: Boolean): Result<Unit> {
        var docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user theme update." }
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "preferredTheme" to if (isDark) "dark" else "light",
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

    fun observeConversations(userId: String): Flow<List<Conversation>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/conversations"
        emitAll(
            wrapFirestoreStream(
                userId = uid,
                path = path,
                flow = db.collection("users").document(uid).collection("conversations")
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            Conversation::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    fun observeMessages(userId: String, conversationId: String): Flow<List<ConversationMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        require(conversationId.isNotBlank()) { "Conversation ID must not be blank" }
        val path = "users/$uid/conversations/$conversationId/messages"
        emitAll(
            wrapFirestoreStream(
                userId = uid,
                path = path,
                flow = db.collection("users").document(uid)
                    .collection("conversations").document(conversationId)
                    .collection("messages")
                    .orderBy("createdAt", Query.Direction.ASCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            ConversationMessage::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    suspend fun createConversationAndAddTurn(
        userId: String,
        title: String,
        userText: String,
        userHasImage: Boolean,
        modelReply: String
    ): Result<String> {
        var docPath = "users/$userId/conversations"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user conversation write." }

            val convRef = db.collection("users").document(uid).collection("conversations").document()
            docPath = convRef.path

            val safeTitle = title.trim().ifBlank { "محادثة جديدة" }.take(120)
            val safeUserText = userText.trim().ifBlank { "صورة مرفقة" }.take(100000)
            val safeModelReply = modelReply.trim().take(100000)
            val preview = safeModelReply.take(280)

            convRef.set(
                mapOf(
                    "title" to safeTitle,
                    "lastPreview" to preview,
                    "messageCount" to 2L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val messagesRef = convRef.collection("messages")
            val userMsgRef = messagesRef.document()
            docPath = userMsgRef.path
            userMsgRef.set(
                mapOf(
                    "sender" to "user",
                    "text" to safeUserText,
                    "containsImage" to userHasImage,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val modelMsgRef = messagesRef.document()
            docPath = modelMsgRef.path
            modelMsgRef.set(
                mapOf(
                    "sender" to "model",
                    "text" to safeModelReply,
                    "containsImage" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(convRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun appendTurnToConversation(
        userId: String,
        conversationId: String,
        userText: String,
        userHasImage: Boolean,
        modelReply: String,
        newMessageCount: Long
    ): Result<Unit> {
        var docPath = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user message write." }
            require(conversationId.isNotBlank()) { "Conversation ID must not be blank" }

            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            val messagesRef = convRef.collection("messages")

            val safeUserText = userText.trim().ifBlank { "صورة مرفقة" }.take(100000)
            val safeModelReply = modelReply.trim().take(100000)

            val userMsgRef = messagesRef.document()
            docPath = userMsgRef.path
            userMsgRef.set(
                mapOf(
                    "sender" to "user",
                    "text" to safeUserText,
                    "containsImage" to userHasImage,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val modelMsgRef = messagesRef.document()
            docPath = modelMsgRef.path
            modelMsgRef.set(
                mapOf(
                    "sender" to "model",
                    "text" to safeModelReply,
                    "containsImage" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            docPath = convRef.path
            convRef.update(
                mapOf(
                    "lastPreview" to safeModelReply.take(280),
                    "messageCount" to newMessageCount.coerceAtLeast(0L),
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

    suspend fun deleteConversation(userId: String, conversationId: String): Result<Unit> {
        var docPath = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user delete." }
            require(conversationId.isNotBlank()) { "Conversation ID must not be blank" }

            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            val messagesSnap = convRef.collection("messages").get().await()
            for (msgDoc in messagesSnap.documents) {
                docPath = msgDoc.reference.path
                msgDoc.reference.delete().await()
            }
            docPath = convRef.path
            convRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeSavedNotes(userId: String): Flow<List<SavedNote>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/saved_notes"
        emitAll(
            wrapFirestoreStream(
                userId = uid,
                path = path,
                flow = db.collection("users").document(uid).collection("saved_notes")
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            SavedNote::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    suspend fun saveNote(
        userId: String,
        toolType: String,
        title: String,
        content: String,
        tag: String
    ): Result<Unit> {
        var docPath = "users/$userId/saved_notes"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user note write." }
            val safeTool = toolType.takeIf { it in VALID_TOOL_TYPES } ?: "summarize"
            val safeTitle = title.trim().ifBlank { "ملاحظة محفوظة" }.take(140)
            val safeContent = content.trim().ifBlank { "—" }.take(100000)
            val safeTag = tag.trim().take(50)

            val noteRef = db.collection("users").document(uid).collection("saved_notes").document()
            docPath = noteRef.path
            noteRef.set(
                mapOf(
                    "toolType" to safeTool,
                    "title" to safeTitle,
                    "content" to safeContent,
                    "tag" to safeTag,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteNote(userId: String, noteId: String): Result<Unit> {
        var docPath = "users/$userId/saved_notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user note delete." }
            require(noteId.isNotBlank()) { "Note ID must not be blank" }
            val noteRef = db.collection("users").document(uid)
                .collection("saved_notes").document(noteId)
            docPath = noteRef.path
            noteRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        private val VALID_TOOL_TYPES = setOf(
            "summarize", "translate", "writer", "proofread", "email",
            "social", "code", "debug", "prompt_eng", "tutor",
            "quiz", "research", "business", "marketing", "cv", "vision"
        )
    }
}
