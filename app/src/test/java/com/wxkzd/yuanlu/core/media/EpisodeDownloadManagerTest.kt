package com.wxkzd.yuanlu.core.media

import com.wxkzd.yuanlu.core.network.Result
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

class EpisodeDownloadManagerTest {

    private lateinit var tempDir: File
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("yuanlu_dl_test_").toFile()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `download reports progress updates usage hits offline cache and supports remove and clearAll`() = runBlocking {
        val progressHistory = mutableListOf<Int>()
        val manager = EpisodeDownloadManager(
            audioDir = tempDir,
            fetchDownloadUrl = { epId -> Result.Success("https://oss.example.com/audio/$epId.mp3?Expires=999") },
            binaryDownloader = { _, target, checkSpace, onProgress ->
                assertTrue(checkSpace(1024L))
                onProgress(25)
                progressHistory += 25
                onProgress(70)
                progressHistory += 70
                target.writeBytes(ByteArray(2048) { 7 })
                onProgress(100)
                progressHistory += 100
                2048L
            },
            usableSpaceProvider = { 500L * 1024 * 1024 },
            scope = scope
        )

        val outcome = manager.download("ep-1", "Episode One")
        assertTrue(outcome is DownloadOutcome.Success)
        val success = outcome as DownloadOutcome.Success
        assertEquals(2048L, success.sizeBytes)
        assertTrue(success.filePath.endsWith("ep-1.mp3"))
        assertEquals(listOf(25, 70, 100), progressHistory)

        val state = manager.stateOf("ep-1")
        assertTrue(state is EpisodeDownloadState.Downloaded)
        assertEquals(CacheUsage(bytes = 2048L, count = 1), manager.usage.value)

        // Offline cache hit returns file path
        assertEquals(success.filePath, manager.getCachedFilePath("ep-1"))

        // Second download hits cache without re-downloading
        val outcome2 = manager.download("ep-1", "Episode One")
        assertEquals(outcome, outcome2)

        // Download second episode and test single remove & clearAll
        manager.download("ep-2", "Episode Two")
        assertEquals(CacheUsage(bytes = 4096L, count = 2), manager.usage.value)

        assertTrue(manager.remove("ep-1"))
        assertNull(manager.getCachedFilePath("ep-1"))
        assertEquals(EpisodeDownloadState.NotDownloaded, manager.stateOf("ep-1"))
        assertEquals(CacheUsage(bytes = 2048L, count = 1), manager.usage.value)

        manager.clearAll()
        assertNull(manager.getCachedFilePath("ep-2"))
        assertEquals(CacheUsage(bytes = 0L, count = 0), manager.usage.value)
    }

    @Test
    fun `concurrent download requests for same episode deduplicate into one fetch and one binary transfer`() = runBlocking {
        val urlCalls = AtomicInteger(0)
        val binaryCalls = AtomicInteger(0)
        val gate = CompletableDeferred<Unit>()

        val manager = EpisodeDownloadManager(
            audioDir = tempDir,
            fetchDownloadUrl = {
                urlCalls.incrementAndGet()
                Result.Success("https://oss.example.com/audio/ep-dup.m4a?sig=1")
            },
            binaryDownloader = { _, target, _, onProgress ->
                binaryCalls.incrementAndGet()
                gate.await()
                target.writeBytes(ByteArray(512) { 1 })
                onProgress(100)
                512L
            },
            usableSpaceProvider = { 500L * 1024 * 1024 },
            scope = scope
        )

        val d1 = async { manager.download("ep-dup", "Dup") }
        val d2 = async { manager.download("ep-dup", "Dup") }
        gate.complete(Unit)
        val results = awaitAll(d1, d2)

        assertEquals(1, urlCalls.get())
        assertEquals(1, binaryCalls.get())
        assertTrue(results[0] is DownloadOutcome.Success)
        assertEquals(results[0], results[1])
    }

