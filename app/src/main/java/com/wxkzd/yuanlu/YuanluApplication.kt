package com.wxkzd.yuanlu

import android.app.Application
import com.wxkzd.yuanlu.core.auth.TokenStore
import com.wxkzd.yuanlu.core.media.EpisodeDownloadManager
import com.wxkzd.yuanlu.core.media.ListeningTimeReporter
import com.wxkzd.yuanlu.core.media.ProgressReporter
import com.wxkzd.yuanlu.feature.sentence.SentenceCenter
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class YuanluApplication : Application() {

    @Inject
    lateinit var progressReporter: ProgressReporter

    @Inject
    lateinit var listeningTimeReporter: ListeningTimeReporter

    @Inject
    lateinit var tokenStore: TokenStore

    @Inject
    lateinit var episodeDownloadManager: EpisodeDownloadManager

    @Inject
    lateinit var sentenceCenter: SentenceCenter

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // 播放进度上报需与全局播放器同生命周期（后台播放/跨页面），在应用启动时开启
        progressReporter.start()
        // 每日学习时长心跳（打卡数据源）与进度上报同生命周期开启
        listeningTimeReporter.start()
        // B5-2 方案 C + 跨页句子收藏态：随登录账号变化隔离清理
        appScope.launch {
            var lastUserId: String? = null
            tokenStore.useridFlow
                .distinctUntilChanged()
                .collect { userid ->
                    episodeDownloadManager.syncSession(userid)
                    if (userid.isNullOrBlank() || (lastUserId != null && lastUserId != userid)) {
                        sentenceCenter.clear()
                    }
                    lastUserId = userid
                }
        }
    }
}
