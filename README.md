# Resume

**一个纯本地的 Android 音视频播放器 —— 打开即接着上次的位置播。**

按文件名自然序号排队，播放即写进度，退出、断网、杀进程、重启手机都不丢。
外加 Word / PDF 只读阅读与阅读位置记忆。无网络权限，不联云，数据全在本机。

![首页](screenshots/preview.png)

> **下载**：[Resume v1.0 APK](https://github.com/Garlyhe/Resume/releases/tag/v1.0) · 约 14.2 MB · minSdk 26（Android 8.0+）

---

## 它解决什么问题

手机上存了几十集课程录音、几讲音频、几个配套文档，用普通播放器每次都要
**重新找到文件、重新拖到上次的位置**。Resume 的整个设计只围绕一件事：

> 你上次听到哪，这次点开就从哪继续，一句话都不用多说。

---

## 功能

### 播放

- **断点续播**：播放中节流写盘（位置变化超过 1 秒才写、最多每 2 秒一次；暂停、切条、切歌、退出时立即强制落盘）。拔耳机自动暂停走的是同一条暂停路径。退到后台 / 划掉任务 / 重启手机后仍从原位继续
- **按序号排队**：`01 - 第一章` → `02 - 第二章` → …，自然排序（`2` 在 `10` 前面），不是字典序
- **一个文件夹就是一套书单**：选中一个本地文件夹（SAF 授权，不需要整机媒体库权限），递归扫出里面的音频、视频、Word、PDF（最多 12 层），全部进这同一个列表；子目录里的文件按相对路径 + 文件名自然排序。「移除文件夹」只把它移出书单，手机里的原始文件不动
- **自动连播**：一条结束自动下一条，队列结束停住
- **后台播放**：Media3 `MediaSessionService`，通知栏 / 锁屏 / 蓝牙耳机按键可控
- **播放选项**：播放页右上角三点打开底部面板，倍速 0.5×–2.0×、循环（关 / 单曲 / 队列）、睡眠定时（15 / 30 / 60 分钟）、音效（均衡器四档预设 + 增益）都在这里，播放队列也从这里进

### 视频

- **横屏全屏**：点顶栏全屏按钮切横屏，退出全屏回竖屏
- **控制台不压画面**：画面独占上方区域，播放键、进度条、时间沉到画面下方的独立一块，两者永不重叠
- **手势**：左侧上下滑调亮度（只改当前窗口，退出播放页即复原，不动系统亮度）、右侧上下滑调播放器音量、横向滑快进快退（拖动时只动进度预览，松手才真正 seek）、双击暂停 / 继续、单击收放控件

### 阅读

- **Word（`.docx`）与 PDF 只读阅读**，不需要先播放音频就能直接打开
- **A 方案排版**：大页码水印、`CHAPTER` kicker、巨字标题 + 青柠下划线强调、首字下沉、pull quote、note 条、目录块、页脚进度条 + 上一页 / 页码 / 下一页
- **正文竖向连续滚动**，页码由真实排版测量得出，随窗口宽高与字号变化
- **位置记忆**：按文档 `uri` 记住页码与阅读位置（存的是已读占比锚点），重开回到原处；转屏、改字号也不会跳回第一页
- **朗读**：顶栏朗读按钮调用系统 TTS，从屏幕顶端那一句开始读；引擎缺失或没装中文语音包时给一条提示条，而不是静默失败
- **顶栏三点菜单**：分享、跳到指定页、用其他应用打开（PDF 不出最后一项）

### 三路音源互斥

音频播放、视频声音、文档朗读是三路独立音源。系统的音频焦点管不住它们（系统 TTS 通常不申请焦点，
Media3 申请到的焦点也不会通知到 TTS），所以 `playback/AudioArbiter.kt` 自己做一个极小的仲裁点：
朗读开始 → 播放器暂停；播放器出声 → 朗读停口。不会两个声音叠在一起。

### 界面

- 首页只有**一个混合列表**：音频、视频、Word、PDF 混在一起排队，不按类型分区
- 首页结构：标题「接着听」+ 右上角三点设置菜单（重新扫描 / 换文件夹 / 移除文件夹）+ 一张续播大卡（音视频续播与 Word/PDF 续读二选一）+ 卡片列表 + 底部迷你播放条
- 排序三档：序号 / 名称 / 最近
- 纯暗色主题；窗口宽度 ≥ 840dp（平板）走双栏（左栏标题 + 续播卡 + 排序，右栏卡片流），否则单栏
- 预测式返回：逐层退场，不是一步弹回桌面

---

## 技术栈

| 项 | 选择 | 原因 |
|---|---|---|
| 语言 | Kotlin 2.0.21 | Android 事实标准 |
| UI | Jetpack Compose + Material3 | 现代安卓交互范式 |
| 播放内核 | AndroidX Media3 ExoPlayer 1.5.1 | 官方维护，音视频统一管线 |
| 后台播放 | Media3 `MediaSessionService` | 通知栏 / 锁屏 / 蓝牙按键系统级控制 |
| 存储 | Room 2.6.1 | 文件夹、媒体项、播放进度持久化 |
| 扫描 | SAF（`DocumentsContract` 递归） | 只读用户选中的目录树，不依赖整机媒体库索引 |
| 封面 | Compose 自绘渐变 | 无外部图片依赖，按标题哈希取色 + 首字 |
| 架构 | MVVM + StateFlow + 手写 DI | 轻量，不引 Hilt、不加 KSP 负担 |

- `minSdk 26` / `targetSdk 36` / `compileSdk 36`
- **无任何网络权限** —— 应用清单里没有 `INTERNET`
- 清单声明的权限只有：媒体读取（`READ_MEDIA_AUDIO` / `READ_MEDIA_VIDEO` / 旧系统的 `READ_EXTERNAL_STORAGE`）、通知、前台服务与媒体播放类型、唤醒锁、音频设置
- 单元测试 37 个：`./gradlew :app:testDebugUnitTest`

---

## 模块

```
app/src/main/java/com/yourname/resume/
 ├─ ResumeApp.kt                Application + 手写 DI 容器
 ├─ MainActivity.kt             单 Activity 承载：导航、返回分层、迷你播放条
 ├─ data/
 │   ├─ db/                     Room：Dao、ResumeDatabase
 │   ├─ model/                  Folder / MediaItem / Progress 实体 + ContentKind 类型表
 │   ├─ scanner/                SafScanner 目录递归 + NaturalOrder 自然排序
 │   ├─ repo/                   LibraryRepository 列表真相源、ProgressRepository 进度读写
 │   └─ reader/                 DocumentText 文本抽取、SpeechSplitter 朗读切句
 ├─ playback/
 │   ├─ PlaybackService.kt      MediaSessionService
 │   ├─ PlayerController.kt     播放命令与状态的中转
 │   ├─ PlayerUiState.kt        UI 状态模型 + 位置恢复策略
 │   ├─ ProgressWriter.kt       节流写盘 + 单并发串行提交
 │   ├─ AudioEffects.kt         均衡器 / 增益
 │   └─ AudioArbiter.kt         音频 / 视频 / 朗读三路互斥
 └─ ui/
     ├─ theme/                  色彩、字体、形状、动效、窗口断点
     ├─ components/             通用卡片、按钮、空态、渐变封面、波形
     ├─ home/                   HomeScreen + HomeViewModel：接着听 / 续播卡 / 列表
     ├─ player/                 PlayerScreen 全屏与手势、PlayerOptionsSheet 播放选项、VideoSurface
     └─ reader/                 DocumentScreen 排版分页、ReaderSpeech 朗读
```

---

## 构建

```bash
# 需要 JDK 21 + Android SDK Platform 36 + Build-Tools 35.0.1
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew :app:assembleRelease      # 正式包
./gradlew :app:testDebugUnitTest    # 单元测试（37 个）
```

完整说明见 [BUILD.md](BUILD.md)。

> `keystore/` 与 `local.properties` 不入库。没有 keystore 时仍能构建出未签名 APK。

---

## 已知限制

- 只读文档，不能编辑、不能批注
- 只解析 `.docx`（以及纯文本 `.txt` / `.md` / `.rtf`）。列表里的 `.doc` / `.odt` 会提示读不了，可以从顶栏菜单交给系统里能打开它的应用
- 只支持带文本层的 PDF；扫描件 PDF 没有 OCR，读出来是空白页，朗读按钮也不显示
- 面向手机与平板，没做桌面端

---

## License

个人项目，未附 License 文件。如需复用请开 Issue。
