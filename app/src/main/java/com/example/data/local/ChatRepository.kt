package com.example.data.local

import kotlinx.coroutines.flow.Flow

class ChatRepository(private val chatDao: ChatDao) {
  val conversations: Flow<List<ConversationEntity>> = chatDao.observeConversations()

  fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
    chatDao.observeMessages(conversationId)

  suspend fun getConversation(id: String): ConversationEntity? = chatDao.getConversationById(id)

  suspend fun getMessages(conversationId: String): List<MessageEntity> =
    chatDao.getMessagesForConversation(conversationId)

  suspend fun upsertConversation(conversation: ConversationEntity) =
    chatDao.upsertConversation(conversation)

  suspend fun renameConversation(id: String, title: String) {
    val cleaned = title.trim()
    if (cleaned.isNotEmpty()) {
      chatDao.updateConversationTitle(id, cleaned, System.currentTimeMillis())
    }
  }

  suspend fun updateConversationModel(id: String, providerId: String, modelId: String) {
    chatDao.updateConversationModel(id, providerId, modelId, System.currentTimeMillis())
  }

  suspend fun touchConversation(id: String) {
    chatDao.touchConversation(id, System.currentTimeMillis())
  }

  suspend fun deleteConversation(id: String) = chatDao.deleteConversationById(id)

  suspend fun insertMessage(message: MessageEntity) = chatDao.insertMessage(message)

  suspend fun updateMessage(
    id: String,
    content: String,
    modelName: String?,
    errorMessage: String?,
  ) = chatDao.updateMessage(id, content, modelName, errorMessage)

  suspend fun deleteMessagesFrom(conversationId: String, fromTimestamp: Long) =
    chatDao.deleteMessagesFrom(conversationId, fromTimestamp)

  suspend fun deleteMessage(id: String) = chatDao.deleteMessageById(id)
}
