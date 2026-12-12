package com.yourname.resume.data.scanner

/**
 * 自然排序：把字符串切成「数字段」和「非数字段」交替比较。
 *
 * 能同时正确处理这些命名：
 *   01.mp3, 02.mp3, 10.mp3      → 1, 2, 10（而不是 1, 10, 2）
 *   第1课, 第2课, 第10课         → 1, 2, 10
 *   Ep.3, Ep.12, Ep.100         → 3, 12, 100
 *   1-02, 1-10, 2-01            → 逐段比
 *
 * 规则：
 * 1. 数字段按数值比，长度不同时短的在前（1 < 01 < 001）
 * 2. 非数字段不区分大小写比较，相同则退回原始比较保证稳定
 * 3. 前缀相同的文件，短名优先（a.mp3 < a2.mp3）
 */
object NaturalOrder : Comparator<String> {

    override fun compare(a: String, b: String): Int {
        if (a == b) return 0
        var i = 0
        var j = 0
        val la = a.length
        val lb = b.length

        while (i < la && j < lb) {
            val ca = a[i]
            val cb = b[j]
            val da = ca.isDigit()
            val db = cb.isDigit()

            if (da && db) {
                // 取出两边的完整数字段
                val startA = i
                while (i < la && a[i].isDigit()) i++
                val startB = j
                while (j < lb && b[j].isDigit()) j++
                val na = a.substring(startA, i)
                val nb = b.substring(startB, j)

                // 去掉前导零后按数值比
                val ta = na.trimStart('0')
                val tb = nb.trimStart('0')
                if (ta.length != tb.length) return ta.length - tb.length
                val cmp = ta.compareTo(tb)
                if (cmp != 0) return cmp
                // 数值相等且长度不同：前导零少的在前（1 < 01 < 001）
                if (na.length != nb.length) return na.length - nb.length
                // 数值和写法都相同 —— 继续比后面的段，不能在这里 return！
                // （否则 "1-01" 与 "1-02" 会被判为相等，排序直接失效）
                continue
            }

            if (da != db) {
                // 一个是数字一个不是：按字符码比较。
                // 数字 0-9 的码值都在字母之前，所以 "01.mp3" 仍排在 "abc.mp3" 前；
                // 而 '.' 这类分隔符码值更小，"a.mp3" 会正确排在 "a2.mp3" 前。
                return ca - cb
            }

            // 都是非数字：忽略大小写
            val xa = ca.lowercaseChar()
            val xb = cb.lowercaseChar()
            if (xa != xb) return xa - xb
            i++
            j++
        }

        // 一方是另一方前缀，短的在前
        val remA = la - i
        val remB = lb - j
        if (remA != remB) return remA - remB
        return a.compareTo(b)
    }
}
