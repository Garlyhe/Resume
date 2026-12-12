package com.yourname.resume

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * 启动路径冒烟测试 —— Application 与 Room 建库的直接守卫。
 *
 * APK 里若缺少 Room 的 KSP 生成物，`ResumeApp.onCreate()` 第一行
 * `ResumeDatabase.get(this)` 会抛 RuntimeException: cannot find implementation for ...
 * 而 Application.onCreate 早于任何界面，用户只看到图标闪一下就没了。
 * 这个测试在 JVM 上真实执行 Application.onCreate + Room 建库（Robolectric 运行
 * 真实 Android 框架与真实 SQLite），能在构建阶段抓出同类问题，无需装机。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class AppStartupTest {

    @Test
    fun applicationCreatesWithoutCrash() {
        // 触发真实的 Application.onCreate()，内部会建 Room 数据库、仓库、控制器
        val app = ApplicationProvider.getApplicationContext<Application>() as ResumeApp

        // 能走到这里说明 Room 的 ResumeDatabase_Impl 存在且能实例化
        assertNotNull("db 未初始化，Room 实现缺失？", app.db)

        // DAO 也要能拿到 —— 顺序错误的 schema 会在这一步暴露
        assertNotNull(app.db.folderDao())
        assertNotNull(app.db.mediaItemDao())
        assertNotNull(app.db.progressDao())

        assertNotNull(app.libraryRepo)
        assertNotNull(app.progressRepo)
        assertNotNull(app.playerController)
    }

    @Test
    fun databaseIsActuallyQueryable() {
        val app = ApplicationProvider.getApplicationContext<Application>() as ResumeApp

        // 真正发一条 SQL，验证表结构建对了（比只 new DAO 更严格）
        val supportDb = app.db.openHelper.readableDatabase
        supportDb.query("SELECT COUNT(*) FROM media_items").use { cursor ->
            assertTrue("media_items 查询失败", cursor.moveToFirst())
            assertTrue("表应存在（可能为空）", cursor.getInt(0) >= 0)
        }
        supportDb.query("SELECT COUNT(*) FROM progress").use { cursor ->
            assertTrue("progress 查询失败", cursor.moveToFirst())
        }
        supportDb.query("SELECT COUNT(*) FROM folders").use { cursor ->
            assertTrue("folders 查询失败", cursor.moveToFirst())
        }
    }
}
