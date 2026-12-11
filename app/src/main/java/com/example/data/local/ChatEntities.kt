package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "conversations")
data class ConversationEntity(
  @PrimaryKey val id: String,
  val title: String,
  val providerId: String?,
  val modelId: String?,
  val createdAt: Long,
  val updatedAt: Long,
)

@Entity(
  tableName = "messages",
  foreignKeys =
    [
      ForeignKey(
        entity = ConversationEntity::class,
        parentColumns = ["id"],
        childColumns = ["conversationId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["conversationId"])],
)
data class MessageEntity(
  @PrimaryKey val id: String,
  val conversationId: String,
  val role: String,
  val content: String,
  val modelName: String?,
  val errorMessage: String?,
  val createdAt: Long,
) {
  companion object {
    const val ROLE_USER = "user"
    const val ROLE_ASSISTANT = "assistant"
  }
}
