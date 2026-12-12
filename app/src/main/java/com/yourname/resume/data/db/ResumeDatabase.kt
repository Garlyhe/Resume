package com.yourname.resume.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.yourname.resume.data.model.FolderEntity
import com.yourname.resume.data.model.MediaItemEntity
import com.yourname.resume.data.model.ProgressEntity

@Database(
    entities = [FolderEntity::class, MediaItemEntity::class, ProgressEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class ResumeDatabase : RoomDatabase() {
    abstract fun folderDao(): FolderDao
    abstract fun mediaItemDao(): MediaItemDao
    abstract fun progressDao(): ProgressDao

    companion object {
        @Volatile
        private var INSTANCE: ResumeDatabase? = null

        fun get(context: Context): ResumeDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ResumeDatabase::class.java,
                    "resume.db",
                )
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
