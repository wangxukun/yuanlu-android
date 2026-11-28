package com.wxkzd.yuanlu.core.media

import android.content.ComponentName
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/**
 * 任务 03 后台服务实机核实测试：验证 PlaybackService（MediaSessionService）在真实系统上
 * 可被 Hilt 注入并接受 MediaController 连接，验证结束后释放测试控制器，不触碰真实登录态。
 */
@RunWith(AndroidJUnit4::class)
class PlaybackServiceTest {

    @Test
    fun playbackService_acceptsMediaControllerConnection() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        val controller = future.get(10, TimeUnit.SECONDS)
        var connected = false
        try {
            instrumentation.runOnMainSync {
                connected = controller.isConnected
            }
            assertTrue("MediaController should connect to PlaybackService", connected)
        } finally {
            instrumentation.runOnMainSync {
                MediaController.releaseFuture(future)
            }
        }
    }
}
