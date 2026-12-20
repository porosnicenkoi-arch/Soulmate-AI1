package com.example.data

import android.net.Uri
import com.example.data.local.CharacterDao
import com.example.data.local.CharacterEntity
import com.example.data.local.CharacterSummary
import com.example.data.local.ConversationDao
import com.example.data.local.ConversationEntity
import com.example.data.local.ConversationWithCharacter
import com.example.data.local.MessageDao
import com.example.data.local.MessageEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class SoulmateRepository(
    private val characterDao: CharacterDao,
    private val conversationDao: ConversationDao,
    private val messageDao: MessageDao,
    private val avatarStorage: AvatarStorage
) {
    val characterCount: Flow<Int> = characterDao.observeCount()
    val conversationCount: Flow<Int> = conversationDao.observeCount()
    val messageCount: Flow<Int> = messageDao.observeCount()

    val characters: Flow<List<CharacterEntity>> = characterDao.observeAll()

    val characterSummaries: Flow<List<CharacterSummary>> = combine(
        characterDao.observeAll(),
        conversationDao.observeAll()
    ) { characters, conversations ->
        val byCharacter = conversations.groupBy { it.characterId }
        characters.map { character ->
            val charConvs = byCharacter[character.id].orEmpty()
            val latest = charConvs.maxByOrNull { it.updatedAt }
            CharacterSummary(
                character = character,
                conversationCount = charConvs.size,
                lastConversationId = latest?.id,
                lastConversationUpdatedAt = latest?.updatedAt,
                lastMessagePreview = latest?.lastMessagePreview?.takeIf { it.isNotBlank() }
            )
        }.sortedByDescending { it.lastConversationUpdatedAt ?: it.character.updatedAt }
    }

    val conversationsWithCharacters: Flow<List<ConversationWithCharacter>> = combine(
        conversationDao.observeAll(),
        characterDao.observeAll(),
        messageDao.observeAll()
    ) { conversations, characters, messages ->
        val characterMap = characters.associateBy { it.id }
        val countMap = messages.groupingBy { it.conversationId }.eachCount()
        conversations.mapNotNull { conv ->
            val character = characterMap[conv.characterId] ?: return@mapNotNull null
            ConversationWithCharacter(
                conversation = conv,
                character = character,
                messageCount = countMap[conv.id] ?: 0
            )
        }
    }

    fun observeCharacter(id: Long): Flow<CharacterEntity?> = characterDao.observeById(id)

    fun observeConversation(id: Long): Flow<ConversationEntity?> = conversationDao.observeById(id)

    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>> =
        messageDao.observeForConversation(conversationId)

    suspend fun getCharacter(id: Long): CharacterEntity? = characterDao.getById(id)

    suspend fun getConversation(id: Long): ConversationEntity? = conversationDao.getById(id)

    suspend fun getMessages(conversationId: Long): List<MessageEntity> =
        messageDao.getForConversation(conversationId)

    suspend fun saveAvatarFromUri(uri: Uri): String? = avatarStorage.saveFromUri(uri)

    suspend fun saveCharacter(character: CharacterEntity, previousAvatarPath: String? = null): Long {
        val now = System.currentTimeMillis()
        if (previousAvatarPath != null && previousAvatarPath != character.avatarPath) {
            avatarStorage.deleteAvatarFile(previousAvatarPath)
        }
        return if (character.id == 0L) {
            characterDao.insert(character.copy(createdAt = now, updatedAt = now))
        } else {
            characterDao.update(character.copy(updatedAt = now))
            character.id
        }
    }

    suspend fun deleteCharacter(character: CharacterEntity) {
        avatarStorage.deleteAvatarFile(character.avatarPath)
        characterDao.delete(character)
    }

    suspend fun getOrCreateLatestConversation(characterId: Long, defaultTitle: String): Long {
        val existing = conversationDao.getLatestForCharacter(characterId)
        if (existing != null) return existing.id
        return createNewConversation(characterId, defaultTitle)
    }

    suspend fun createNewConversation(characterId: Long, title: String): Long {
        val now = System.currentTimeMillis()
        return conversationDao.insert(
            ConversationEntity(
                characterId = characterId,
                title = title,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun addMessage(
        conversationId: Long,
        isUser: Boolean,
        text: String,
        isPlaceholder: Boolean = false
    ): Long {
        val now = System.currentTimeMillis()
        val id = messageDao.insert(
            MessageEntity(
                conversationId = conversationId,
                isUser = isUser,
                text = text,
                isPlaceholder = isPlaceholder,
                timestamp = now
            )
        )
        val preview = text.replace("\n", " ").trim().take(120)
        conversationDao.updatePreview(conversationId, preview, now)
        return id
    }

    suspend fun renameConversation(conversationId: Long, newTitle: String) {
        conversationDao.rename(conversationId, newTitle.trim())
    }

    suspend fun deleteConversation(conversationId: Long) {
        conversationDao.deleteById(conversationId)
    }

    suspend fun clearAllConversations() {
        messageDao.deleteAll()
        conversationDao.deleteAll()
    }

    suspend fun resetAllData() {
        messageDao.deleteAll()
        conversationDao.deleteAll()
        characterDao.deleteAll()
        avatarStorage.clearAllAvatars()
    }
}
