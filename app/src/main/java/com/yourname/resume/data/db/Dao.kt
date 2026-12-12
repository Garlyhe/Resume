package com.yourname.resume.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.yourname.resume.data.model.FolderEntity
import com.yourname.resume.data.model.MediaItemEntity
import com.yourname.resume.data.model.ProgressEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY lastScanAt DESC")
    fun observeAll(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE pathKey = :pathKey LIMIT 1")
    suspend fun findByPathKey(pathKey: String): FolderEntity?

    @Query("SELECT * FROM folders WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): FolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: FolderEntity): Long

    @Query("UPDATE folders SET lastScanAt = :at, itemCount = :count WHERE id = :id")
    suspend fun updateScanResult(id: Long, at: Long, count: Int)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface MediaItemDao {
    @Query("SELECT * FROM media_items WHERE folderId = :folderId ORDER BY orderIndex ASC")
    fun observeByFolder(folderId: Long): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE folderId = :folderId ORDER BY orderIndex ASC")
    suspend fun listByFolder(folderId: Long): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): MediaItemEntity?

    @Query("SELECT * FROM media_items WHERE uri = :uri LIMIT 1")
    suspend fun findByUri(uri: String): MediaItemEntity?

    @Query("SELECT COUNT(*) FROM media_items WHERE folderId = :folderId")
    suspend fun countInFolder(folderId: Long): Int

    /**
     * 队列内偏移：给定当前项的 orderIndex，取同文件夹内前/后一个。
     *
     * 注意：SQL 运算符不能当参数拼进去 —— 拼成字符串模板会让 Room 编译期
     * 报 UNEXPECTED_CHAR 直接失败。运算符必须写死在注解里，所以拆成
     * next / previous 两个固定查询。
     */
    @Query(
        "SELECT * FROM media_items WHERE folderId = :folderId " +
            "AND orderIndex > (SELECT orderIndex FROM media_items WHERE id = :currentId) " +
            "ORDER BY orderIndex ASC LIMIT 1"
    )
    suspend fun nextInFolder(folderId: Long, currentId: Long): MediaItemEntity?

    @Query(
        "SELECT * FROM media_items WHERE folderId = :folderId " +
            "AND orderIndex < (SELECT orderIndex FROM media_items WHERE id = :currentId) " +
            "ORDER BY orderIndex DESC LIMIT 1"
    )
    suspend fun previousInFolder(folderId: Long, currentId: Long): MediaItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<MediaItemEntity>)

    @Query("DELETE FROM media_items WHERE folderId = :folderId")
    suspend fun deleteByFolder(folderId: Long)

    @Query("DELETE FROM media_items WHERE folderId = :folderId AND uri NOT IN (:keep)")
    suspend fun deleteMissing(folderId: Long, keep: List<String>)
}

@Dao
interface ProgressDao {
    @Query("SELECT * FROM progress ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ProgressEntity>>

    @Query("SELECT * FROM progress ORDER BY updatedAt DESC LIMIT 1")
    fun observeMostRecent(): Flow<ProgressEntity?>

    @Query("SELECT * FROM progress ORDER BY updatedAt DESC LIMIT 1")
    suspend fun findMostRecent(): ProgressEntity?

    @Query("SELECT * FROM progress WHERE mediaUri = :uri LIMIT 1")
    suspend fun findByUri(uri: String): ProgressEntity?

    @Query("SELECT * FROM progress WHERE mediaUri = :uri LIMIT 1")
    fun observeByUri(uri: String): Flow<ProgressEntity?>

    @Upsert
    suspend fun upsert(progress: ProgressEntity)

    @Query("DELETE FROM progress WHERE mediaUri = :uri")
    suspend fun deleteByUri(uri: String)
}