    @Test
    fun `transient binary failure auto-retries once and succeeds`() = runBlocking {
        val binaryAttempts = AtomicInteger(0)
        val manager = EpisodeDownloadManager(
            audioDir = tempDir,
            fetchDownloadUrl = { Result.Success("https://oss.example.com/audio/ep-retry.m4a") },
            binaryDownloader = { _, target, _, onProgress ->
                val attempt = binaryAttempts.incrementAndGet()
                if (attempt == 1) {
                    throw BinaryDownloadException(httpCode = 502, message = "Bad Gateway")
                }
                target.writeBytes(ByteArray(1024) { 3 })
                onProgress(100)
                1024L
            },
            usableSpaceProvider = { 500L * 1024 * 1024 },
            scope = scope
        )

        val outcome = manager.download("ep-retry", "Retry Ep")
        assertTrue(outcome is DownloadOutcome.Success)
        assertEquals(2, binaryAttempts.get())
        assertNotNull(manager.getCachedFilePath("ep-retry"))
    }

    @Test
    fun `expired signed URL triggers automatic re-sign once and succeeds`() = runBlocking {
        val urlFetches = AtomicInteger(0)
        val seenUrls = mutableListOf<String>()

        val manager = EpisodeDownloadManager(
            audioDir = tempDir,
            fetchDownloadUrl = {
                val n = urlFetches.incrementAndGet()
                Result.Success("https://oss.example.com/audio/ep-exp.m4a?sig=v$n")
            },
            binaryDownloader = { url, target, _, onProgress ->
                seenUrls += url
                if (url.contains("sig=v1")) {
                    throw BinaryDownloadException(httpCode = 403, message = "SignatureDoesNotMatch")
                }
                target.writeBytes(ByteArray(1536) { 5 })
                onProgress(100)
                1536L
            },
            usableSpaceProvider = { 500L * 1024 * 1024 },
            scope = scope
        )

        val outcome = manager.download("ep-exp", "Expired Link")
        assertTrue(outcome is DownloadOutcome.Success)
        assertEquals(2, urlFetches.get())
        assertEquals(
            listOf(
                "https://oss.example.com/audio/ep-exp.m4a?sig=v1",
                "https://oss.example.com/audio/ep-exp.m4a?sig=v2"
            ),
            seenUrls
        )
    }

    @Test
    fun `second expired signed URL stops retrying and surfaces clear failure`() = runBlocking {
        val urlFetches = AtomicInteger(0)
        val manager = EpisodeDownloadManager(
            audioDir = tempDir,
            fetchDownloadUrl = {
                urlFetches.incrementAndGet()
                Result.Success("https://oss.example.com/audio/ep-exp2.m4a?sig=bad")
            },
            binaryDownloader = { _, _, _, _ ->
                throw BinaryDownloadException(httpCode = 403, message = "Forbidden")
            },
            usableSpaceProvider = { 500L * 1024 * 1024 },
            scope = scope
        )

        val outcome = manager.download("ep-exp2", "Expired Twice")
        assertTrue(outcome is DownloadOutcome.Failure)
        val failure = outcome as DownloadOutcome.Failure
        assertEquals(403, failure.code)
        assertEquals("下载链接已过期，请稍后重试", failure.message)
        assertEquals(2, urlFetches.get())
        assertTrue(manager.stateOf("ep-exp2") is EpisodeDownloadState.Failed)
    }

