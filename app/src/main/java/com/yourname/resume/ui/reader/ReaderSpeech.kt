package com.yourname.resume.ui.reader

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.yourname.resume.playback.AudioArbiter
import java.util.Locale

/**
 * 路线 A：调用**系统自带**的 TTS 引擎朗读当前文档。
 *
 * 为什么走系统引擎而不是云端：
 * 不需要联网、不需要 API key、不依赖未公开接口，装上就能用。
 * 代价是音色由手机里装的引擎决定 —— 这一点在 UI 上要说清楚，
 * 不能让用户以为是"我们的声音"。
 *
 * ── 三个实现上的硬约束 ────────────────────────────────────────────
 *
 * 1. `TextToSpeech` 只能在**主线程**上创建和调用。构造是异步的，
 *    `onInit` 之前调任何方法都会被忽略，所以这里有一个 [Status.Loading]
 *    闸门：未就绪时 start() 只记下意图，等 onInit 回来再补发。
 *
 * 2. 引擎可能**根本不存在**（不少定制 ROM 会把 TTS 剥掉）。
 *    这时 onInit 回 ERROR，必须让用户看见原因，而不是点了个没反应的按钮。
 *
 * 3. 朗读进度来自 `UtteranceProgressListener`，它的回调在 binder 线程上，
 *    而我们改的是 Compose 的 snapshot state —— 一律 post 回主线程再改，
 *    避免和组合期间的读取交错。
 *
 * 生命周期：界面离开时必须 [shutdown]，否则引擎会一直持有 Context 说话。
 */
class ReaderSpeech(context: Context) {

    enum class Status { Loading, Ready, Unavailable }

    private val main = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null

    var status: Status by mutableStateOf(Status.Loading)
        private set

    var speaking: Boolean by mutableStateOf(false)
        private set

    /** 正在朗读的句序号；-1 表示当前没有朗读位置（已停或读完）。 */
    var current: Int by mutableIntStateOf(-1)
        private set

    /** 已装载的句子数。0 表示这篇文档还没装载。 */
    var unitCount: Int by mutableIntStateOf(0)
        private set

    /** 给用户看的一句话说明（无引擎 / 引擎语言不支持）。 */
    var message: String? by mutableStateOf(null)
        private set

    /** 用户手动关掉说明条。 */
    fun dismissMessage() {
        message = null
    }

    private var units: List<String> = emptyList()

    /** 用户已经按过"停止"，后续 onDone 不应再推进。 */
    private var halted = false

    /** 引擎还没就绪时用户就点了播放，记住这个意图，onInit 后补发。 */
    private var pendingStart = false

    /**
     * 注册到 [AudioArbiter] 的那个回调本身要留个引用：
     * shutdown 时要确认它还是"我"再摘，避免把后来创建的 ReaderSpeech 的
     * 注册给抹掉（同一个字段是单槽位的）。
     */
    private val playerStartedHandler: () -> Unit = {
        main.post { if (speaking) halt() }
    }

    init {
        engine = TextToSpeech(context.applicationContext) { code ->
            main.post { onEngineInit(code) }
        }
        // 播放器开口出声 → 朗读让路。
        // 回调可能在播放线程上触发，所以照样 post 回主线程再改快照状态。
        AudioArbiter.onPlayerStarted = playerStartedHandler
    }

    /* ───────────────── 装载 ───────────────── */

    /**
     * 装载一篇文档的句子表。
     *
     * 只在内容真的变了时才重置 —— 每次重组都调用它，若不加判等，
     * 用户点了朗读后任何一次重组都会把播放位置清掉。
     */
    fun load(texts: List<String>) {
        if (units == texts) return
        halt()
        units = texts
        unitCount = texts.size
        current = -1
        if (texts.isNotEmpty() && message != null && status == Status.Ready) message = null
    }

    /* ───────────────── 控制 ───────────────── */

