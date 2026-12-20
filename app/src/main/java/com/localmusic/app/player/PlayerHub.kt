package com.localmusic.app.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.localmusic.app.data.PlayMode
import com.localmusic.app.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 全局播放器：单例 ExoPlayer + 播放状态流。
 * 首页迷你播放条和全屏播放页共用同一份状态，切页不中断播放。
 *
 * 为了让「退到后台 / 息屏」时不断音：
 * - 申请音频焦点（来电、其它播放器会让出，回来后自动继续）；
 * - 播放期间持有 wake lock（[ExoPlayer.setWakeMode]），避免息屏后 CPU 睡死；
 * - 通过 [PlaybackService] 挂前台服务和通知，进程不会被系统冻结。
 */
object PlayerHub {

    private var player: ExoPlayer? = null
    private var appContext: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** 连续解码失败的次数，成功播放一次就清零，用来避免「坏文件 → 无限跳下一首」 */
    private var failStreak = 0

    private val _currentId = MutableStateFlow<String?>(null)
    val currentId: StateFlow<String?> = _currentId.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    val duration: StateFlow<Long> = _duration.asStateFlow()

    private val _speed = MutableStateFlow(1f)
    val speed: StateFlow<Float> = _speed.asStateFlow()

    private val _volume = MutableStateFlow(1f)
    val volume: StateFlow<Float> = _volume.asStateFlow()

    var queue: List<String> = emptyList()
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
        if (player != null) return

        val p = ExoPlayer.Builder(context.applicationContext).build().apply {
            // 走媒体音量 + 申请音频焦点：来电 / 其它播放器抢焦点时暂停，回来继续
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            // 息屏后仍能继续解码，不被 Doze 掐掉
            setWakeMode(C.WAKE_MODE_LOCAL)
            // 拔耳机 / 断蓝牙时暂停，而不是外放吓人
            setHandleAudioBecomingNoisy(true)
            setPlaybackSpeed(_speed.value)
            volume = _volume.value
        }

        p.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = isPlaying
                PlaybackService.refresh()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                PlaybackService.refresh()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    failStreak = 0
                    val d = p.duration
                    if (d > 0) _duration.value = d
                }
                if (playbackState == Player.STATE_ENDED) {
                    // 单曲循环：这首自然播完就从头重播；手动点下一首仍走 advance() 切歌
                    if (Repo.data.value.playMode == PlayMode.SINGLE) replay() else advance()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                // 单个文件读不出来（权限被回收 / 文件损坏 / 存储掉线）时不要静默停住，
                // 直接跳到下一首；连续失败到队列长度就停，避免死循环。
                val total = queue.size.coerceAtLeast(1)
                if (failStreak < total) {
                    failStreak++
                    advance()
                } else {
                    p.pause()
                    PlaybackService.stop(appContext ?: return)
                }
            }
        })
        player = p

        scope.launch {
            while (true) {
                player?.let { pl ->
                    _position.value = pl.currentPosition.coerceAtLeast(0L)
                    if (pl.isPlaying != _isPlaying.value) _isPlaying.value = pl.isPlaying
                }
                delay(400)
            }
        }
    }

    fun title(): String = Repo.song(_currentId.value)?.title.orEmpty()

    fun currentTitle(): String = title()

    fun currentArtist(): String = Repo.song(_currentId.value)?.artist.orEmpty()

    /** 从列表点某首歌开始播放，并记住整条队列（用于上一个/下一个） */
    fun play(id: String, queue: List<String>) {
        this.queue = queue
        playById(id)
    }

    fun playById(id: String) {
        val song = Repo.song(id) ?: return
        val pl = player ?: return
        if (_currentId.value == id && pl.mediaItemCount > 0) {
            // 同一个文件上次是失败停在 IDLE 的，重新 prepare 一次再说
            if (pl.playbackState == Player.STATE_IDLE) pl.prepare()
            pl.play()
            startService()
            return
        }
        failStreak = 0
        _currentId.value = id
        _position.value = 0L
        _duration.value = song.durationMs
        pl.setMediaItem(MediaItem.fromUri(song.uri))
        pl.prepare()
        pl.play()
        pl.setPlaybackSpeed(_speed.value)
        pl.volume = _volume.value
        Repo.bumpPlayCount(id)
        startService()
        PlaybackService.refresh()
    }

    /**
     * 播放/暂停切换。返回切完之后「是不是在播」——
     * 通知栏上的暂停按钮要靠它决定要不要把前台服务收掉。
     */
    fun toggle(): Boolean {
        val pl = player ?: return false
        if (pl.isPlaying) {
            pl.pause()
            // 主动暂停就把前台服务收掉，别一直挂通知
            stopService()
            return false
        }
        if (pl.mediaItemCount > 0) {
            pl.play()
            startService()
            return true
        }
        _currentId.value?.let { playById(it) }
        return _currentId.value != null
    }

    fun next() = advance()

    fun prev() {
        val cur = _currentId.value ?: return
        val index = queue.indexOf(cur)
        if (index <= 0) {
            if ((Repo.data.value.playMode == PlayMode.LOOP || Repo.data.value.playMode == PlayMode.SINGLE) && queue.isNotEmpty()) {
                playById(queue.last())
            } else {
                seekTo(0L)
            }
        } else {
            playById(queue[index - 1])
        }
    }

    /** 单曲循环：当前这首从头重播 */
    private fun replay() {
        val pl = player ?: return
        if (pl.mediaItemCount == 0) return
        pl.seekTo(0L)
        pl.play()
        _position.value = 0L
        startService()
        PlaybackService.refresh()
    }

    /** 播完一首 / 点下一首：按当前播放模式决定下一首 */
    private fun advance() {
        val pl = player ?: return
        if (queue.isEmpty()) {
            pl.pause()
            stopService()
            return
        }
        val cur = _currentId.value
        val index = if (cur != null) queue.indexOf(cur) else -1
        val nextId = when (Repo.data.value.playMode) {
            PlayMode.SEQUENCE -> if (index in 0 until queue.lastIndex) queue[index + 1] else null
            // 单曲循环下手动切下一首（或坏文件跳过）仍按列表循环走，不会卡死在同一首
            PlayMode.LOOP, PlayMode.SINGLE -> if (index < 0) queue.first() else queue[(index + 1) % queue.size]
            PlayMode.RANDOM -> queue.filter { it != cur }.randomOrNull() ?: queue.first()
        }
        if (nextId == null) {
            // 顺序播放到底：停下来，但保留当前这首停在开头
            pl.pause()
            pl.seekTo(0)
            _position.value = 0L
            stopService()
        } else {
            playById(nextId)
        }
    }

    fun seekTo(ms: Long) {
        player?.seekTo(ms.coerceAtLeast(0L))
        _position.value = ms.coerceAtLeast(0L)
    }

    fun setSpeed(value: Float) {
        _speed.value = value
        player?.setPlaybackSpeed(value)
    }

    fun setVolume(value: Float) {
        _volume.value = value
        player?.volume = value
    }

    fun stop() {
        player?.pause()
        player?.clearMediaItems()
        _currentId.value = null
        _position.value = 0L
        _duration.value = 0L
        stopService()
    }

    private fun startService() {
        appContext?.let { PlaybackService.start(it) }
    }

    private fun stopService() {
        appContext?.let { PlaybackService.stop(it) }
    }
}