    @Test
    fun `insufficient disk space fails on pre-check and mid-download without leaving part files`() = runBlocking {
        val urlCalls = AtomicInteger(0)
        // 1) Pre-check rejects when usableSpace < minDiskBufferBytes
        val lowSpaceManager = EpisodeDownloadManager(
            audioDir = tempDir,
            fetchDownloadUrl = {
                urlCalls.incrementAndGet()
                Result.Success("https://oss.example.com/audio/ep-low.m4a")
            },
            binaryDownloader = { _, _, _, _ -> 0L },
            usableSpaceProvider = { 5L * 1024 * 1024 }, // < 20MB default buffer
            scope = scope
        )
        val preCheck = lowSpaceManager.download("ep-low", "Low Disk")
        assertTrue(preCheck is DownloadOutcome.Failure)
        assertEquals(507, (preCheck as DownloadOutcome.Failure).code)
        assertEquals(EpisodeDownloadManager.MSG_INSUFFICIENT_SPACE, preCheck.message)
        assertEquals(0, urlCalls.get())

        // 2) Mid-download Content-Length check rejects and cleans up .part file
        val contentTooBigManager = EpisodeDownloadManager(
            audioDir = tempDir,
            fetchDownloadUrl = { Result.Success("https://oss.example.com/audio/ep-big.m4a") },
            binaryDownloader = { _, target, checkSpace, _ ->
                target.writeBytes(ByteArray(128))
                if (!checkSpace(50L * 1024 * 1024)) {
                    throw BinaryDownloadException(
                        isInsufficientStorage = true,
                        message = EpisodeDownloadManager.MSG_INSUFFICIENT_SPACE
                    )
                }
                50L * 1024 * 1024
            },
            usableSpaceProvider = { 30L * 1024 * 1024 }, // >= 20MB pre-check, < 50MB + 20MB
            scope = scope
        )
        val midOutcome = contentTooBigManager.download("ep-big", "Big File")
        assertTrue(midOutcome is DownloadOutcome.Failure)
        assertEquals(507, (midOutcome as DownloadOutcome.Failure).code)
        assertFalse(File(tempDir, "ep-big.part").exists())
    }

    @Test
    fun `LRU eviction respects lastPlayedAtMs and never evicts keepId`() = runBlocking {
        var now = 1000L
        val manager = EpisodeDownloadManager(
            audioDir = tempDir,
            fetchDownloadUrl = { ep -> Result.Success("https://oss.example.com/$ep.mp3") },
            binaryDownloader = { _, target, _, _ ->
                target.writeBytes(ByteArray(1000) { 9 })
                1000L
            },
            usableSpaceProvider = { 500L * 1024 * 1024 },
            nowProvider = { now },
            scope = scope,
            usageLimitBytes = 2500L
        )

        manager.download("ep-a", "A") // savedAt = 1000
        now = 2000L
        manager.download("ep-b", "B") // savedAt = 2000
        // Touch ep-a so ep-b becomes the oldest LRU candidate
        now = 3000L
        assertNotNull(manager.getCachedFilePath("ep-a")) // lastPlayedAt = 3000

        // Downloading ep-c pushes total to 3000 > 2500 -> should evict ep-b, keeping ep-a & ep-c
        now = 4000L
        manager.download("ep-c", "C")

        assertNull(manager.getCachedFilePath("ep-b"))
        assertNotNull(manager.getCachedFilePath("ep-a"))
        assertNotNull(manager.getCachedFilePath("ep-c"))
        assertEquals(2, manager.usage.value.count)
    }

    @Test
    fun `self-heals index when cached audio file is deleted externally and persists across restarts`() = runBlocking {
        val manager1 = EpisodeDownloadManager(
            audioDir = tempDir,
            fetchDownloadUrl = { Result.Success("https://oss.example.com/ep-heal.mp3") },
            binaryDownloader = { _, target, _, _ ->
                target.writeBytes(ByteArray(512) { 2 })
                512L
            },
            usableSpaceProvider = { 500L * 1024 * 1024 },
            scope = scope
        )
        val res = manager1.download("ep-heal", "Heal") as DownloadOutcome.Success

        // Fresh manager restores persisted index
        val manager2 = EpisodeDownloadManager(
            audioDir = tempDir,
            fetchDownloadUrl = { Result.Error(500, "unused") },
            usableSpaceProvider = { 500L * 1024 * 1024 },
            scope = scope
        )
        assertEquals(res.filePath, manager2.getCachedFilePath("ep-heal"))
        assertEquals(CacheUsage(bytes = 512L, count = 1), manager2.usage.value)

        // Delete file externally -> getCachedFilePath self-heals index and usage
        assertTrue(File(res.filePath).delete())
        assertNull(manager2.getCachedFilePath("ep-heal"))
        assertEquals(CacheUsage(bytes = 0L, count = 0), manager2.usage.value)
    }

