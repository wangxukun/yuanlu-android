package com.wxkzd.yuanlu.core.media

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object MediaModule {

    @Provides
    @Singleton
    fun provideExoPlayer(@ApplicationContext context: Context): ExoPlayer {
        return ExoPlayer.Builder(context)
            // 语音类内容 + 音频焦点：焦点丢失自动暂停（如来电/其他 App 播放），
            // 拔耳机自动暂停，锁屏播放时保持 CPU/Wifi 唤醒
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
    }
    
    @Provides
    @Singleton
    fun provideEpisodeDownloadManager(
        @ApplicationContext context: Context,
        contentRepository: com.wxkzd.yuanlu.domain.repository.ContentRepository
    ): EpisodeDownloadManager {
        return EpisodeDownloadManager(
            audioDir = java.io.File(context.filesDir, "offline_audio"),
            fetchDownloadUrl = contentRepository::getEpisodeDownloadUrl
        )
    }

    @Provides
    @Singleton
    fun providePlayerController(
        @ApplicationContext context: Context,
        exoPlayer: ExoPlayer,
        localProgressStore: LocalProgressStore,
        tokenStore: com.wxkzd.yuanlu.core.auth.TokenStore
    ): PlayerController {
        return PlayerController(
            exoPlayer = exoPlayer,
            appContext = context,
            localProgressCache = localProgressStore,
            readToken = tokenStore::getToken
        )
    }
}
