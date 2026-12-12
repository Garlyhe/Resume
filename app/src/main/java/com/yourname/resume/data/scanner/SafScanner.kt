package com.yourname.resume.data.scanner

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import com.yourname.resume.data.model.ContentKind
import com.yourname.resume.data.model.MediaItemEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * SAF 目录递归扫描器。
 *
 * 用 DocumentsContract 逐层遍历，避免一次性把整棵树的 uri 拉进内存。
 * 深度上限 12 层，防止用户误选整个存储根目录导致递归爆栈。
 *
 * 一次扫描收进**所有能识别的类型**：音频、视频、Word、PDF 混在同一个列表里。
 * 不做按类型分口导入 —— 同一个目录拆成四份，每份都要单独导入、单独排序，
 * 反而比不做分类更麻烦。分类信息只落在每一条记录上（[MediaItemEntity.kind]），
 * 用来决定点开之后去哪。
 */
class SafScanner(private val context: Context) {

    private val resolver = context.contentResolver

    data class ScanResult(
        val items: List<MediaItemEntity>,
        val folderName: String,
    )

    suspend fun scan(treeUri: Uri, folderId: Long): ScanResult =
        withContext(Dispatchers.IO) {
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootName = queryDisplayName(treeUri, rootDocId) ?: fallbackName(treeUri)
            val collected = mutableListOf<MediaItemEntity>()

            walk(treeUri, rootDocId, "", rootName, folderId, depth = 0, out = collected)

            // 自然排序后统一编号：第 2 个不会因为中间插了 3 个 PDF 就变成第 5 个。
            // 排序键是「相对路径 + 文件名」，这样父目录内部的顺序与子目录一致。
            collected.sortWith { a, b ->
                val byPath = NaturalOrder.compare(a.relativePath, b.relativePath)
                if (byPath != 0) byPath
                else NaturalOrder.compare(a.displayName, b.displayName)
            }
            val numbered = collected.mapIndexed { index, item ->
                item.copy(orderIndex = index)
            }

            ScanResult(numbered, rootName)
        }

    private fun walk(
        treeUri: Uri,
        docId: String,
        relativePath: String,
        rootName: String,
        folderId: Long,
        depth: Int,
        out: MutableList<MediaItemEntity>,
    ) {
        if (depth > 12) return

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )

        val subDirs = mutableListOf<Pair<String, String>>()

        runCatching {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val childId = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    val mime = cursor.getString(2) ?: ""
                    val size = if (cursor.isNull(3)) 0L else cursor.getLong(3)
                    val modified = if (cursor.isNull(4)) 0L else cursor.getLong(4)

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        subDirs += childId to name
                        continue
                    }

                    // 认不出类型的直接跳过（.nomedia、.DS_Store、.apk 等）
                    val itemKind = ContentKind.fromExtension(
                        name.substringAfterLast('.', "")
                    ) ?: continue

                    // 隐藏文件基本都是系统垃圾，收进来只会污染序号
                    if (name.startsWith(".")) continue

                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    // 根目录下的文件 relativePath 留空，子目录里存 "子目录名"
                    val itemPath = relativePath

                    out += MediaItemEntity(
                        folderId = folderId,
                        uri = docUri.toString(),
                        displayName = name,
                        relativePath = itemPath,
                        durationMs = 0, // 时长由播放器惰性填充
                        sizeBytes = size,
                        orderIndex = 0,
                        isVideo = itemKind == ContentKind.VIDEO,
                        kind = itemKind.id,
                        mimeType = mime.ifEmpty { guessMime(name) },
                        lastModified = modified,
                    )
                }
            }
        }

        for ((childId, childName) in subDirs) {
            val nextPath = if (relativePath.isEmpty()) childName else "$relativePath/$childName"
            walk(treeUri, childId, nextPath, rootName, folderId, depth + 1, out)
        }
    }

    private fun queryDisplayName(treeUri: Uri, docId: String): String? = runCatching {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        resolver.query(
            docUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    private fun fallbackName(uri: Uri): String = runCatching {
        val path = uri.path ?: return@runCatching "已选文件夹"
        path.substringAfterLast(':').substringAfterLast('/').ifEmpty { "已选文件夹" }
    }.getOrDefault("已选文件夹")

    private fun guessMime(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
    }
}