    @Test
    fun `OkHttpEpisodeBinaryDownloader does not send Authorization header to cross-origin OSS`() = runBlocking {
        var capturedAuthHeader: String? = "NOT_INVOKED"
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                capturedAuthHeader = req.header("Authorization")
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(ByteArray(64) { 4 }.toResponseBody("audio/mpeg".toMediaType()))
                    .build()
            }
            .build()
        val downloader = OkHttpEpisodeBinaryDownloader(mockClient)
        val outFile = File(tempDir, "clean.part")

        val bytes = downloader.download(
            url = "https://oss-cn-shanghai.aliyuncs.com/audio/test.mp3?OSSAccessKeyId=x",
            targetFile = outFile,
            checkStorageSpace = { true },
            onProgress = {}
        )

        assertEquals(64L, bytes)
        assertNull("Cross-origin OSS download must never carry Authorization header", capturedAuthHeader)
    }

    @Test
    fun `formatCacheSize and extensionFromUrl match mini-program formatting rules`() {
        assertEquals("空", EpisodeDownloadManager.formatCacheSize(0L, 0))
        assertEquals("512 B", EpisodeDownloadManager.formatCacheSize(512L, 1))
        assertEquals("2.0 KB", EpisodeDownloadManager.formatCacheSize(2048L, 1))
        assertEquals("12.5 MB", EpisodeDownloadManager.formatCacheSize((12.5 * 1024 * 1024).toLong(), 2))
        assertEquals("1.5 GB", EpisodeDownloadManager.formatCacheSize((1.5 * 1024 * 1024 * 1024).toLong(), 3))

        assertEquals("mp3", EpisodeDownloadManager.extensionFromUrl("https://oss.test/a/b.MP3?Expires=123"))
        assertEquals("m4a", EpisodeDownloadManager.extensionFromUrl("https://oss.test/no-ext?a=1"))
    }

    @Test
    fun `strict offline policy B5-2 isolates by account and clears on logout or membership expiry`() = runBlocking {
        val manager = EpisodeDownloadManager(
            audioDir = tempDir,
            fetchDownloadUrl = { Result.Success("https://oss.test/ep-sec.mp3") },
            binaryDownloader = { _, target, _, _ ->
                target.writeBytes(ByteArray(1024) { 6 })
                1024L
            },
            usableSpaceProvider = { 500L * 1024 * 1024 },
            scope = scope
        )

        // 1. Member u1 downloads -> same-account restart retains file for airplane mode
        manager.syncSession("u1")
        manager.download("ep-sec", "Secret Ep")
        assertNotNull(manager.getCachedFilePath("ep-sec"))

        val restarted = EpisodeDownloadManager(
            audioDir = tempDir,
            fetchDownloadUrl = { Result.Error(500, "unused") },
            usableSpaceProvider = { 500L * 1024 * 1024 },
            scope = scope
        )
        restarted.syncSession("u1")
        assertNotNull(restarted.getCachedFilePath("ep-sec"))

        // 2. Switching to account u2 wipes u1's cached audio
        restarted.syncSession("u2")
        assertNull(restarted.getCachedFilePath("ep-sec"))
        assertEquals(CacheUsage(0L, 0), restarted.usage.value)

        // 3. Account u2 downloads, then membership expires -> immediately cleared and blocked
        manager.syncSession("u2")
        manager.download("ep-sec", "Secret Ep")
        assertNotNull(manager.getCachedFilePath("ep-sec"))
        manager.onEntitlementEvaluated(isMember = false)
        assertNull(manager.getCachedFilePath("ep-sec"))
        assertEquals(EpisodeDownloadState.NotDownloaded, manager.stateOf("ep-sec"))
        assertEquals(CacheUsage(0L, 0), manager.usage.value)

        // 4. Logout clears cached audio and disables offline hits
        manager.onEntitlementEvaluated(isMember = true)
        manager.download("ep-sec", "Secret Ep")
        assertNotNull(manager.getCachedFilePath("ep-sec"))
        manager.syncSession(null)
        assertNull(manager.getCachedFilePath("ep-sec"))
        assertEquals(CacheUsage(0L, 0), manager.usage.value)
    }
}