    /**
     * 播放 / 停止。
     *
     * [fallbackStart]：还没有朗读位置时从哪一句开始（调用方给"当前页第一句"）。
     */
    fun toggle(fallbackStart: Int) {
        if (speaking) {
            halt()
            return
        }
        // 先判状态再判句数：引擎不可用时无论装载了多少句都得解释原因。
        // 反过来先 return 的话，用户点一个灰按钮什么都不会发生。
        if (status == Status.Unavailable) {
            message = message ?: "这台手机上找不到可用的语音引擎，朗读不可用。"
            return
        }
        if (unitCount == 0) return
        when (status) {
            Status.Ready -> startAt(if (current >= 0) current else fallbackStart)
            Status.Loading -> pendingStart = true
            Status.Unavailable -> message = "这台手机上找不到可用的语音引擎，朗读不可用。"
        }
    }

    /**
     * 作废"上次读到哪一句"。
     *
     * 用户滚到别处去了，再点朗读就该从眼前这一页开头读，
     * 而不是接着之前停下的那句。clearResume 之后 [toggle] 会改用
     * 调用方给的 fallbackStart。只在没说话时调用，不会打断正在进行的朗读。
     */
    fun clearResume() {
        if (!speaking) current = -1
    }

    fun startAt(index: Int) {
        val e = engine ?: return
        if (status != Status.Ready || units.isEmpty()) return
        val from = index.coerceIn(0, units.lastIndex)
        halted = false
        pendingStart = false
        message = null
        speaking = true
        // 张口之前先让别的音源让路。
        AudioArbiter.readerStarted()
        speakUnit(from, e)
    }

    /** 停止朗读；保留 [current]，下次续读从这一句重新开始。 */
    fun halt() {
        halted = true
        pendingStart = false
        speaking = false
        runCatching { engine?.stop() }
    }

    fun shutdown() {
        halted = true
        speaking = false
        units = emptyList()
        unitCount = 0
        current = -1
        // 只摘掉自己注册的那个回调，别把后来者的覆盖掉。
        if (AudioArbiter.onPlayerStarted === playerStartedHandler) {
            AudioArbiter.onPlayerStarted = null
        }
        val e = engine
        engine = null
        runCatching {
            e?.stop()
            e?.shutdown()
        }
    }

    /* ───────────────── 引擎 ───────────────── */

    private fun onEngineInit(code: Int) {
        val e = engine ?: return
        if (code != TextToSpeech.SUCCESS) {
            status = Status.Unavailable
            message = "这台手机上找不到可用的语音引擎，朗读不可用。"
            return
        }

        // 中文优先。setLanguage 返回的是"能不能读这个语言"，不是"有没有装"。
        val result = runCatching { e.setLanguage(Locale.SIMPLIFIED_CHINESE) }.getOrDefault(-1)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            status = Status.Unavailable
            message = "系统语音引擎没有装中文语音包，读不了这份文档。"
            return
        }

        engine?.setSpeechRate(1.0f)
        engine?.setPitch(1.0f)
        e.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) {
                main.post { onUtteranceDone(utteranceId) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                main.post { onUtteranceError() }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                main.post { onUtteranceError() }
            }
        })

        status = Status.Ready
        message = null
        if (pendingStart) {
            pendingStart = false
            startAt(current.coerceAtLeast(0))
        }
    }

    private fun speakUnit(index: Int, e: TextToSpeech) {
        if (index !in units.indices) {
            finishReading()
            return
        }
        current = index
        val id = UTTERANCE_PREFIX + index
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, id)
        }
        // QUEUE_FLUSH：任何时刻队列里只该有一句，绝不排队堆积。
        e.speak(units[index], TextToSpeech.QUEUE_FLUSH, params, id)
    }

    private fun onUtteranceDone(utteranceId: String?) {
        if (halted || !speaking) return
        val id = utteranceId ?: run { finishReading(); return }
        val index = id.removePrefix(UTTERANCE_PREFIX).toIntOrNull()
        if (index == null) {
            finishReading()
            return
        }
        val next = index + 1
        val e = engine
        if (next > units.lastIndex || e == null) {
            finishReading()
        } else {
            speakUnit(next, e)
        }
    }

    private fun onUtteranceError() {
        if (halted) return
        speaking = false
        halted = true
        // 不清 current：停在出错那句上，用户再点一次会从这句重来。
        message = "朗读中断了，再点一次可以接着读。"
    }

    private fun finishReading() {
        speaking = false
        // 读完就没有"当前句"了；下次播放从调用方给的页首开始。
        current = -1
    }

    private companion object {
        const val UTTERANCE_PREFIX = "resume-say-"
    }
}
