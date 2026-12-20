package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "characters")
data class CharacterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val age: String = "",
    val gender: String = "",
    val traits: String = "",
    val temperament: String = "Спокойный",
    val communicationStyle: String = "",
    val interests: String = "",
    val hobbies: String = "",
    val biography: String = "",
    val relationshipToUser: String = "Друг",
    val speechStyle: String = "",
    val quirks: String = "",
    val freeformDescription: String = "",
    val avatarPath: String? = null,
    val hairColor: String = "",
    val hairstyle: String = "",
    val eyeColor: String = "",
    val approxAge: String = "",
    val clothingStyle: String = "",
    val appearanceFeatures: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "conversations",
    foreignKeys = [
        ForeignKey(
            entity = CharacterEntity::class,
            parentColumns = ["id"],
            childColumns = ["characterId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["characterId"])]
)
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val characterId: Long,
    val title: String,
    val lastMessagePreview: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["conversationId"])]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val conversationId: Long,
    val isUser: Boolean,
    val text: String,
    val isPlaceholder: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class CharacterSummary(
    val character: CharacterEntity,
    val conversationCount: Int,
    val lastConversationId: Long?,
    val lastConversationUpdatedAt: Long?,
    val lastMessagePreview: String?
)

data class ConversationWithCharacter(
    val conversation: ConversationEntity,
    val character: CharacterEntity,
    val messageCount: Int
)
