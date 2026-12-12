package com.yourname.resume.data.repo

import com.yourname.resume.data.db.ResumeDatabase
import com.yourname.resume.data.model.MediaItemEntity
import com.yourname.resume.data.model.ProgressEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * 进度仓库 —— 续播的唯一真相源。
 *
 * 关键设计：
 * 1. 写入走 UPSERT，行不存在就插入，不需要先查。
 * 2. 结束位置在片尾前 3 秒内算"已完成"，下次不自动续播而是从头开始。
 * 3. 播放位置小于 5 秒视为没真正开始，不记录，避免"误点"污染续播。
 */
/**
 * 写盘 / 续播的统一门槛（毫秒）。
 * 20 秒以内的素材按 6% 判定，其它按 1 秒判定；
 * 下限 250ms 保证极短素材也不会把"真的点开听了"判成误点。
 */
fun resumeGateMs(durationMs: Long): Long {
    val ratioGate = if (durationMs in 1L..20_000L) (durationMs * 6 / 100) else 1_000L
    return ratioGate.coerceIn(250L, 1_000L)
}

class ProgressRepository(private val db: ResumeDatabase) {
    private val progressDao = db.progressDao()

    fun observeRecent(): Flow<List<ProgressEntity>> = progressDao.observeAll()

    /** 全量进度，供列表展示与排序使用。 */
    fun observeAll(): Flow<List<ProgressEntity>> = progressDao.observeAll()

    fun observeLatest(): Flow<ProgressEntity?> = progressDao.observeMostRecent()

    fun observeByUri(uri: String): Flow<ProgressEntity?> = progressDao.observeByUri(uri)

    suspend fun find(uri: String): ProgressEntity? =
        withContext(Dispatchers.IO) { progressDao.findByUri(uri) }

    /** 一次性查询"上一条播放记录"，供冷启动续播使用（不订阅 Flow）。 */
    suspend fun findLatestOnce(): ProgressEntity? =
        withContext(Dispatchers.IO) { progressDao.findMostRecent() }

    /**
     * 保存进度。由 PlaybackService 节流调用（默认 2 秒一次 + 关键事件立即写）。
     */
    suspend fun save(
        uri: String,
        positionMs: Long,
        durationMs: Long,
        speed: Float,
        media: MediaItemEntity?,
    ) = withContext(Dispatchers.IO) {
        if (uri.isBlank()) return@withContext
        // 太靠前的播放不记录（防误点污染续播）。
        // 但固定 5 秒门槛对短音频是致命的：5 秒的样本播到 18% 只有 0.9 秒，
        // 永远存不下，首页圆环于是一直显示 0%。短素材改看比例，长音频仍看 5 秒内的绝对位置。
        if (positionMs < resumeGateMs(durationMs)) return@withContext

        // 尾巴同样按比例：短素材写死 3 秒会把它一半以上的时长都算成"已完成"，
        // 一旦标成 completed，下次打开就从第一秒重放。
        val completedTail = (durationMs / 10).coerceIn(500L, 3_000L)
        val completed = durationMs > 0 && positionMs >= durationMs - completedTail

        progressDao.upsert(
            ProgressEntity(
                mediaUri = uri,
                positionMs = if (completed) durationMs else positionMs,
                durationMs = durationMs,
                completed = completed,
                updatedAt = System.currentTimeMillis(),
                speed = speed,
                mediaId = media?.id ?: 0,
                folderId = media?.folderId ?: 0,
            )
        )
    }

    /**
     * 阅读进度。复用同一张表，但语义换成"第几页 / 共几页"：
     * positionMs 存页码（0 基），durationMs 存总页数。
     *
     * 为什么不另开一张表：首页只需要一个"读了多少"的比率来画进度条，
     * 而完成判定、最近阅读排序、跨重启恢复的逻辑与音频完全一致。
     * 复用比新增一张表少一套迁移、少一套 Dao，收益明显。
     */
    suspend fun saveReading(
        uri: String,
        page: Int,
        pageCount: Int,
        media: MediaItemEntity?,
        completed: Boolean = false,
        anchorRatio: Float = -1f,
    ) = withContext(Dispatchers.IO) {
        if (uri.isBlank() || pageCount <= 0) return@withContext
        /*
         * 内容锚点。
         *
         * 调用方若能算出「已读内容占全文的比例」就传进来；没传（-1）或页数只有
         * 一页时，用页号反推一个 —— 单页文档的比例意义本来就不大。
         * 钳在 0..1，且**不做任何"只增不减"的处理**：用户往回翻就是在往回读，
         * 比例必须跟着回落，否则下次恢复会跳到比实际更后面。
         */
        val ratio = if (anchorRatio >= 0f) {
            anchorRatio
        } else {
            /*
             * 兜底用页号反推。分母是 pageCount - 1 而不是 pageCount：
             * 恢复侧 pageAtRatio() 用的是 round(ratio * (total - 1))，
             * 两边必须同一口径，否则第 1 页会存成 1/12=0.083，回算成
             * round(0.083*11)=1，多跳一页。
             */
            if (pageCount > 1) page.toFloat() / (pageCount - 1).toFloat() else 0f
        }.coerceIn(0f, 1f)
        progressDao.upsert(
            ProgressEntity(
                mediaUri = uri,
                positionMs = page.toLong(),
                durationMs = pageCount.toLong(),
                completed = completed,
                updatedAt = System.currentTimeMillis(),
                speed = 1f,
                mediaId = media?.id ?: 0,
                folderId = media?.folderId ?: 0,
                anchorRatio = ratio,
            )
        )
    }

    suspend fun markCompleted(uri: String, durationMs: Long) = withContext(Dispatchers.IO) {        val existing = progressDao.findByUri(uri)
        progressDao.upsert(
            (existing ?: ProgressEntity(mediaUri = uri)).copy(
                positionMs = durationMs,
                durationMs = durationMs,
                completed = true,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun clear(uri: String) = withContext(Dispatchers.IO) {
        progressDao.deleteByUri(uri)
    }
}
