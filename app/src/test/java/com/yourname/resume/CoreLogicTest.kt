package com.yourname.resume

import com.yourname.resume.data.model.ProgressEntity
import com.yourname.resume.data.scanner.NaturalOrder
import com.yourname.resume.playback.ProgressRestorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纯 JVM 单元测试：覆盖两个最核心、也最容易出错的纯逻辑。
 *
 * 1. NaturalOrder —— "按序号排序" 是这个 App 的卖点之一，
 *    如果 10 排到 2 前面，整个使用体验就崩了。
 * 2. ProgressRestorer —— "断点续播" 的决策逻辑，
 *    什么情况下接着播、什么情况下从头来。
 */
class CoreLogicTest {

    // ── 序号排序 ──────────────────────────────────────────

    private fun sorted(vararg names: String): List<String> =
        names.toList().sortedWith(NaturalOrder)

    @Test
    fun `数字按数值排序而非字典序`() {
        val input = arrayOf("10.mp3", "2.mp3", "1.mp3")
        assertEquals(listOf("1.mp3", "2.mp3", "10.mp3"), sorted(*input))
    }

    @Test
    fun `带前导零的序号正确排序`() {
        val input = arrayOf("03.mp3", "01.mp3", "02.mp3", "10.mp3", "09.mp3")
        assertEquals(
            listOf("01.mp3", "02.mp3", "03.mp3", "09.mp3", "10.mp3"),
            sorted(*input),
        )
    }

    @Test
    fun `中文课程序号`() {
        val input = arrayOf("第10课.mp3", "第2课.mp3", "第1课.mp3")
        assertEquals(
            listOf("第1课.mp3", "第2课.mp3", "第10课.mp3"),
            sorted(*input),
        )
    }

    @Test
    fun `英文集号 Ep`() {
        val input = arrayOf("Ep.100.mp4", "Ep.3.mp4", "Ep.12.mp4")
        assertEquals(
            listOf("Ep.3.mp4", "Ep.12.mp4", "Ep.100.mp4"),
            sorted(*input),
        )
    }

    @Test
    fun `多段数字逐段比较`() {
        val input = arrayOf("2-01.mp3", "1-10.mp3", "1-02.mp3")
        assertEquals(
            listOf("1-02.mp3", "1-10.mp3", "2-01.mp3"),
            sorted(*input),
        )
    }

    @Test
    fun `数值相等时前导零少的在前`() {
        // 1 < 01 < 001
        assertEquals(
            listOf("1.mp3", "01.mp3", "001.mp3"),
            sorted("001.mp3", "01.mp3", "1.mp3"),
        )
    }

    @Test
    fun `前缀相同时短名优先`() {
        assertEquals(
            listOf("a.mp3", "a2.mp3"),
            sorted("a2.mp3", "a.mp3"),
        )
    }

    @Test
    fun `大小写不敏感但仍然有确定顺序`() {
        // 忽略大小写比较完仍相同，会退回原始字符串比较，
        // 保证 Comparator 满足全序（sort 不会抛 "Comparison method violates its general contract"）
        val ab = NaturalOrder.compare("Track1.mp3", "track1.mp3")
        val ba = NaturalOrder.compare("track1.mp3", "Track1.mp3")
        // 反对称：一正一负
        assertTrue(ab < 0 || ba < 0)
        assertEquals(0, Integer.signum(ab) + Integer.signum(ba))
        // 全序：大小写不同的同名文件必须能稳定排序且不丢元素
        val result = sorted("track2.mp3", "Track1.mp3", "Track2.mp3")
        assertEquals(3, result.size)
    }

    @Test
    fun `数字开头的文件名排在字母前`() {
        val input = arrayOf("apple.mp3", "01.mp3", "Zebra.mp3")
        val result = sorted(*input)
        assertEquals("01.mp3", result.first())
    }

    @Test
    fun `点号分隔符优先于数字保证短名在前`() {
        assertEquals(
            listOf("a.mp3", "a2.mp3", "a10.mp3"),
            sorted("a10.mp3", "a.mp3", "a2.mp3"),
        )
    }

    @Test
    fun `空列表和单元素不崩`() {
        assertEquals(emptyList<String>(), sorted())
        assertEquals(listOf("only.mp3"), sorted("only.mp3"))
    }

    // ── 续播位置 ──────────────────────────────────────────

    private fun progress(
        positionMs: Long,
        durationMs: Long = 600_000L,
        completed: Boolean = false,
    ) = ProgressEntity(
        mediaUri = "content://test/1",
        positionMs = positionMs,
        durationMs = durationMs,
        completed = completed,
    )

    @Test
    fun `没有记录时从头开始`() {
        assertEquals(0L, ProgressRestorer.restorePosition(null, 600_000L))
    }

    @Test
    fun `未完成时从上次位置继续`() {
        assertEquals(
            120_000L,
            ProgressRestorer.restorePosition(progress(120_000L), 600_000L),
        )
    }

    @Test
    fun `已完成时从头开始`() {
        assertEquals(
            0L,
            ProgressRestorer.restorePosition(progress(600_000L, completed = true), 600_000L),
        )
    }

    @Test
    fun `位置为负或零时从头开始`() {
        assertEquals(0L, ProgressRestorer.restorePosition(progress(0L), 600_000L))
        assertEquals(0L, ProgressRestorer.restorePosition(progress(-5L), 600_000L))
    }

    @Test
    fun `只剩不到十秒时从头开始避免一打开就结束`() {
        // 剩 9 秒 —— 从头
        assertEquals(
            0L,
            ProgressRestorer.restorePosition(progress(591_000L), 600_000L),
        )
        // 剩 11 秒 —— 继续
        assertEquals(
            589_000L,
            ProgressRestorer.restorePosition(progress(589_000L), 600_000L),
        )
    }

    @Test
    fun `传入时长为零时回退用记录里的时长`() {
        // durationMs 参数为 0，应该用 progress.durationMs = 600_000
        // 位置 591_000 剩 9 秒 → 从头
        assertEquals(
            0L,
            ProgressRestorer.restorePosition(progress(591_000L), 0L),
        )
    }

    @Test
    fun `时长未知时保守地沿用记录位置`() {
        val p = ProgressEntity(mediaUri = "x", positionMs = 50_000L, durationMs = 0L)
        assertEquals(50_000L, ProgressRestorer.restorePosition(p, 0L))
    }
}
