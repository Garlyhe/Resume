package com.yourname.resume

import android.app.Application
import android.util.Log
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import com.yourname.resume.data.db.ResumeDatabase
import com.yourname.resume.data.repo.LibraryRepository
import com.yourname.resume.data.repo.ProgressRepository
import com.yourname.resume.playback.PlayerController
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 手写 DI 容器。
 *
 * 不用 Hilt 是为了砍掉 KSP/注解处理器的编译开销 ——
 * 这个 App 的依赖图浅，手写反而更清楚、构建更快。
 */
class ResumeApp : Application() {

    lateinit var db: ResumeDatabase
        private set
    lateinit var libraryRepo: LibraryRepository
        private set
    lateinit var progressRepo: ProgressRepository
        private set
    lateinit var playerController: PlayerController
        private set

    /**
     * 应用级协程作用域。
     *
     * 装了 CoroutineExceptionHandler 是必须的：这个 scope 跑在
     * Dispatchers.Main.immediate 上，任何一次没人接住的协程异常都会
     * 直接抛到主线程的默认处理器，表现就是"点一下就闪退"。
     * SupervisorJob 只保证兄弟协程不被连带取消，它**不**负责接住异常 ——
     * 没有 handler 时异常照样往上抛。这里接住并落盘。
     */
    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { ctx, e ->
            Log.e(TAG, "uncaught coroutine exception in ${ctx[CoroutineName]?.name ?: "appScope"}", e)
            logToCrashFile(e)
        }
    )

    /** MediaSession 由服务创建后回挂到这里，UI 和通知栏共用同一个 Player */
    @Volatile
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        installCrashLogger()

        db = ResumeDatabase.get(this)
        libraryRepo = LibraryRepository(this, db)
        progressRepo = ProgressRepository(db)
        playerController = PlayerController(this, appScope, libraryRepo, progressRepo)

        // 服务可能比 Activity 先起来；如果已经有会话就直接挂上
        session?.let { playerController.bind(it) }
    }

    fun attachSession(mediaSession: MediaSession) {
        session = mediaSession
        playerController.bind(mediaSession)
    }

    /**
     * 持有 UI 侧的 MediaController 只是为了把服务"钉"活 —— 应用退到后台时
     * MediaSession 依然有活跃连接，不会被系统回收。
     * 真正的播放控制走 PlayerController（同进程内直接操作 Player，延迟最低）。
     */
    private var uiController: MediaController? = null

    fun attachController(controller: MediaController) {
        uiController = controller
    }

    fun detachSession() {
        session = null
        playerController.unbind()
    }

    /**
     * 把未捕获异常落盘到外部私有目录，用户下次闪退后能把文件发回来。
     * 之所以写在 Application 里：Application.onCreate 早于任何界面，
     * 能覆盖住启动阶段和服务启动阶段的崩溃。
     * 外部私有目录免权限、adb/文件管理器都读得到。
     */
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val dir = getExternalFilesDir(null) ?: filesDir
                val file = java.io.File(dir, "crash-last.txt")
                val text = buildString {
                    appendLine("time: ${java.util.Date()}")
                    appendLine("thread: ${thread.name}")
                    appendLine("version: ${packageManager.getPackageInfo(packageName, 0).versionName}")
                    appendLine()
                    appendLine(android.util.Log.getStackTraceString(throwable))
                }
                file.writeText(text)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    /**
     * 协程侧兜底落盘。
     *
     * 和 installCrashLogger 分开是因为这里**不是**崩溃 —— 用一个
     * CoroutineExceptionHandler 接住之后进程还活着，只是某条后台任务挂了。
     * 单独留一份 crash-coroutine.txt 便于区分"真闪退"和"内部小故障"。
     */
    private fun logToCrashFile(throwable: Throwable) {
        runCatching {
            val dir = getExternalFilesDir(null) ?: filesDir
            val file = java.io.File(dir, "crash-coroutine.txt")
            val text = buildString {
                appendLine("time: ${java.util.Date()}")
                appendLine("version: ${packageManager.getPackageInfo(packageName, 0).versionName}")
                appendLine()
                appendLine(android.util.Log.getStackTraceString(throwable))
            }
            file.writeText(text)
        }
    }

    companion object {
        private const val TAG = "ResumeApp"

        @Volatile
        lateinit var instance: ResumeApp
            private set
    }
}
