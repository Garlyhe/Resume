package com.yourname.resume.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 播放进度。这是整个 App 的核心表 —— 续播的唯一真相源。
 *
 * 设计要点：
 * - mediaUri 作为主键，即使数据库重建、文件夹重扫也能凭 uri 恢复进度。
 * - positionMs 每次节流写入，updatedAt 用于解决"多端写入谁赢"。
 * - completed 标记听完/看完，首页据此跳过已完成内容。
 */
@Entity(tableName = "progress", indices = [Index(value = ["updatedAt"])])
data class ProgressEntity(
    @PrimaryKey val mediaUri: String,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val completed: Boolean = false,
    /** 最近一次播放时间戳，Home 页"最近"排序用 */
    val updatedAt: Long = System.currentTimeMillis(),
    /** 播放速度，恢复时一并还原 */
    val speed: Float = 1f,
    /** 上次播放时的 mediaId，方便快速定位 */
    val mediaId: Long = 0,
    /** 所属文件夹，用于"继续这个文件夹" */
    val folderId: Long = 0,
    /**
     * 阅读类文档的「内容锚点」：已读内容占全文的比例，0..1。
     *
     * 为什么需要它：
     * 阅读进度只用 [positionMs] 存「第几页」是不够的。页数是排版产物 ——
     * 同一份 Word 竖屏 2 页、横屏 5 页、字号 1.3 倍又变 4 页。存页号就等于
     * 把「第 2 页」这个**索引**当成位置，排版一变索引就指向完全不同的正文。
     *
     * 比例则与页数无关：横屏 5 页的第 2 页 = 40%，竖屏 2 页的 40% 仍是
     * 读者刚才看的那一段。恢复时用它反算页号即可。
     *
     * 音视频不用这个字段（它们的 [positionMs] 本身就是时间轴，天然稳定），
     * 保持 0 即可。
     */
    val anchorRatio: Float = 0f,
)
