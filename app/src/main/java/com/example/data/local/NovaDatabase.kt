package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String, // "user" or "assistant"
    val content: String,
    val actionTag: String? = null,
    val actionSuccess: Boolean? = null,
    val isError: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "code_snippets")
data class CodeSnippetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val language: String,
    val code: String,
    val prompt: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "quick_commands")
data class QuickCommandEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val triggerPhrase: String,
    val actionInstruction: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    fun observeMessages(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages")
    suspend fun clearMessages()

    @Query("DELETE FROM chat_messages WHERE id = :id")
    suspend fun deleteMessage(id: Long)
}

@Dao
interface CodeSnippetDao {
    @Query("SELECT * FROM code_snippets ORDER BY timestamp DESC")
    fun observeSnippets(): Flow<List<CodeSnippetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnippet(snippet: CodeSnippetEntity): Long

    @Query("DELETE FROM code_snippets WHERE id = :id")
    suspend fun deleteSnippet(id: Long)
}

@Dao
interface QuickCommandDao {
    @Query("SELECT * FROM quick_commands ORDER BY timestamp DESC")
    fun observeCommands(): Flow<List<QuickCommandEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCommand(command: QuickCommandEntity): Long

    @Query("DELETE FROM quick_commands WHERE id = :id")
    suspend fun deleteCommand(id: Long)
}

@Database(
    entities = [
        ChatMessageEntity::class,
        CodeSnippetEntity::class,
        QuickCommandEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NovaDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun codeSnippetDao(): CodeSnippetDao
    abstract fun quickCommandDao(): QuickCommandDao

    companion object {
        @Volatile
        private var INSTANCE: NovaDatabase? = null

        fun getInstance(context: Context): NovaDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NovaDatabase::class.java,
                    "nova_assistant.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
    }
}

class NovaLocalRepository(private val database: NovaDatabase) {
    private val chatDao = database.chatDao()
    private val snippetDao = database.codeSnippetDao()
    private val commandDao = database.quickCommandDao()

    val messages: Flow<List<ChatMessageEntity>> = chatDao.observeMessages()
    val snippets: Flow<List<CodeSnippetEntity>> = snippetDao.observeSnippets()
    val quickCommands: Flow<List<QuickCommandEntity>> = commandDao.observeCommands()

    suspend fun addMessage(
        role: String,
        content: String,
        actionTag: String? = null,
        actionSuccess: Boolean? = null,
        isError: Boolean = false
    ): Long = chatDao.insertMessage(
        ChatMessageEntity(
            role = role,
            content = content,
            actionTag = actionTag,
            actionSuccess = actionSuccess,
            isError = isError
        )
    )

    suspend fun clearChat() = chatDao.clearMessages()

    suspend fun deleteMessage(id: Long) = chatDao.deleteMessage(id)

    suspend fun saveSnippet(title: String, language: String, code: String, prompt: String = "") =
        snippetDao.insertSnippet(
            CodeSnippetEntity(
                title = title,
                language = language,
                code = code,
                prompt = prompt
            )
        )

    suspend fun deleteSnippet(id: Long) = snippetDao.deleteSnippet(id)

    suspend fun addQuickCommand(triggerPhrase: String, actionInstruction: String) =
        commandDao.insertCommand(
            QuickCommandEntity(
                triggerPhrase = triggerPhrase.trim(),
                actionInstruction = actionInstruction.trim()
            )
        )

    suspend fun deleteQuickCommand(id: Long) = commandDao.deleteCommand(id)
}
