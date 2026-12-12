package com.yourname.resume

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yourname.resume.data.model.FolderEntity
import com.yourname.resume.data.model.MediaItemEntity
import com.yourname.resume.data.model.ProgressEntity
import com.yourname.resume.playback.PlayerUiState
import com.yourname.resume.ui.home.HomeScreen
import com.yourname.resume.ui.home.HomeUiState
import com.yourname.resume.ui.player.PlayerOptionsSheet
import com.yourname.resume.ui.player.PlayerScreen
import com.yourname.resume.ui.theme.ResumeTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 播放相关界面的渲染测试。
 *
 * 用 Robolectric + Compose 在 JVM 上把界面真正组合出来并点击，抓那些
 * 只在界面上屏时才会暴露的异常（缺失资源、非法尺寸、空指针）——
 * 这类异常在设备上的表现就是点一下立刻闪退。
 *
 * 覆盖两段路径：
 *   1. 首页列表点一行 → 应当回调 onPlayItem（MainActivity 在这里调 playQueue 并切到播放页）
 *   2. 播放页用真实 PlayerUiState 组合，点各个按钮 —— 尤其是 durationMs = 0
 *      这种"本地文件时长还没解析出来"的边界态
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-mdpi")
class PlaybackRenderTest {

    @get:Rule
    val composeRule = createComposeRule()

    /* ───────────────────────── 测试数据 ───────────────────────── */

    private fun items(): List<MediaItemEntity> = listOf(
        MediaItemEntity(
            id = 1,
            folderId = 1,
            uri = "content://test/1.mp3",
            displayName = "01 - 第一章 出发.mp3",
            durationMs = 2_900_000,
            orderIndex = 0,
            isVideo = false,
            kind = "audio",
        ),
        MediaItemEntity(
            id = 2,
            folderId = 1,
            uri = "content://test/2.mp4",
            displayName = "02 - 第二章 演示.mp4",
            durationMs = 1_800_000,
            orderIndex = 1,
            isVideo = true,
            kind = "video",
        ),
        MediaItemEntity(
            id = 3,
            folderId = 1,
            uri = "content://test/3.mp3",
            displayName = "03 - 第三章 收尾.mp3",
            durationMs = 900_000,
            orderIndex = 2,
            isVideo = false,
            kind = "audio",
        ),
        MediaItemEntity(
            id = 4,
            folderId = 1,
            uri = "content://test/4.mp3",
            displayName = "04 - 附录.mp3",
            durationMs = 300_000,
            orderIndex = 3,
            isVideo = false,
            kind = "audio",
        ),
    )

    private fun folder(): FolderEntity = FolderEntity(
        id = 1,
        pathKey = "content://tree/x",
        displayName = "我的音频",
        itemCount = 4,
        isSaf = true,
    )

    private fun progress(): ProgressEntity = ProgressEntity(
        mediaUri = "content://test/1.mp3",
        positionMs = 754_000,
        durationMs = 2_900_000,
        completed = false,
    )

    private fun homeState(): HomeUiState = HomeUiState(
        folder = folder(),
        items = items(),
        progress = mapOf("content://test/1.mp3" to progress()),
        hasFolders = true,
    )

    private fun fullPlayerState(isVideo: Boolean = false, durationMs: Long = 2_900_000) =
        PlayerUiState(
            currentItem = items().first().copy(isVideo = isVideo),
            isPlaying = true,
            positionMs = 754_000,
            durationMs = durationMs,
            queueIndex = 0,
            queueSize = 4,
            hasNext = true,
            hasPrev = false,
            queueTitle = "我的音频",
            isVideo = isVideo,
        )

    /* ───────────────────────── a) 首页 ───────────────────────── */

