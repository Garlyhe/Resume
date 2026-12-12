# 构建与安装

标准 Gradle 工程，只有一个 `:app` 模块，由 Android Gradle Plugin 直接产出 APK。

## 前置

| 需要 | 说明 |
|---|---|
| JDK 21 | `JAVA_HOME` 指向 JDK 21（编译目标 Java 17，JDK 21 可正常产出） |
| Android SDK | Platform 36 + Build-Tools 35.0.1 |
| 网络 | 首次构建要拉依赖；`settings.gradle.kts` 已把阿里云镜像排在最前 |

SDK 路径写在 `local.properties` 的 `sdk.dir`。该文件不入库（每台机器路径不同），需要自己创建：

```properties
sdk.dir=/path/to/Android/Sdk
```

## 一键构建

```bash
./gradlew :app:assembleRelease      # 正式包
./gradlew :app:assembleDebug        # 调试包
./gradlew :app:testDebugUnitTest    # 单元测试（37 个）
./gradlew :app:lintDebug            # 代码检查
```

Windows 上用 `gradlew.bat`。

单元测试共 37 个用例，全部跑在 JVM 上（Robolectric + Compose 渲染测试）：

| 测试类 | 用例数 | 覆盖内容 |
|---|---|---|
| `AppStartupTest` | 2 | Application 启动不崩、Room 库能真正建起来并查询 |
| `CoreLogicTest` | 18 | 自然排序 11 个、续播起点判定 7 个 |
| `MainActivityStartupTest` | 1 | Activity 走到 RESUMED 且不闪退 |
| `PlaybackRenderTest` | 16 | 首页列表、播放页（音频/视频/边界时长/缓冲/错误）、播放选项面板的真实组合与点击 |

## 产物位置

| 包 | 路径 |
|---|---|
| Debug | `app/build/outputs/apk/debug/app-debug.apk` |
| Release | `app/build/outputs/apk/release/app-release.apk` |

`app/build.gradle.kts` 里当前是 `versionCode = 1` / `versionName = "1.0"`。
以后要覆盖安装到同一台设备，`versionCode` 必须大于设备上已装的那个。

## 装到手机

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

没有 adb 环境时，直接把 APK 拷进手机，用文件管理器点开安装
（需要在系统里允许「安装未知来源应用」）。

> 如果设备上已有一个签名不同的包，安装会报 `INSTALL_FAILED_UPDATE_INCOMPATIBLE`，
> 需要先卸载它再装。卸载会连同本地数据库一起清掉，已保存的播放与阅读进度会丢失。

## 签名

`keystore/resume.jks` **不入库**。本地没有这个文件时，`app/build.gradle.kts`
会自动跳过 release 签名，仍然能构建出未签名的 APK，只是不能直接安装。

要打可安装的正式包，把 keystore 放到 `keystore/resume.jks`，并在
`app/build.gradle.kts` 的 `signingConfigs` 里对齐口令与别名。

```bash
apksigner verify --verbose app/build/outputs/apk/release/app-release.apk
```

## 工具链版本

| 组件 | 版本 |
|---|---|
| JDK | 21 |
| Gradle | 8.11.1（见 `gradle/wrapper/`） |
| AGP | 8.7.3 |
| Kotlin | 2.0.21 |
| KSP | 2.0.21-1.0.28 |
| Android SDK Platform | 36 |
| Build-Tools | 35.0.1 |
| minSdk / targetSdk | 26 / 36 |

## 常见问题

**构建卡在 `Unresolved reference`**

先跑 `./gradlew :app:clean` 再重新构建。Room 的实体改动没被 KSP 重新生成时，也会报这类错。

**`SDK location not found`**

检查 `local.properties` 里的 `sdk.dir` 是否指向真实 SDK 路径。

**提示 `compileSdk 36` 不受支持**

升级 Android Studio / AGP，或安装对应版本的 Platform 36。`gradle.properties`
里已有 `android.suppressUnsupportedCompileSdk=36`，在旧工具链上只影响警告。

**Robolectric 测试报 `IllegalStateException` 找不到 android-all**

Robolectric 默认把运行时 jar 下载到 `~/.m2`，受限环境下会失败。
`app/build.gradle.kts` 已把依赖目录指到 `tools/robolectric-cache` 并改走阿里云镜像，
如果该目录不可写，改成任意可写路径即可。

**测试在无图形环境下失败**

Compose 渲染测试依赖 Robolectric 的软件渲染。若机器缺少字体或无法申请离屏缓冲，
可以先单独跑 `./gradlew :app:testDebugUnitTest --tests "*CoreLogicTest"` 确认逻辑部分。
