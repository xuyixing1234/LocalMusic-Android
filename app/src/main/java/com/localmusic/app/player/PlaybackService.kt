package com.localmusic.app.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.localmusic.app.MainActivity

/**
 * 播放期间的常驻前台服务。
 *
 * 只做两件事：
 * 1. 让进程保持前台，退到后台 / 息屏时不会被系统冻结（这就是「播到一半断掉」的根因）；
 * 2. 挂一张带上一首 / 暂停 / 下一首的播放通知。
 *
 * 真正的播放器还是 [PlayerHub] 里的单例 ExoPlayer，界面和这里操作的是同一个实例。
 */
class PlaybackService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        alive = this
        PlayerHub.init(applicationContext)
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> {
                // 在通知上点暂停：切完就收服务，别在这里又把自己拉回前台
                if (!PlayerHub.toggle()) {
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
            }
            ACTION_NEXT -> PlayerHub.next()
            ACTION_PREV -> PlayerHub.prev()
            ACTION_CLOSE -> {
                PlayerHub.stop()
                stopSelfSafely()
                return START_NOT_STICKY
            }
        }
        startForegroundCompat()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (alive === this) alive = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    private fun startForegroundCompat() {
        val n = build(this, PlayerHub.currentTitle(), PlayerHub.currentArtist(), PlayerHub.isPlaying.value)
        runCatching {
            // minSdk 30，直接带类型启动，避免 Android 14 上丢类型导致的崩溃
            startForeground(NOTI_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        }
    }

    private fun stopSelfSafely() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    companion object {

        private const val CHANNEL_ID = "playback"
        private const val CHANNEL_NAME = "播放控制"
        private const val NOTI_ID = 1001

        private const val ACTION_TOGGLE = "com.localmusic.app.action.TOGGLE"
        private const val ACTION_NEXT = "com.localmusic.app.action.NEXT"
        private const val ACTION_PREV = "com.localmusic.app.action.PREV"
        private const val ACTION_CLOSE = "com.localmusic.app.action.CLOSE"

        private var alive: PlaybackService? = null

        /** 开始/保持前台。任何异常都不该让播放崩掉，所以全部 runCatching */
        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context, Intent(context, PlaybackService::class.java)
                )
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, PlaybackService::class.java)) }
        }

        /** 换歌 / 暂停状态变化时刷新通知；服务没在跑就什么都不做 */
        fun refresh() {
            alive?.startForegroundCompat()
        }

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW).apply {
                    description = "显示正在播放的歌，并可以直接切换"
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                }
            )
        }

        private fun build(
            context: Context,
            title: String,
            artist: String,
            playing: Boolean
        ): Notification {
            ensureChannel(context)

            val open = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            fun action(action: String, icon: Int, label: String, code: Int): NotificationCompat.Action {
                val pi = PendingIntent.getService(
                    context, code,
                    Intent(context, PlaybackService::class.java).setAction(action),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                return NotificationCompat.Action(icon, label, pi)
            }

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(title.ifBlank { "本地音乐" })
                .setContentText(artist.ifBlank { if (title.isBlank()) "选一首开始播放" else "未知歌手" })
                .setContentIntent(open)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setShowWhen(false)
                .setSilent(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .addAction(action(ACTION_PREV, android.R.drawable.ic_media_previous, "上一首", 1))
                .addAction(
                    if (playing) action(ACTION_TOGGLE, android.R.drawable.ic_media_pause, "暂停", 2)
                    else action(ACTION_TOGGLE, android.R.drawable.ic_media_play, "播放", 2)
                )
                .addAction(action(ACTION_NEXT, android.R.drawable.ic_media_next, "下一首", 3))
                .build()
        }
    }
}
