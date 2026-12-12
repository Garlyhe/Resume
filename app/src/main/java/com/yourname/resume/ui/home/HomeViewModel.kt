package com.yourname.resume.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yourname.resume.ResumeApp
import com.yourname.resume.data.model.ContentKind
import com.yourname.resume.data.model.FolderEntity
import com.yourname.resume.data.model.MediaItemEntity
import com.yourname.resume.data.model.ProgressEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 列表排序维度 —— 药丸 Chips 切换。 */
enum class SortMode(val label: String) {
    ORDER("序号"),
    NAME("名称"),
    RECENT("最近"),
}

/**
 * 首页状态。
 *
 * 只有一份混合列表：音频、视频、Word、PDF 全在里面。
 * 分类信息保留在单条 [MediaItemEntity] 上，用于决定点开之后进播放器还是阅读器。
 */
data class HomeUiState(
    val folder: FolderEntity? = null,
    val items: List<MediaItemEntity> = emptyList(),
    val progress: Map<String, ProgressEntity> = emptyMap(),
    val sortMode: SortMode = SortMode.ORDER,
    val isScanning: Boolean = false,
    val scanMessage: String? = null,
    val hasFolders: Boolean = false,
) {
    /** 队列里能播放的项（音视频）。文档不参与播放。 */
    val playableItems: List<MediaItemEntity>
        get() = items.filter { !it.contentKind.readOnly }

    /** 四个类型的条数统计，给顶部摘要和列表角标用。 */
    val kindCounts: Map<ContentKind, Int>
        get() = items.groupingBy { it.contentKind }.eachCount()

    /**
     * 队列内序号映射：先按当前排序得到播放序，再给每一项算它在**播放队列**
     * 里的位置。文档不占队位，否则第 3 首音频会因为前面有 2 个 PDF 显示成 05。
     */
    val queueIndexByUri: Map<String, Int>
        get() = playableItems.mapIndexed { i, item -> item.uri to i }.toMap()
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val app: ResumeApp) : ViewModel() {

    private val libraryRepo = app.libraryRepo
    private val progressRepo = app.progressRepo

    private val sortMode = MutableStateFlow(SortMode.ORDER)
    private val scanning = MutableStateFlow(false)
    private val scanMessage = MutableStateFlow<String?>(null)

    /**
     * 当前选中的目录 id。
     *
     * 用 0 表示「还没选过」，此时自动落到最近扫描的那个目录 ——
     * 用户只有一个常用目录，每次都让他手动选一次是多余的操作。
     */
    private val activeFolderId = MutableStateFlow(0L)

    private val foldersFlow = libraryRepo.observeFolders()

    private val activeFolderFlow = combine(foldersFlow, activeFolderId) { folders, wanted ->
        folders.firstOrNull { it.id == wanted } ?: folders.firstOrNull()
    }

    private val itemsFlow = activeFolderFlow.flatMapLatest { folder ->
        if (folder == null) flowOf(emptyList()) else libraryRepo.observeItems(folder.id)
    }

    private val progressFlow = progressRepo.observeAll()
        .map { list -> list.associateBy { it.mediaUri } }

    /*
     * combine 的参数超过 5 个会退化成 vararg 重载，lambda 参数全塌成 Any?，
     * 类型推断失效。先归约成具体类型，再和剩下的 flow 合并，保住类型安全。
     */
    private data class Core(
        val folder: FolderEntity?,
        val items: List<MediaItemEntity>,
        val progress: Map<String, ProgressEntity>,
    )

    private val coreFlow = combine(activeFolderFlow, itemsFlow, progressFlow) { folder, items, progress ->
        Core(folder, items, progress)
    }

    /**
     * 注意：scanning 与 scanMessage 必须是 combine 的输入，不能在 lambda 里读 .value。
     * 若只读 .value，提示条由「已导入 16 个文件」变成 null 时 state 不会重新发射，
     * 界面就会永远停在旧值。
     */
    val state: StateFlow<HomeUiState> =
        combine(
            coreFlow,
            sortMode,
            activeFolderId,
            scanning,
            scanMessage,
        ) { core, sort, _, isScan, message ->
            HomeUiState(
                folder = core.folder,
                items = sortItems(core.items, core.progress, sort),
                progress = core.progress,
                sortMode = sort,
                isScanning = isScan,
                scanMessage = message,
                hasFolders = core.folder != null,
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            HomeUiState(),
        )

    private fun sortItems(
        items: List<MediaItemEntity>,
        progress: Map<String, ProgressEntity>,
        sort: SortMode,
    ): List<MediaItemEntity> = when (sort) {
        SortMode.ORDER -> items.sortedBy { it.orderIndex }
        SortMode.NAME -> items.sortedWith(
            compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName }
        )
        SortMode.RECENT -> items.sortedByDescending { progress[it.uri]?.updatedAt ?: 0L }
    }

    fun setSort(mode: SortMode) {
        sortMode.value = mode
    }

    fun clearScanMessage() {
        scanMessage.value = null
    }

    /**
     * 把一条提示挂上去，若干秒后自动收起。
     *
     * 终态提示（成功/失败）必须自带倒计时，否则会一直吊在首页底部，
     * 让人以为还在扫描。只有「正在扫描…」这种过程态才用裸赋值，由扫描结束覆盖。
     */
    private fun flashMessage(text: String, millis: Long = 2_800L) {
        scanMessage.value = text
        flashJob?.cancel()
        flashJob = viewModelScope.launch {
            kotlinx.coroutines.delay(millis)
            scanMessage.value = null
        }
    }

    private var flashJob: kotlinx.coroutines.Job? = null

    /**
     * 播放启动失败时把异常翻译成一句人话。
     *
     * 用户在首页点一行音频，背后是跨进程 MediaSession、解码器初始化、
     * SAF 授权复查三件事。任何一步失败都不该让 App 退出 —— 这里只负责
     * 把它变成底部一条可读提示，同时把原始堆栈交给 Log 和崩溃文件。
     */
    fun reportPlaybackFailure(error: Throwable) {
        val raw = error.message.orEmpty()
        flashMessage(
            when {
                raw.contains("Permission", ignoreCase = true) ->
                    "读不到这个文件：文件夹授权可能已失效，请重新选择文件夹"
                raw.contains("decoder", ignoreCase = true) ||
                    raw.contains("Decoder", ignoreCase = true) ->
                    "这台设备解不了这个格式"
                raw.contains("FileNotFound", ignoreCase = true) ||
                    raw.contains("does not exist", ignoreCase = true) ->
                    "文件已经不在了，重新扫描一下试试"
                raw.isBlank() -> "播放没能启动，可以再点一次"
                else -> "播放没能启动：$raw"
            },
            millis = 4_000L,
        )
    }

    fun selectFolder(id: Long) {
        activeFolderId.value = id
    }

    /** 用户从系统文件选择器挑了一个文件夹之后调用。 */
    fun importFolder(treeUri: String) {
        viewModelScope.launch {
            scanning.value = true
            scanMessage.value = "正在扫描…"
            runCatching { libraryRepo.importFolder(android.net.Uri.parse(treeUri)) }
                .onSuccess { (folderId, count) ->
                    activeFolderId.value = folderId
                    flashMessage(
                        if (count == 0) {
                            "这个文件夹里没有找到可识别的文件"
                        } else {
                            "已导入 $count 个文件"
                        },
                    )
                }
                .onFailure { e ->
                    flashMessage("导入失败：${e.message ?: "未知错误"}", millis = 4_000L)
                }
            scanning.value = false
        }
    }

    fun rescan() {
        val folder = state.value.folder ?: return
        viewModelScope.launch {
            scanning.value = true
            scanMessage.value = "正在重新扫描…"
            runCatching { libraryRepo.rescan(folder.id) }
                .onSuccess { n -> flashMessage("已刷新 $n 个文件") }
                .onFailure { e -> flashMessage("刷新失败：${e.message}", millis = 4_000L) }
            scanning.value = false
        }
    }

    fun removeFolder(folder: FolderEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            libraryRepo.removeFolder(folder.id)
            if (activeFolderId.value == folder.id) activeFolderId.value = 0L
        }
    }
}
