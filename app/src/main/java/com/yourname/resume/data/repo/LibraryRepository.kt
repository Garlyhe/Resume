package com.yourname.resume.data.repo

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.yourname.resume.data.db.ResumeDatabase
import com.yourname.resume.data.model.FolderEntity
import com.yourname.resume.data.model.MediaItemEntity
import com.yourname.resume.data.scanner.SafScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * 资料库仓库：管理文件夹的导入、重扫、删除。
 *
 * 目录不按内容类型分组：
 * 一个目录扫进来，里面的音频、视频、Word、PDF 全在一个列表里按序号排队。
 * 每个文件自己的类型记在 MediaItemEntity.kind 上，只决定「点开之后去哪」。
 *
 * 扫描结果整体替换（同一文件夹内），保证序号连续且与磁盘一致。
 */
class LibraryRepository(
    private val context: Context,
    private val db: ResumeDatabase,
) {
    private val folderDao = db.folderDao()
    private val mediaDao = db.mediaItemDao()
    private val scanner = SafScanner(context)

    fun observeFolders(): Flow<List<FolderEntity>> = folderDao.observeAll()

    fun observeItems(folderId: Long): Flow<List<MediaItemEntity>> =
        mediaDao.observeByFolder(folderId)

    suspend fun listItems(folderId: Long): List<MediaItemEntity> =
        withContext(Dispatchers.IO) { mediaDao.listByFolder(folderId) }

    suspend fun findFolder(folderId: Long): FolderEntity? =
        withContext(Dispatchers.IO) { folderDao.findById(folderId) }

    suspend fun findItem(itemId: Long): MediaItemEntity? =
        withContext(Dispatchers.IO) { mediaDao.findById(itemId) }

    suspend fun findItemByUri(uri: String): MediaItemEntity? =
        withContext(Dispatchers.IO) { mediaDao.findByUri(uri) }

    /**
     * 导入一个 SAF 目录。已存在则重扫。
     * 返回 (folderId, 扫描到多少条)
     */
    suspend fun importFolder(treeUri: Uri): Pair<Long, Int> =
        withContext(Dispatchers.IO) {
            // 必须拿持久权限，否则重启进程后 SAF 句柄失效 —— 这是断点续播能跨重启的前提
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }

            val pathKey = treeUri.toString()
            val existing = folderDao.findByPathKey(pathKey)

            val folderId = existing?.id ?: folderDao.insert(
                FolderEntity(
                    pathKey = pathKey,
                    displayName = "",
                    isSaf = true,
                )
            )

            // 先扫，扫完再整体替换，避免中途失败丢失已有数据
            val result = scanner.scan(treeUri, folderId)

            folderDao.findById(folderId)?.let { f ->
                if (f.displayName.isBlank() || f.displayName != result.folderName) {
                    folderDao.insert(f.copy(displayName = result.folderName))
                }
            }

            mediaDao.deleteByFolder(folderId)
            if (result.items.isNotEmpty()) {
                mediaDao.insertAll(result.items)
            }

            folderDao.updateScanResult(
                id = folderId,
                at = System.currentTimeMillis(),
                count = result.items.size,
            )

            folderId to result.items.size
        }

    suspend fun rescan(folderId: Long): Int = withContext(Dispatchers.IO) {
        val folder = folderDao.findById(folderId) ?: return@withContext 0
        val uri = Uri.parse(folder.pathKey)
        val items = scanner.scan(uri, folderId).items
        mediaDao.deleteByFolder(folderId)
        if (items.isNotEmpty()) mediaDao.insertAll(items)
        folderDao.updateScanResult(folderId, System.currentTimeMillis(), items.size)
        items.size
    }

    suspend fun removeFolder(folderId: Long) = withContext(Dispatchers.IO) {
        folderDao.deleteById(folderId)
    }

    /** 队列里找下一集 / 上一集 */
    suspend fun neighbor(folderId: Long, currentId: Long, next: Boolean): MediaItemEntity? =
        withContext(Dispatchers.IO) {
            if (next) {
                mediaDao.nextInFolder(folderId, currentId)
            } else {
                mediaDao.previousInFolder(folderId, currentId)
            }
        }
}
