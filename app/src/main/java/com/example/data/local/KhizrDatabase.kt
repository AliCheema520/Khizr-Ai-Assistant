package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ConversationSessionEntity::class, ChatMessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class KhizrDatabase : RoomDatabase() {
    abstract fun khizrDao(): KhizrDao

    companion object {
        @Volatile
        private var INSTANCE: KhizrDatabase? = null

        fun getInstance(context: Context): KhizrDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KhizrDatabase::class.java,
                    "khizr_memory.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
