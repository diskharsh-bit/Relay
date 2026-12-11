package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
  @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
  fun observeConversations(): Flow<List<ConversationEntity>>

  @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
  fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

  @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
  suspend fun getConversationById(id: String): ConversationEntity?

  @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
  suspend fun getMessagesForConversation(conversationId: String): List<MessageEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertConversation(conversation: ConversationEntity)

  @Query("UPDATE conversations SET title = :title, updatedAt = :updatedAt WHERE id = :id")
  suspend fun updateConversationTitle(id: String, title: String, updatedAt: Long)

  @Query(
    "UPDATE conversations SET providerId = :providerId, modelId = :modelId, updatedAt = :updatedAt WHERE id = :id"
  )
  suspend fun updateConversationModel(
    id: String,
    providerId: String,
    modelId: String,
    updatedAt: Long,
  )

  @Query("UPDATE conversations SET updatedAt = :updatedAt WHERE id = :id")
  suspend fun touchConversation(id: String, updatedAt: Long)

  @Query("DELETE FROM conversations WHERE id = :id")
  suspend fun deleteConversationById(id: String)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertMessage(message: MessageEntity)

  @Query(
    "UPDATE messages SET content = :content, modelName = :modelName, errorMessage = :errorMessage WHERE id = :id"
  )
  suspend fun updateMessage(id: String, content: String, modelName: String?, errorMessage: String?)

  @Query(
    "DELETE FROM messages WHERE conversationId = :conversationId AND createdAt >= :fromTimestamp"
  )
  suspend fun deleteMessagesFrom(conversationId: String, fromTimestamp: Long)

  @Query("DELETE FROM messages WHERE id = :id") suspend fun deleteMessageById(id: String)
}
