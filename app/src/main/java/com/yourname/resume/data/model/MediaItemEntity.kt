package com.yourname.resume.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 一条本地文件。uri 是唯一的（content:// 或 file://）。
 * orderIndex 是自然排序后的位置，队列播放依赖它。
 *
 * 音视频之外的 Word/PDF 也走这张表：它们同样需要序号、同样需要在列表里
 * 排序、同样要记住"读到第几页"。分成两张表会让列表代码出现两套分支，
 * 而它们的差别其实只在"点开之后去哪"。
 */
@Entity(
    tableName = "media_items",
    foreignKeys = [
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [
        Index(value = ["uri"], unique = true),
        Index(value = ["folderId"]),
        Index(value = ["orderIndex"]),
    ],
)
data class MediaItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val folderId: Long,
    val uri: String,
    /** 原始文件名，含扩展名 */
    val displayName: String,
    /** 相对文件夹的路径，用于分组展示 */
    val relativePath: String = "",
    val durationMs: Long = 0,
    val sizeBytes: Long = 0,
    /** 自然排序后的序号，从 0 开始 */
    val orderIndex: Int = 0,
    /** 视频标记。阅读类（Word/PDF）恒为 false，播放器不处理它们。 */
    val isVideo: Boolean = false,
    /** 内容类型，存 ContentKind.id。用字符串而不是 ordinal，见 ContentKind 的注释。 */
    val kind: String = ContentKind.AUDIO.id,
    val mimeType: String = "",
    /** 上次扫描时的 lastModified，用来检测文件是否变化 */
    val lastModified: Long = 0,
) {
    val contentKind: ContentKind get() = ContentKind.fromId(kind)
}
