package com.yourname.resume

import android.app.Application
import android.content.ComponentName
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yourname.resume.playback.PlaybackService
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 首页 Activity 启动冒烟测试。
 *
 * AppStartupTest 只覆盖到 Application.onCreate（建库/仓库/控制器）。
 * 但用户实际看到的第一屏是 MainActivity 的 Compose 树 —— 主题、Palette、
 * 首页布局任何一处抛异常，表现同样是"点图标立刻闪退"。
 *
 * 这里用 Robolectric 真正走一遍 Activity 生命周期到 onResume，覆盖：
 * enableEdgeToEdge() → 权限请求 → MediaController 连接 → setContent 首次组合。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MainActivityStartupTest {

    @Before
    fun provideServiceBinding() {
        // Robolectric 默认在 bindService 时回调 onServiceConnected(name = null, binder)，
        // 而 media3 的 MediaControllerImplBase 会直接调用 name.getPackageName() → NPE。
        // 真机上系统永远传非空 ComponentName，所以这是纯粹的测试环境缺口。
        // 用 Robolectric 官方提供的方法补一个真实的 ComponentName 给它。
        val app = ApplicationProvider.getApplicationContext<Application>()
        val component = ComponentName(app, PlaybackService::class.java)
        shadowOf(app).setComponentNameAndServiceForBindService(component, null)
    }

    @Test
    fun activityReachesResumedWithoutCrash() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)

        // create → start → resume，等价于用户点开图标
        controller.setup()

        val activity = controller.get()
        assertNotNull("Activity 未创建", activity)
        assertNotNull("window 缺失", activity.window)

        // 跑空主线程队列，让 setContent 提交的组合与权限回调真正执行
        shadowOf(Looper.getMainLooper()).idle()

        // 能走到这里且没有抛出异常，说明 onCreate/onStart/onResume 整条链路是通的。
        // Activity.isFinishing 是公开 API；ShadowActivity 的同名属性是 protected。
        assert(!activity.isFinishing) { "Activity 启动后立刻 finish，说明生命周期里抛了异常" }

        // 必须显式销毁：HomeViewModel 的 stateIn(WhileSubscribed) 还挂着 Room 的
        // observeAll() Flow，Robolectric 换测试环境时数据库会被关掉，这条 Flow 继续
        // 跑就会抛「Explicit termination method 'SQLiteConnection.close' not called」
        // 并泄漏到下一个测试类（表现为 UncaughtExceptionsBeforeTest）。
        controller.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
    }
}
