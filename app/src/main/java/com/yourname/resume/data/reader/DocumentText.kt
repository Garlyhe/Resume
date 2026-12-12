package com.yourname.resume.data.reader

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.zip.ZipInputStream

/**
 * 从 docx / txt / md 里抽出可读的纯文本。
 *
 * 为什么不用第三方库：
 * - 渲染 docx 的排版需要几百 KB 的引擎（布局、字体、表格），为一个"只读预览"不值。
 * - 而 .docx 本质是 zip，正文在 `word/document.xml` 里，把标签去掉就是文字。
 *   段落 `</w:p>` 换成换行，制表符 `<w:tab/>` 换成 \t，就足够读了。
 *
 * 老式 .doc / .rtf 是二进制或富文本格式，这里不解析，交给系统应用打开。
 */
object DocumentText {

    /** 读取上限：防止有人丢进一个 200 MB 的 txt 把内存吃穿。 */
    private const val MAX_CHARS = 400_000

    sealed interface Result {
        data class Text(val text: String) : Result
        data class Unsupported(val reason: String) : Result
        data class Failure(val message: String) : Result
    }

    suspend fun read(context: Context, uri: Uri, displayName: String): Result =
        withContext(Dispatchers.IO) {
            val ext = displayName.substringAfterLast('.', "").lowercase()
            val raw = try {
                when (ext) {
                    "docx" -> readDocx(context, uri)
                    "txt", "md", "rtf" -> readPlain(context, uri, ext)
                    else -> Result.Unsupported(".$ext 格式无法直接显示")
                }
            } catch (e: Exception) {
                Result.Failure(e.message ?: "读取失败")
            }
            /*
             * 空格归一化。
             *
             * docx 用全角空格 U+3000 做段首缩进非常常见，转成纯文本后它会原样
             * 混进正文 —— 排版时字距凭空撑开、断行处还会露出半格空白，看起来
             * 像"正文里有个洞"。U+00A0（不换行空格）同理，还会让断行算法
             * 以为那里不能断，挤出超长行。
             *
             * 只在这里洗一次：read() 是唯一的出口，下游的排版、分页、朗读切句
             * 拿到的都是干净文本，不必在渲染层对每一段反复 replace。
             */
            if (raw is Result.Text) {
                Result.Text(raw.text.replace('\u3000', ' ').replace('\u00A0', ' '))
            } else {
                raw
            }
        }

    private fun readDocx(context: Context, uri: Uri): Result {
        val stream = context.contentResolver.openInputStream(uri)
            ?: return Result.Failure("无法打开文件")
        stream.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name == "word/document.xml") {
                        val xml = zip.readBytes().decodeToString()
                        return Result.Text(xmlToText(xml))
                    }
                    entry = zip.nextEntry
                }
            }
        }
        return Result.Failure("这个 docx 里没有正文（可能是空文档或已损坏）")
    }

    private fun readPlain(context: Context, uri: Uri, ext: String): Result {
        val stream = context.contentResolver.openInputStream(uri)
            ?: return Result.Failure("无法打开文件")
        stream.use { input ->
            val bytes = input.readBytes()
            val raw = if (bytes.size > 3 &&
                bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
            ) bytes.decodeToString(3, bytes.size) else bytes.decodeToString()

            val text = when (ext) {
                // rtf 只有最粗糙的清理：去掉控制字，够看清写了什么
                "rtf" -> raw
                    .replace(Regex("""\\'[0-9a-fA-F]{2}"""), "")
                    .replace(Regex("""\\[a-zA-Z]+-?\d* ?"""), "")
                    .replace(Regex("[{}]"), "")
                else -> raw
            }
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return Result.Failure("文件是空的")
            return Result.Text(
                if (trimmed.length > MAX_CHARS) trimmed.take(MAX_CHARS) + "\n\n…（后面还有内容，已截断）"
                else trimmed
            )
        }
    }

    /**
     * 从 WordprocessingML 里抠文字。
     *
     * 只做三件事，够用的原因：阅读而不是还原排版，保留段落与换行就够。
     * 段落结束 </w:p> → 换行；<w:tab/> → 制表符；其余标签全删。
     */
    private fun xmlToText(xml: String): String {
        val body = xml
            .replace("<w:tab/>", "\t")
            .replace("<w:br/>", "\n")
            .replace("</w:p>", "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
        return body
            .lines()
            .joinToString("\n") { it.trimEnd() }
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }
}