    @Test
    fun homeScreenRendersWithRealItems() {
        composeRule.setContent {
            ResumeTheme { HomeScreen(state = homeState(), player = PlayerUiState(), onImportFolder = {}, onRescan = {}, onSortChange = {}, onPlayItem = { _, _ -> }, onOpenPlayer = {}, onOpenDocument = {}, onRemoveFolder = {}) }
        }
        composeRule.waitForIdle()

        // 第一行标题真的上屏了
        assertTrue(
            "首页没有渲染出第一行标题",
            composeRule.onAllNodesWithText("01 - 第一章 出发.mp3").fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun clickingFirstRowReportsCorrectIndex() {
        var playedIndex = -1
        var playedItem: MediaItemEntity? = null

        composeRule.setContent {
            ResumeTheme {
                HomeScreen(
                    state = homeState(),
                    player = PlayerUiState(),
                    onImportFolder = {},
                    onRescan = {},
                    onSortChange = {},
                    onPlayItem = { item, index ->
                        playedIndex = index
                        playedItem = item
                    },
                    onOpenPlayer = {},
                    onOpenDocument = {},
                    onRemoveFolder = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("01 - 第一章 出发.mp3").onFirst().performClick()
        composeRule.waitForIdle()

        assertEquals("onPlayItem 被调用的 index 不对", 0, playedIndex)
        assertNotNull("onPlayItem 没有把条目回调出来", playedItem)
        assertEquals("content://test/1.mp3", playedItem?.uri)
    }

    @Test
    fun clickingThirdRowReportsIndexTwo() {
        var playedIndex = -1
        composeRule.setContent {
            ResumeTheme {
                HomeScreen(
                    state = homeState(),
                    player = PlayerUiState(),
                    onImportFolder = {},
                    onRescan = {},
                    onSortChange = {},
                    onPlayItem = { _, index -> playedIndex = index },
                    onOpenPlayer = {},
                    onOpenDocument = {},
                    onRemoveFolder = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("03 - 第三章 收尾.mp3").onFirst().performClick()
        composeRule.waitForIdle()
        assertEquals(2, playedIndex)
    }

    /* ───────────────────────── b) 播放页 ───────────────────────── */

    private fun renderPlayer(
        state: PlayerUiState,
        onTogglePlay: () -> Unit = {},
        onNext: () -> Unit = {},
        onPrevious: () -> Unit = {},
        onOpenOptions: () -> Unit = {},
        onSeekTo: (Long) -> Unit = {},
        onBack: () -> Unit = {},
    ) {
        composeRule.setContent {
            ResumeTheme {
                PlayerScreen(
                    state = state,
                    onBack = onBack,
                    onTogglePlay = onTogglePlay,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeekTo = onSeekTo,
                    onSeekBy = {},
                    onSetVolume = {},
                    onSetBrightness = {},
                    onOpenOptions = onOpenOptions,
                    onToggleFullscreen = {},
                    // 视频时用空 Box 代替 PlayerView，避免把 media3-ui 的真 Surface 拉进来
                    videoContent = { Box(Modifier.fillMaxSize().background(Color.Black)) },
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun audioPlayerRenders() {
        renderPlayer(fullPlayerState(isVideo = false))
        // 音频态没有画面层，主播放键一定在（isPlaying = true 时是暂停图标）
        assertTrue(
            "播放页没有渲染出主播放键",
            composeRule.onAllNodesWithContentDescription("暂停").fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun videoPlayerRenders() {
        renderPlayer(fullPlayerState(isVideo = true))
    }

    @Test
    fun playerButtonsInvokeCallbacks() {
        var toggle = 0
        var next = 0
        var prev = 0
        var options = 0
        renderPlayer(
            fullPlayerState(),
            onTogglePlay = { toggle++ },
            onNext = { next++ },
            onPrevious = { prev++ },
            onOpenOptions = { options++ },
        )

        composeRule.onAllNodesWithContentDescription("暂停").onFirst().performClick()
        composeRule.onAllNodesWithContentDescription("下一集").onFirst().performClick()
        composeRule.onAllNodesWithContentDescription("上一集").onFirst().performClick()
        composeRule.onAllNodesWithContentDescription("更多").onFirst().performClick()
        composeRule.waitForIdle()

        assertEquals("主播放键没有回调", 1, toggle)
        assertEquals("下一集没有回调", 1, next)
        assertEquals("上一集没有回调", 1, prev)
        assertEquals("更多没有回调", 1, options)
    }

    /** 本地文件时长未知：ExoPlayer 还没解析出时长时 durationMs 就是 0。 */
    @Test
    fun playerWithZeroDurationRenders() {
        renderPlayer(fullPlayerState(durationMs = 0))
    }

    @Test
    fun playerWithZeroDurationAndPositionRenders() {
        renderPlayer(
            fullPlayerState(durationMs = 0).copy(positionMs = 754_000),
        )
    }

    /** 进度超过总时长（进度表里存的旧数据 + 文件被替换过）。 */
    @Test
    fun playerWithPositionBeyondDurationRenders() {
        renderPlayer(
            fullPlayerState(durationMs = 300_000).copy(positionMs = 754_000),
        )
    }

    /** 当前项为空：退场过程中会出现这一帧。 */
    @Test
    fun playerWithNullCurrentItemRenders() {
        renderPlayer(PlayerUiState())
    }

    @Test
    fun playerWhileBufferingRenders() {
        renderPlayer(fullPlayerState().copy(isBuffering = true, isPlaying = false))
    }

    @Test
    fun playerWithErrorRenders() {
        renderPlayer(fullPlayerState().copy(error = "播放失败：文件已被移走"))
    }

    /* ───────────────────────── c) 选项面板 ───────────────────────── */

    private fun renderOptions(dragOffset: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>) {
        composeRule.setContent {
            ResumeTheme {
                PlayerOptionsSheet(
                    visible = true,
                    dragOffset = dragOffset,
                    speed = 1f,
                    sleepTimerRemainingSec = null,
                    sleepTimerMinutes = 0,
                    audioPresetIndex = 0,
                    audioGainMb = 0,
                    repeatMode = 0,
                    onDismiss = {},
                    onSpeedChange = {},
                    onRepeatModeChange = {},
                    onSleepTimer = {},
                    onAudioPreset = {},
                    onAudioGain = {},
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun optionsSheetRendersAtRest() {
        renderOptions(Animatable(0f))
    }

    @Test
    fun optionsSheetRendersAtHalfDrag() {
        val drag = Animatable(0f)
        runBlocking { drag.snapTo(0.5f) }
        renderOptions(drag)
    }

    @Test
    fun optionsSheetDragTransitionDoesNotCrash() {
        val drag = Animatable(0f)
        renderOptions(drag)
        // 模拟手指往下拖到一半
        composeRule.runOnIdle {
            runBlocking { drag.snapTo(0.5f) }
        }
        composeRule.waitForIdle()
        // 再拖到底（完全滑出）
        composeRule.runOnIdle {
            runBlocking { drag.snapTo(1f) }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun optionsSheetSleepTimerActiveRenders() {
        composeRule.setContent {
            ResumeTheme {
                PlayerOptionsSheet(
                    visible = true,
                    dragOffset = Animatable(0f),
                    speed = 1.5f,
                    sleepTimerRemainingSec = 1234L,
                    sleepTimerMinutes = 15,
                    audioPresetIndex = 2,
                    audioGainMb = 800,
                    repeatMode = 2,
                    onDismiss = {},
                    onSpeedChange = {},
                    onRepeatModeChange = {},
                    onSleepTimer = {},
                    onAudioPreset = {},
                    onAudioGain = {},
                )
            }
        }
        composeRule.waitForIdle()
    }
}
