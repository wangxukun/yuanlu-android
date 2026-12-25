package com.wxkzd.yuanlu.data.repository

import android.util.Log
import com.wxkzd.yuanlu.core.auth.TokenStore
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.data.remote.ContentApi
import com.wxkzd.yuanlu.data.remote.dto.CommentDto
import com.wxkzd.yuanlu.data.remote.dto.CreateCommentRequestDto
import com.wxkzd.yuanlu.data.remote.dto.FavoriteMutationDto
import com.wxkzd.yuanlu.data.remote.dto.AddEpisodeToPathRequestDto
import com.wxkzd.yuanlu.data.remote.dto.GenerateLearningPathRequestDto
import com.wxkzd.yuanlu.data.remote.dto.LearningPathMutationResponseDto
import com.wxkzd.yuanlu.data.remote.dto.LearningPathUpsertRequestDto
import com.wxkzd.yuanlu.data.remote.dto.VocabularyAddRequestDto
import com.wxkzd.yuanlu.data.remote.dto.VocabularyDeleteRequestDto
import com.wxkzd.yuanlu.data.remote.dto.VocabularyReviewRequestDto
import com.wxkzd.yuanlu.data.remote.dto.VocabularyStatusRequestDto
import com.wxkzd.yuanlu.data.remote.dto.LikeCommentRequestDto
import com.wxkzd.yuanlu.data.remote.dto.ProgressUpdateRequestDto
import com.wxkzd.yuanlu.data.remote.dto.TranslateRequestDto
import com.wxkzd.yuanlu.data.remote.dto.toBundle
import com.wxkzd.yuanlu.domain.model.ChannelData
import com.wxkzd.yuanlu.domain.model.DictEntry
import com.wxkzd.yuanlu.domain.model.Comment
import com.wxkzd.yuanlu.domain.model.Episode
import com.wxkzd.yuanlu.domain.model.EpisodePage
import com.wxkzd.yuanlu.domain.model.FavoritesBundle
import com.wxkzd.yuanlu.domain.model.HistoryPage
import com.wxkzd.yuanlu.domain.model.LearningPathDetail
import com.wxkzd.yuanlu.domain.model.LearningPathSummary
import com.wxkzd.yuanlu.domain.model.PathEpisodeSearchItem
import com.wxkzd.yuanlu.domain.model.Podcast
import com.wxkzd.yuanlu.domain.model.PodcastDetail
import com.wxkzd.yuanlu.domain.model.SubtitleBundle
import com.wxkzd.yuanlu.domain.model.Tag
import com.wxkzd.yuanlu.domain.model.VocabularyItem
import com.wxkzd.yuanlu.domain.model.VocabularyReviewOutcome
import com.wxkzd.yuanlu.domain.repository.ContentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContentRepositoryImpl internal constructor(
    private val api: ContentApi,
    private val useridProvider: suspend () -> String?
) : ContentRepository {

    @Inject
    constructor(
        api: ContentApi,
        tokenStore: TokenStore
    ) : this(api, tokenStore::getUserid)

    override suspend fun getLatestEpisodes(page: Int, pageSize: Int): Result<List<Episode>> =
        call { api.listEpisodes(page, pageSize).map { it.toDomain() } }

    override suspend fun getEpisode(episodeid: String): Result<Episode> =
        call { api.episodeDetail(episodeid).toDomain() }

    override suspend fun getSubtitles(episodeid: String): Result<SubtitleBundle> =
        call { api.episodeSubtitles(episodeid).toBundle() }

    override suspend fun getPodcastEpisodes(
        podcastid: String,
        page: Int,
        limit: Int,
        ascending: Boolean
    ): Result<EpisodePage> = call {
        val response = api.episodesByPodcast(
            podcastId = podcastid,
            page = page,
            limit = limit,
            sort = if (ascending) "asc" else "desc"
        )
        val data = response.data
        if (!response.success || data == null) {
            throw IOException(response.error ?: "加载单集失败")
        }
        data.toDomain()
    }

    override suspend fun getPodcasts(): Result<List<Podcast>> =
        call { api.podcastList().map { it.toDomain() } }

    override suspend fun getPodcastDetail(podcastid: String): Result<PodcastDetail> =
        call { api.podcastDetail(podcastid).toDomain() }

    override suspend fun searchPodcasts(query: String, limit: Int): Result<List<Podcast>> = call {
        val response = api.searchPodcasts(query, limit)
        val data = response.data
        if (!response.success || data == null) {
            throw IOException(response.error ?: "搜索失败")
        }
        data.map { it.toDomain() }
    }

    override suspend fun getTags(query: String?): Result<List<Tag>> =
        call { api.tagList(query).map { it.toDomain() } }

    override suspend fun getChannels(): Result<List<com.wxkzd.yuanlu.domain.model.ChannelSummary>> = call {
        val response = api.channels()
        val data = response.data
        if (!response.success || data == null) {
            throw IOException(response.error ?: "加载频道失败")
        }
        data.map { it.toDomain() }
    }

    override suspend fun getChannel(name: String): Result<ChannelData> = call {
        val response = api.channel(name)
        val data = response.data
        if (!response.success || data == null) {
            throw IOException(response.error ?: "加载频道失败")
        }
        data.toDomain()
    }

    override suspend fun getComments(episodeid: String): Result<List<Comment>> = call {
        api.commentList(episodeid).map { it.toDomain() }.buildCommentTree()
    }

    override suspend fun createComment(
        episodeid: String,
        content: String,
        parentId: Int?
    ): Result<Comment> = call {
        api.createComment(CreateCommentRequestDto(episodeid, content, parentId)).toDomain()
    }

    override suspend fun toggleCommentLike(commentid: Int): Result<Boolean> = call {
        api.likeComment(LikeCommentRequestDto(commentid)).liked
    }

    override suspend fun deleteComment(commentid: Int): Result<Unit> = callJsonError(
        forbiddenFallback = "无权删除该评论"
    ) {
        val response = api.deleteComment(com.wxkzd.yuanlu.data.remote.dto.DeleteCommentRequestDto(commentid))
        if (!response.success) {
            throw IOException(response.error ?: response.message ?: "删除评论失败")
        }
    }

    override suspend fun reportComment(
        commentid: Int,
        commentText: String,
        reporterName: String?,
        reportTime: String?,
        commentAt: String?,
        targetUrl: String?,
        authorName: String?
    ): Result<String> = callJsonError(
        forbiddenFallback = "无权举报该评论"
    ) {
        val response = api.reportComment(
            com.wxkzd.yuanlu.data.remote.dto.ReportCommentRequestDto(
                commentId = commentid,
                commentText = commentText,
                reporterName = reporterName,
                reportTime = reportTime,
                commentAt = commentAt,
                targetUrl = targetUrl,
                authorName = authorName
            )
        )
        if (!response.success) {
            throw IOException(response.error ?: response.message ?: "提交举报失败")
        }
        response.message ?: "举报已提交"
    }

    override suspend fun getEpisodeDownloadUrl(episodeid: String): Result<String> = callJsonError(
        forbiddenFallback = "音频离线下载仅对会员开放"
    ) {
        val response = api.episodeDownloadUrl(episodeid)
        val url = response.downloadUrl?.takeIf { it.isNotBlank() }
        if (!response.success || url == null) {
            throw IOException(response.error ?: "获取下载链接失败")
        }
        url
    }

    override suspend fun getTranscriptPreview(episodeid: String): Result<com.wxkzd.yuanlu.domain.model.TranscriptPreview> =
        callJsonError(forbiddenFallback = "请先登录后查看文稿预览") {
            val response = api.transcriptPreview(episodeid)
            val data = response.data
            if (!response.success || data == null) {
                throw IOException(response.error ?: "预览数据获取失败")
            }
            data.toDomain()
        }

    override suspend fun downloadTranscriptPdf(
        episodeid: String,
        format: String
    ): Result<com.wxkzd.yuanlu.domain.model.TranscriptPdfFile> = withContext(Dispatchers.IO) {
        try {
            val response = api.transcriptPdf(episodeid, format)
            if (!response.isSuccessful) {
                val rawError = response.errorBody()?.string()
                val msg = extractJsonErrorMessage(rawError) ?: "文稿 PDF 导出失败（HTTP ${response.code()}）"
                return@withContext Result.Error(response.code(), msg)
            }
            val contentType = response.headers()["Content-Type"].orEmpty()
            val bytes = response.body()?.bytes()
            if (bytes == null || bytes.isEmpty()) {
                return@withContext Result.Error(500, "文稿 PDF 内容为空")
            }
            if (!contentType.contains("application/pdf", ignoreCase = true)) {
                val msg = extractJsonErrorMessage(bytes.toString(Charsets.UTF_8)) ?: "文稿 PDF 格式无效"
                return@withContext Result.Error(500, msg)
            }
            val fileName = parseContentDispositionFileName(response.headers()["Content-Disposition"])
                ?: "episode-$episodeid-transcript.pdf"
            Result.Success(com.wxkzd.yuanlu.domain.model.TranscriptPdfFile(bytes = bytes, fileName = fileName))
        } catch (_: IOException) {
            Result.NetworkError
        } catch (e: Exception) {
            Result.Error(600, e.message ?: "文稿 PDF 导出失败")
        }
    }

    override suspend fun probeEpisodeDeepDive(episodeid: String): Result<Boolean> = callJsonError(
        forbiddenFallback = "AI 精讲仅对会员开放"
    ) {
        val response = api.episodeDeepDive(episodeid = episodeid, probe = 1)
        if (!response.success || response.data == null) {
            throw IOException(response.message ?: response.error ?: "探测精讲状态失败")
        }
        response.data.cached
    }

    override suspend fun getEpisodeDeepDive(episodeid: String): Result<com.wxkzd.yuanlu.domain.model.DeepDiveResult> =
        callJsonError(forbiddenFallback = "AI 精讲仅对会员开放") {
            val response = api.episodeDeepDive(episodeid = episodeid, probe = null, details = 1)
            val result = response.toResultOrNull()
            if (!response.success || result == null) {
                throw IOException(response.message ?: response.error ?: "AI 精讲生成失败，请稍后重试")
            }
            result
        }

    /** 保留后端 JSON 错误文案（error/message），避免沿用通用 call() 里翻译配额的 403 硬编码提示 */
    private suspend fun <T> callJsonError(
        forbiddenFallback: String,
        block: suspend () -> T
    ): Result<T> = withContext(Dispatchers.IO) {
        try {
            Result.Success(block())
        } catch (_: IOException) {
            Result.NetworkError
        } catch (e: HttpException) {
            val raw = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
            val serverMsg = extractJsonErrorMessage(raw)
            val serverCode = extractJsonErrorCode(raw)
            val fallback = when (e.code()) {
                401 -> "请先登录"
                403 -> forbiddenFallback
                404 -> "目标内容不存在"
                422 -> "内容暂不满足处理条件"
                503 -> "服务暂时不可用，请稍后重试"
                else -> "请求失败（${e.code()}）"
            }
            Result.Error(e.code(), serverMsg ?: fallback, serverCode)
        } catch (e: Exception) {
            Log.w(TAG, "repository call failed: ${e.javaClass.simpleName}: ${e.message}")
            Result.Error(600, e.message ?: "Unexpected error")
        }
    }

    private fun extractJsonErrorMessage(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val obj = Json.parseToJsonElement(raw).jsonObject
            val err = (obj["error"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
            val msg = (obj["message"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
            err?.takeIf { it.isNotBlank() } ?: msg?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun extractJsonErrorCode(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val obj = Json.parseToJsonElement(raw).jsonObject
            (obj["code"] as? JsonPrimitive)
                ?.takeIf { it !is JsonNull && it.isString }
                ?.content
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun parseContentDispositionFileName(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val utf8Match = Regex("filename\\*=UTF-8''([^;]+)", RegexOption.IGNORE_CASE).find(header)
        if (utf8Match != null) {
            return runCatching { java.net.URLDecoder.decode(utf8Match.groupValues[1].trim(), "UTF-8") }.getOrNull()
        }
        val plainMatch = Regex("filename=\"?([^\";]+)\"?", RegexOption.IGNORE_CASE).find(header)
        return plainMatch?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    override suspend fun translate(text: String): Result<String> = call {
        val response = api.translate(TranslateRequestDto(text))
        response.definition?.takeIf { it.isNotBlank() }
            ?: throw IOException("翻译失败，请稍后重试")
    }

    override suspend fun fetchTtsAudioUrl(text: String): Result<String> = call {
        val response = api.translate(TranslateRequestDto(text))
        response.speakUrl?.takeIf { it.isNotBlank() }
            ?: throw IOException("朗读音频获取失败，请稍后重试")
    }

    /** 平铺评论 → 根评论（倒序）+ replies 挂载，对齐 Web 端 buildCommentTree */
    private fun List<Comment>.buildCommentTree(): List<Comment> {
        val byId = mutableMapOf<Int, Comment>()
        val roots = mutableListOf<Comment>()
        // commentid 自增，正序遍历保证父评论先入树
        sortedBy { it.commentid }.forEach { comment ->
            val parent = comment.parentId?.let { byId[it] }
            if (parent != null) {
                byId[parent.commentid] = parent.copy(replies = parent.replies + comment)
            } else {
                roots += comment
            }
        }
        // 根评论保持接口的时间倒序（最新在前）
        return roots.sortedByDescending { it.commentid }
    }

    private fun CommentDto.toDomain() = Comment(
        commentid = commentid,
        userid = userid,
        text = commentText,
        commentAt = commentAt,
        parentId = parentId,
        nickname = User?.profile?.nickname ?: User?.email?.substringBefore("@"),
        avatarUrl = User?.profile?.avatarUrl,
        learnLevel = User?.profile?.learnLevel,
        likesCount = likesCount,
        isLiked = isLiked
    )

    // ---------- 词典与生词（精听查词） ----------

    override suspend fun lookupWord(word: String): Result<DictEntry> =
        withContext(Dispatchers.IO) {
            try {
                val encodedWord = java.net.URLEncoder.encode(word.trim(), "UTF-8").replace("+", "%20")
                val response = api.lookupWord(encodedWord)
                val data = response.data
                if (response.success && data != null) {
                    Result.Success(data.toDomain())
                } else {
                    Result.Error(600, response.message ?: response.error ?: "暂无词典数据")
                }
            } catch (e: IOException) {
                Result.NetworkError
            } catch (e: HttpException) {
                val raw = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
                val serverMsg = extractJsonErrorMessage(raw)
                val serverCode = extractJsonErrorCode(raw)
                val fallback = when (e.code()) {
                    401 -> "请先登录"
                    403 -> "今日 30 次免费词典查询已用完，升级会员解锁无限查询！"
                    429 -> "查询过于频繁，请明天再试"
                    else -> "词典查询失败（${e.code()}）"
                }
                Result.Error(e.code(), serverMsg ?: fallback, serverCode)
            } catch (e: Exception) {
                Result.Error(600, e.message ?: "Unexpected error")
            }
        }

    override suspend fun addVocabulary(
        word: String,
        definition: String,
        contextSentence: String,
        translation: String,
        episodeid: String,
        timestampSec: Int,
        speakUrl: String
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val response = api.addVocabulary(
                    VocabularyAddRequestDto(
                        word = word,
                        definition = definition,
                        contextSentence = contextSentence,
                        translation = translation,
                        episodeid = episodeid,
                        timestamp = timestampSec,
                        speakUrl = speakUrl
                    )
                )
                if (response.success) {
                    Result.Success(Unit)
                } else {
                    Result.Error(600, response.message ?: "保存失败")
                }
            } catch (e: IOException) {
                Result.NetworkError
            } catch (e: HttpException) {
                val raw = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
                val serverMsg = extractJsonErrorMessage(raw)
                val serverCode = extractJsonErrorCode(raw)
                val fallback = when (e.code()) {
                    400 -> "该单词已在生词本中"
                    401 -> "请先登录后再保存生词"
                    403 -> "生词本配额已满，升级会员解锁无限生词本"
                    else -> "保存失败（${e.code()}）"
                }
                Result.Error(e.code(), serverMsg ?: fallback, serverCode)
            } catch (e: Exception) {
                Result.Error(600, e.message ?: "Unexpected error")
            }
        }

    override suspend fun getVocabularyWords(): Result<Set<String>> =
        withContext(Dispatchers.IO) {
            try {
                val response = api.vocabularyWords()
                if (response.success) {
                    Result.Success(response.data.map { it.lowercase() }.toSet())
                } else {
                    Result.Success(emptySet())
                }
            } catch (e: IOException) {
                Result.NetworkError
            } catch (e: HttpException) {
                Result.Error(e.code(), if (e.code() == 401) "请先登录" else "生词本加载失败")
            } catch (e: Exception) {
                Result.Error(600, e.message ?: "Unexpected error")
            }
        }

    // ---------- 生词本（列表管理与卡片复习） ----------

    override suspend fun getAllVocabulary(): Result<List<VocabularyItem>> =
        withContext(Dispatchers.IO) {
            try {
                val response = api.vocabularyAll()
                if (response.success) {
                    Result.Success(response.data.map { it.toDomain() })
                } else {
                    Result.Error(600, response.message ?: "生词本加载失败")
                }
            } catch (e: IOException) {
                Result.NetworkError
            } catch (e: HttpException) {
                val message = when (e.code()) {
                    401 -> "请先登录"
                    else -> "生词本加载失败（${e.code()}）"
                }
                Result.Error(e.code(), message)
            } catch (e: Exception) {
                Result.Error(600, e.message ?: "Unexpected error")
            }
        }

    override suspend fun deleteVocabulary(vocabularyid: Int): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val response = api.deleteVocabulary(VocabularyDeleteRequestDto(vocabularyid))
                if (response.success) {
                    Result.Success(Unit)
                } else {
                    Result.Error(600, response.message ?: "删除失败")
                }
            } catch (e: IOException) {
                Result.NetworkError
            } catch (e: HttpException) {
                val message = when (e.code()) {
                    404 -> "未找到该生词记录"
                    403 -> "无权删除该记录"
                    401 -> "请先登录"
                    else -> "删除失败（${e.code()}）"
                }
                Result.Error(e.code(), message)
            } catch (e: Exception) {
                Result.Error(600, e.message ?: "Unexpected error")
            }
        }

    override suspend fun submitVocabularyReview(
        vocabularyid: Int,
        quality: Int
    ): Result<VocabularyReviewOutcome> =
        withContext(Dispatchers.IO) {
            try {
                val response = api.submitVocabularyReview(
                    VocabularyReviewRequestDto(vocabularyid, quality)
                )
                val data = response.data
                if (response.success && data != null) {
                    Result.Success(
                        VocabularyReviewOutcome(
                            vocabularyid = data.vocabularyid,
                            proficiency = data.proficiency,
                            nextReviewAt = data.nextReviewAt,
                            daysAdded = data.daysAdded
                        )
                    )
                } else {
                    Result.Error(600, response.message ?: "复习进度保存失败")
                }
            } catch (e: IOException) {
                Result.NetworkError
            } catch (e: HttpException) {
                val message = when (e.code()) {
                    404 -> "未找到该生词记录"
                    403 -> "无权操作该生词"
                    401 -> "请先登录"
                    else -> "复习进度保存失败（${e.code()}）"
                }
                Result.Error(e.code(), message)
            } catch (e: Exception) {
                Result.Error(600, e.message ?: "Unexpected error")
            }
        }

    override suspend fun updateVocabularyStatus(
        vocabularyid: Int,
        mastered: Boolean
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val status = if (mastered) "MASTERED" else "LEARNING"
                val response = api.updateVocabularyStatus(
                    VocabularyStatusRequestDto(vocabularyid, status)
                )
                if (response.success) {
                    Result.Success(Unit)
                } else {
                    Result.Error(600, response.message ?: "状态更新失败")
                }
            } catch (e: IOException) {
                Result.NetworkError
            } catch (e: HttpException) {
                val message = when (e.code()) {
                    404 -> "未找到该生词记录"
                    403 -> "无权操作该生词"
                    401 -> "请先登录"
                    else -> "状态更新失败（${e.code()}）"
                }
                Result.Error(e.code(), message)
            } catch (e: Exception) {
                Result.Error(600, e.message ?: "Unexpected error")
            }
        }

    override suspend fun updateEpisodeProgress(
        episodeid: String,
        progressSeconds: Float,
        isFinished: Boolean
    ): Result<Unit> = call {
        val response = api.updateProgress(
            episodeid,
            ProgressUpdateRequestDto(progressSeconds, isFinished)
        )
        if (!response.success) {
            throw IOException(response.error ?: "进度保存失败")
        }
    }

    // ---------- 收藏句子与刷句复习（/api/sentences/*） ----------

    override suspend fun getSentenceKeys(
        episodeid: String
    ): Result<com.wxkzd.yuanlu.domain.model.SentenceKeysResult> = callJsonError(
        forbiddenFallback = "请先登录后查看句子收藏"
    ) {
        val response = api.sentenceKeys(episodeid)
        val data = response.data
        if (!response.success || data == null) {
            throw IOException(response.message ?: "加载句子收藏状态失败")
        }
        data.toDomain()
    }

    override suspend fun toggleSentenceSave(
        episodeid: String,
        subtitleId: Int?,
        startTime: Double,
        endTime: Double,
        enText: String,
        zhText: String?,
        matchByRange: Boolean
    ): Result<com.wxkzd.yuanlu.domain.model.SentenceToggleResult> = callJsonError(
        forbiddenFallback = "句子本免费容量已满，升级会员解锁无限收藏"
    ) {
        val response = api.toggleSentence(
            com.wxkzd.yuanlu.data.remote.dto.ToggleSentenceRequestDto(
                episodeid = episodeid,
                subtitleId = subtitleId,
                startTime = startTime,
                endTime = endTime,
                enText = enText,
                zhText = zhText,
                matchByRange = if (matchByRange) true else null
            )
        )
        val data = response.data
        if (!response.success || data == null) {
            throw IOException(response.message ?: "收藏操作失败")
        }
        data.toDomain()
    }

    override suspend fun getSavedSentences(): Result<List<com.wxkzd.yuanlu.domain.model.SavedSentence>> =
        callJsonError(forbiddenFallback = "请先登录后查看句子本") {
            val response = api.listSentences()
            if (!response.success) {
                throw IOException(response.message ?: "加载句子本失败")
            }
            response.data.map { it.toDomain() }
        }

    override suspend fun updateSentenceMeta(
        id: Int,
        tags: List<String>,
        note: String?
    ): Result<com.wxkzd.yuanlu.domain.model.SavedSentence> = callJsonError(
        forbiddenFallback = "无权修改该句子"
    ) {
        val response = api.updateSentenceMeta(
            com.wxkzd.yuanlu.data.remote.dto.UpdateSentenceMetaRequestDto(
                id = id,
                tags = tags,
                note = note
            )
        )
        val data = response.data
        if (!response.success || data == null) {
            throw IOException(response.message ?: "保存标签与笔记失败")
        }
        data.toDomain()
    }

    override suspend fun submitSentenceReview(
        id: Int,
        quality: Int
    ): Result<com.wxkzd.yuanlu.domain.model.SentenceReviewOutcome> = callJsonError(
        forbiddenFallback = "无权打卡该句子"
    ) {
        val response = api.submitSentenceReview(
            com.wxkzd.yuanlu.data.remote.dto.SubmitSentenceReviewRequestDto(id = id, quality = quality)
        )
        val data = response.data
        if (!response.success || data == null) {
            throw IOException(response.message ?: "打卡失败，请重试")
        }
        data.toDomain(fallbackId = id)
    }

    override suspend fun deleteSentence(id: Int): Result<Unit> = callJsonError(
        forbiddenFallback = "无权删除该句子"
    ) {
        val response = api.deleteSentence(
            com.wxkzd.yuanlu.data.remote.dto.DeleteSentenceRequestDto(id = id)
        )
        if (!response.success) {
            throw IOException(response.message ?: response.error ?: "删除句子失败")
        }
    }

    // ---------- 收藏 ----------

    override suspend fun getFavorites(): Result<FavoritesBundle> = call {
        val response = api.userFavorites()
        val data = response.data
        if (!response.success || data == null) {
            throw IOException(response.message ?: "收藏加载失败")
        }
        data.toDomain()
    }

    override suspend fun checkPodcastFavorite(podcastid: String): Result<Boolean> =
        callFavoriteCheck { userid -> api.checkPodcastFavorite(podcastid, userid) }

    override suspend fun addPodcastFavorite(podcastid: String): Result<Unit> =
        callFavoriteMutation { userid -> api.addPodcastFavorite(podcastid, userid) }

    override suspend fun removePodcastFavorite(podcastid: String): Result<Unit> =
        callFavoriteMutation { userid -> api.removePodcastFavorite(podcastid, userid) }

    override suspend fun checkEpisodeFavorite(episodeid: String): Result<Boolean> =
        callFavoriteCheck { userid -> api.checkEpisodeFavorite(episodeid, userid) }

    override suspend fun addEpisodeFavorite(episodeid: String): Result<Unit> =
        callFavoriteMutation { userid -> api.addEpisodeFavorite(episodeid, userid) }

    override suspend fun removeEpisodeFavorite(episodeid: String): Result<Unit> =
        callFavoriteMutation { userid -> api.removeEpisodeFavorite(episodeid, userid) }

    // ---------- 收听历史 ----------

    override suspend fun getListeningHistory(
        page: Int,
        pageSize: Int,
        status: String
    ): Result<HistoryPage> = call {
        val response = api.userHistory(page = page, pageSize = pageSize, status = status)
        val data = response.data
        if (!response.success || data == null) {
            throw IOException(response.message ?: "收听历史加载失败")
        }
        data.toDomain()
    }
    // ---------- 学习路径 ----------

    override suspend fun getMyLearningPaths(): Result<List<LearningPathSummary>> = call {
        val response = api.myLearningPaths()
        if (!response.success) {
            throw IOException(response.message ?: "学习路径加载失败")
        }
        response.data.map { it.toDomain() }
    }

    override suspend fun getPublicLearningPaths(): Result<List<LearningPathSummary>> = call {
        val response = api.publicLearningPaths()
        if (!response.success) {
            throw IOException(response.message ?: "公开路径加载失败")
        }
        response.data.map { it.toDomain() }
    }

    override suspend fun createLearningPath(
        pathName: String,
        description: String?,
        isPublic: Boolean
    ): Result<Unit> = callPathMutation {
        api.createLearningPath(
            LearningPathUpsertRequestDto(
                pathName = pathName,
                description = description?.takeIf { it.isNotBlank() },
                isPublic = isPublic
            )
        )
    }

    override suspend fun getLearningPath(pathid: Int): Result<LearningPathDetail> = call {
        val response = api.learningPathDetail(pathid)
        val data = response.data
        if (!response.success || data == null) {
            throw IOException(response.message ?: "路径详情加载失败")
        }
        // isOwner = 创建者与当前登录用户比对（对齐 Web selectedPath.userid === currentUserId）
        val currentUserId = useridProvider()
        data.toDomain(isOwner = !data.userid.isNullOrEmpty() && data.userid == currentUserId)
    }

    override suspend fun updateLearningPath(
        pathid: Int,
        pathName: String,
        description: String?,
        isPublic: Boolean
    ): Result<Unit> = callPathMutation {
        api.updateLearningPath(
            pathid,
            LearningPathUpsertRequestDto(
                pathName = pathName,
                description = description?.takeIf { it.isNotBlank() },
                isPublic = isPublic
            )
        )
    }

    override suspend fun deleteLearningPath(pathid: Int): Result<Unit> =
        callPathMutation { api.deleteLearningPath(pathid) }

    override suspend fun addEpisodeToLearningPath(pathid: Int, episodeid: String): Result<Unit> =
        callPathMutation { api.addEpisodeToPath(pathid, AddEpisodeToPathRequestDto(episodeid)) }

    override suspend fun removeEpisodeFromLearningPath(pathid: Int, itemId: Int): Result<Unit> =
        callPathMutation { api.removeEpisodeFromPath(pathid, itemId) }

    override suspend fun searchEpisodesForPath(query: String): Result<List<PathEpisodeSearchItem>> =
        call {
            val response = api.searchEpisodesForPath(query)
            if (!response.success) {
                throw IOException(response.message ?: "剧集搜索失败")
            }
            response.data.map { it.toDomain() }
        }

    override suspend fun generateLearningPath(
        topic: String
    ): Result<com.wxkzd.yuanlu.domain.model.GeneratedLearningPath> = withContext(Dispatchers.IO) {
        try {
            val response = api.generateLearningPath(GenerateLearningPathRequestDto(topic = topic))
            val data = response.data
            if (response.success && data != null) {
                Result.Success(
                    com.wxkzd.yuanlu.domain.model.GeneratedLearningPath(
                        pathId = data.pathid,
                        pathName = data.pathName,
                        itemCount = data.itemCount
                    )
                )
            } else {
                Result.Error(600, response.message ?: "AI 生成失败，请稍后重试")
            }
        } catch (e: IOException) {
            Result.NetworkError
        } catch (e: HttpException) {
            val parsedMessage = parsePathErrorMessage(e)
            val fallback = when (e.code()) {
                401 -> "请先登录"
                403 -> "AI 生成学习路径为 PRO 会员专属功能"
                422 -> "未能匹配到足够剧集，换个主题或手动创建吧"
                429 -> "AI 生成过于频繁，请稍后再试"
                503 -> "AI 服务暂时不可用，请稍后重试"
                else -> "请求失败（${e.code()}）"
            }
            Result.Error(e.code(), parsedMessage ?: fallback)
        } catch (e: Exception) {
            Result.Error(600, e.message ?: "AI 生成失败")
        }
    }

    /**
     * 学习路径变更类端点统一走信封 { success, code, message }：
     * 业务失败（success=false）转 Error；HTTP 4xx 优先透传服务端 message（如 403 PATH_QUOTA_EXCEEDED）。
     */
    private suspend fun callPathMutation(
        block: suspend () -> LearningPathMutationResponseDto
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = block()
            if (response.success) {
                Result.Success(Unit)
            } else {
                Result.Error(600, response.message ?: "操作失败")
            }
        } catch (e: IOException) {
            Result.NetworkError
        } catch (e: HttpException) {
            val parsedMessage = parsePathErrorMessage(e)
            val fallback = when (e.code()) {
                401 -> "请先登录"
                403 -> "无权操作该路径"
                404 -> "路径不存在或已被删除"
                else -> "请求失败（${e.code()}）"
            }
            Result.Error(e.code(), parsedMessage ?: fallback)
        } catch (e: Exception) {
            Result.Error(600, e.message ?: "Unexpected error")
        }
    }

    private fun parsePathErrorMessage(e: HttpException): String? = runCatching {
        val raw = e.response()?.errorBody()?.string()?.takeIf { it.isNotBlank() } ?: return null
        val obj = Json.parseToJsonElement(raw).jsonObject
        val msg = (obj["message"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?: (obj["error"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        msg?.takeIf { it.isNotBlank() }
    }.getOrNull()


    /** 收藏三件套（find-unique/insert/delete）都以 userid 为请求参数，未登录统一拦截 */
    private suspend fun requireUserid(): String =
        useridProvider() ?: throw FavoriteUnauthorizedException()

    private suspend fun callFavoriteCheck(
        block: suspend (userid: String) -> FavoriteMutationDto
    ): Result<Boolean> = call { block(requireUserid()).success }

    private suspend fun callFavoriteMutation(
        block: suspend (userid: String) -> FavoriteMutationDto
    ): Result<Unit> = call {
        val response = block(requireUserid())
        if (!response.success) {
            throw IOException(response.message ?: "操作失败")
        }
    }

    private suspend fun <T> call(block: suspend () -> T): Result<T> =
        withContext(Dispatchers.IO) {
            try {
                Result.Success(block())
            } catch (e: IOException) {
                Result.NetworkError
            } catch (e: HttpException) {
                val raw = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
                val serverMsg = extractJsonErrorMessage(raw)
                val serverCode = extractJsonErrorCode(raw)
                val fallback = when (e.code()) {
                    401 -> "请先登录"
                    403 -> "今日免费翻译次数已用完，升级会员解锁无限查询"
                    else -> "请求失败（${e.code()}）"
                }
                Result.Error(e.code(), serverMsg ?: fallback, serverCode)
            } catch (e: FavoriteUnauthorizedException) {
                Result.Error(401, "请先登录后收藏")
            } catch (e: Exception) {
                Log.w(TAG, "repository call failed: ${e.javaClass.simpleName}: ${e.message}")
                Result.Error(600, e.message ?: "Unexpected error")
            } catch (t: Throwable) {
                // Error/ linkage 类崩溃（Exception 捕不住）也不能让调用方拿到假成功
                Log.e(TAG, "repository call crashed", t)
                Result.Error(600, t.message ?: "Unexpected error")
            }
        }

    private companion object {
        const val TAG = "ContentRepository"
    }
}

/** 本地无 userid（JWT 缺失/未登录）时收藏接口的统一信号 */
private class FavoriteUnauthorizedException : Exception("unauthorized")
