package com.yourname.resume.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 一个用户选中的文件夹（SAF tree）。
 *
 * 一个 App 只有一个目录列表，不按内容类型登记。
 * 唯一索引落在 pathKey 上：
 * 同一个文件夹被导入两次时必须命中同一行，否则会出现两个指向同一路径的
 * 目录、列表里两份文件、进度却是同一个 uri 的错乱状态。
 */
@Entity(
    tableName = "folders",
    indices = [Index(value = ["pathKey"], unique = true)],
)
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** SAF tree uri 的字符串形式，稳定标识 */
    val pathKey: String,
    /** 展示名，一般是文件夹最后一段 */
    val displayName: String,
    /** 最近一次扫描时间，0 表示从未扫过 */
    val lastScanAt: Long = 0,
    /** 扫描到的文件条数（音视频 + 文档），用于首页展示 */
    val itemCount: Int = 0,
    /** 是否来自 SAF */
    val isSaf: Boolean = false,
)
