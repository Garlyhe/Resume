package com.yourname.resume.data.model

/**
 * 单个文件的内容类型。
 *
 * 这个枚举**不用于界面上的切换口**：首页只有一个混合列表，
 * 一个文件夹里有什么就全列出来，靠序号排队。
 *
 * 但它是必要的：列表里每一行需要知道自己是音频、视频还是文档，
 * 才能决定点下去是进播放器还是进阅读器、要不要显示时长、角标画成什么。
 * 也就是说：分类信息留在**单条数据**上，不上升到**目录**这一层。
 */
enum class ContentKind(
    /** 存进数据库的稳定字符串。用字符串而不是 ordinal：以后加类型时不会把老数据顶错位。 */
    val id: String,
    val label: String,
    /** 只读类型：点开进阅读器，不参与播放队列。 */
    val readOnly: Boolean,
) {
    AUDIO("audio", "音频", readOnly = false),
    VIDEO("video", "视频", readOnly = false),
    WORD("Word", "Word", readOnly = true),
    PDF("PDF", "PDF", readOnly = true),
    ;

    companion object {
        fun fromId(id: String?): ContentKind =
            entries.firstOrNull { it.id == id } ?: AUDIO

        /** 由扩展名推断类型。扫描器用它给每个文件归类。 */
        fun fromExtension(ext: String): ContentKind? = when (ext.lowercase()) {
            "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma", "amr", "mka", "ape" -> AUDIO
            "mp4", "mkv", "webm", "avi", "mov", "flv", "3gp", "ts", "m4v", "wmv", "rmvb" -> VIDEO
            "doc", "docx", "rtf", "odt" -> WORD
            "pdf" -> PDF
            else -> null
        }

        /** 列表角标用的短标签。太长的会把行挤变形。 */
        fun labelOf(kind: ContentKind): String = when (kind) {
            AUDIO -> "音频"
            VIDEO -> "视频"
            WORD -> "Word"
            PDF -> "PDF"
        }
    }
}
