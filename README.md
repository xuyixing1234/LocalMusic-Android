# 本地音乐（LocalMusic）

Android 11+ 的本地音乐播放器。纯本地运行，不联网，音乐文件只做 URI 引用，不复制不移动。

- Kotlin + Jetpack Compose（Material 3，全黑主题）+ Media3 / ExoPlayer
- 最低版本 Android 11（API 30），编译 SDK 36，包名 `com.localmusic.app`

## 编译

```bash
gradlew assembleDebug     # 产物 app/build/outputs/apk/debug/app-debug.apk
gradlew assembleRelease   # 未签名
```

也可以用 Android Studio 直接打开本目录。

## 需求对照

| 需求 | 实现 |
| --- | --- |
| 首页音乐页 + 底部导航（音乐 / 导入 / 喜欢） | `MainActivity.kt` |
| 顶部搜索栏、搜索符号 | `ui/HomeScreen.kt`（`HomeTopBar` / `SearchField`，搜索栏常驻） |
| 一行一首、一屏 9~10 首 | `ui/Components.kt`（`ROW_HEIGHT = 64.dp`，可按需改） |
| 左封面右歌名、圆角方形封面、无封面用默认封面 | `ui/Components.kt`（`CoverImage` + `DefaultCoverBrush`） |
| 歌名过长省略 | `SongRow` 里 `maxLines = 1` + `TextOverflow.Ellipsis` |
| 黑色背景 | `ui/Theme.kt`（`Bg = #000000`） |
| 进度条 / 倍速 / 播放暂停 / 音量 / 上一首 / 下一首 | `ui/PlayerScreen.kt` |
| 顺序播放 / 随机播放 / 循环播放 / 单曲循环 | `data/Models.kt`（`PlayMode`）+ `player/PlayerHub.kt`（`advance()` / `replay()`） |
| 喜欢功能 | `Repo.toggleFavorite` + 播放页爱心 + 长按列表 |
| 默认排序：拼音 → a-z → 短标题优先 → 末尾数字 | `util/Txt.kt`（`defaultComparator`） |
| 最近更新 / 歌曲时长 / 收听次数排序 | `util/Txt.kt`（`sortSongs`） |
| 检索：含搜索词中的字/数字/符号/字母，含字量多的靠前 | `util/Txt.kt`（`searchScore` / `search`，检索池 = 歌名 + 歌手 + 专辑） |
| 各格式兼容 | `data/Repo.kt`（`isAudioFile`：MIME 或 30 余种后缀） |
| 导入页选文件夹 + 扫描新增 | `ui/ImportScreen.kt` + `Repo.scanFolder`（SAF 递归） |
| 媒体/文件访问权限 | Manifest + `MainActivity` 启动时申请（13+ 用 `READ_MEDIA_AUDIO`） |

## 播放器架构

`player/PlaybackService.kt` 前台服务 + 通知（上一首 / 暂停 / 下一首），`player/PlayerHub.kt` 是单例：全局一个 ExoPlayer，暴露 `currentId / isPlaying / position / duration / speed / volume` 等 `StateFlow`。
首页迷你播放条和全屏播放页共享同一份状态，切页、切 Tab 都不中断播放。

### 退到后台 / 息屏不中断

`player/PlaybackService.kt` 是播放期间的前台服务（`foregroundServiceType=mediaPlayback`）：
播放开始就 `startForeground`，暂停 / 播完就收掉。这样进程不会被 Android 11+ 的
cached-app freezer 冻结——之前「播到一半突然停」就是进程被冻结导致的。

播放器同时做了三件事：
- `setAudioAttributes(..., handleAudioFocus = true)`：来电 / 其它播放器抢焦点时让出，回来继续；
- `setWakeMode(WAKE_MODE_LOCAL)` + `WAKE_LOCK` 权限：息屏后继续解码，不被 Doze 掐掉；
- `setHandleAudioBecomingNoisy(true)`：拔耳机 / 断蓝牙自动暂停。

单个文件读不出来（权限被回收、文件损坏、存储掉线）时 `onPlayerError` 会跳到下一首，
连续失败到队列长度才停，不再静默卡住。

播放模式在 `advance()` 里决定下一首：

- 顺序播放：走到底停止
- 随机播放：随机取一首（不重复当前）
- 循环播放：列表首尾相接
- 单曲循环：这首自然播完（`STATE_ENDED`）由 `replay()` 从头重播，不切歌；手动点上一首 / 下一首仍按列表循环切歌，坏文件也照常跳过，不会卡在同一首

## 存储

`filesDir/library.json` 保存歌名、歌手、专辑、时长、收听次数、喜欢状态。
封面从音频内嵌图片（ID3 / FLAC picture）实时读取并做内存缓存，没有内嵌封面时用渐变 + 音符的默认封面。
