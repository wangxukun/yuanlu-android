package com.wxkzd.yuanlu.data.repository

import android.util.Log
import com.wxkzd.yuanlu.core.auth.TokenStore
import com.wxkzd.yuanlu.core.network.Result
import com.wxkzd.yuanlu.data.remote.ContentApi
import com.wxkzd.yuanlu.data.remote.dto.CommentDto
import com.wxkzd.yuanlu.data.remote.dto.CreateCommentRequestDto
import com.wxkzd.yuanlu.data.remote.dto.FavoriteMutationDto
import com.wxkzd.yuanlu.data.remote.dto.AddEpisodeToPathRequestDto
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
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContentRepositoryImpl @Inject constructor(
    private val api: ContentApi,
    private val tokenStore: TokenStore
) : ContentRepository {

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
                val response = api.lookupWord(word)
                val data = response.data
                if (response.success && data != null) {
                    Result.Success(data.toDomain())
                } else {
                    Result.Error(600, response.message ?: response.error ?: "暂无词典数据")
                }
            } catch (e: IOException) {
                Result.NetworkError
            } catch (e: HttpException) {
                val message = when (e.code()) {
                    401 -> "请先登录"
                    403 -> "今日 30 次免费词典查询已用完，升级会员解锁无限查询！"
                    429 -> "查询过于频繁，请明天再试"
                    else -> "词典查询失败（${e.code()}）"
                }
                Result.Error(e.code(), message)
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
                val message = when (e.code()) {
                    400 -> "该单词已在生词本中"
                    401 -> "请先登录后再保存生词"
                    403 -> "生词本配额已满，升级会员解锁无限生词本"
                    else -> "保存失败（${e.code()}）"
                }
                Result.Error(e.code(), message)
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
        val currentUserId = tokenStore.getUserid()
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

    /**
     * 学习路径变更类端点统一走信封 { success, message }：
     * 业务失败（success=false）转 Error；不复用 [call]——其 403 文案是翻译配额专用的。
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
            val message = when (e.code()) {
                401 -> "请先登录"
                403 -> "无权操作该路径"
                404 -> "路径不存在或已被删除"
                else -> "请求失败（${e.code()}）"
            }
            Result.Error(e.code(), message)
        } catch (e: Exception) {
            Result.Error(600, e.message ?: "Unexpected error")
        }
    }


    /** 收藏三件套（find-unique/insert/delete）都以 userid 为请求参数，未登录统一拦截 */
    private suspend fun requireUserid(): String =
        tokenStore.getUserid() ?: throw FavoriteUnauthorizedException()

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
                val message = when (e.code()) {
                    401 -> "请先登录"
                    403 -> "今日免费翻译次数已用完，升级会员解锁无限查询"
                    else -> "请求失败（${e.code()}）"
                }
                Result.Error(e.code(), message)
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
