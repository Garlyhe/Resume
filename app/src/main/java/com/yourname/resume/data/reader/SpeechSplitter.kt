package com.yourname.resume.data.reader

/**
 * 把一段正文切成「适合逐句朗读」的片段。
 *
 * 为什么不能整段丢给 TTS：
 * - 引擎单次输入上限 4000 字，长段落会直接被拒；
 * - 更实际的原因是**逐句高亮** —— 用户要看到「现在读到哪一句」，
 *   就必须有句级粒度，否则只能整段一起变色，等于没有提示。
 *
 * 切分规则（中文为主，兼顾英文与混排）：
 * 1. 句末标点（。！？；…!?;）处切，并把紧随的收尾引号/括号一并吞进去，
 *    避免出现「他说：」/「。 」这种把引号留到下一句的残句；
 * 2. 一段话长到 80 字还没有句末标点时，在逗号/顿号/冒号处软切，
 *    保证高亮和朗读都有可见的推进节奏；
 * 3. 极端情况（没有标点的长串英文）到 140 字强制切断，防止一句撑满整页。
 *
 * 返回的是**原字符串里的下标区间**（含首含尾），调用方据此加高亮样式。
 * 不对原串做任何裁剪或改写，纯粹是「切哪儿」。
 */
object SpeechSplitter {

    /** 超过这个长度且遇到逗号就软切。 */
    private const val SOFT_CUT = 80

    /** 无论有没有标点，超过这个长度都强制切。 */
    private const val HARD_CUT = 140

    private const val TERMINATORS = "。！？；…!?;"
    private const val TRAILERS = "”’」』）)\"'》〉】"
    private const val SOFT_BREAKS = "，,、：:"

    /**
     * 切分 [text]，返回非空白片段的区间列表。
     *
     * 空白（空格、换行、制表）永远落在句界之外 —— 朗读时它们只是停顿，
     * 高亮时更不该把前后的空白一起点亮。
     */
    fun ranges(text: String): List<IntRange> {
        val n = text.length
        if (n == 0) return emptyList()

        val out = ArrayList<IntRange>(16)
        var start = -1
        var i = 0

        while (i < n) {
            val c = text[i]

            if (start < 0) {
                if (c.isWhitespace()) {
                    i++
                    continue
                }
                start = i
            }

            if (c in TERMINATORS) {
                var j = i
                while (j + 1 < n && text[j + 1] in TRAILERS) j++
                emit(out, text, start, j)
                i = j + 1
                start = -1
                continue
            }

            val len = i - start + 1
            if ((len >= SOFT_CUT && c in SOFT_BREAKS) || len >= HARD_CUT) {
                emit(out, text, start, i)
                i++
                start = -1
                continue
            }

            i++
        }

        if (start in 0 until n) emit(out, text, start, n - 1)
        return out
    }

    /** 片段的纯文本（去掉首尾空白），朗读时用它。 */
    fun slice(text: String, range: IntRange): String =
        text.substring(range.first, (range.last + 1).coerceAtMost(text.length)).trim()

    private fun emit(out: MutableList<IntRange>, text: String, from: Int, to: Int) {
        if (from < 0 || to < from) return
        var a = from
        var b = to
        while (a <= b && text[a].isWhitespace()) a++
        while (b >= a && text[b].isWhitespace()) b--
        if (a <= b) out += a..b
    }
}
