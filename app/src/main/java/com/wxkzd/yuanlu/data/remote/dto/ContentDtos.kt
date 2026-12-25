package com.wxkzd.yuanlu.data.remote.dto

import com.wxkzd.yuanlu.domain.model.ChannelData
import com.wxkzd.yuanlu.domain.model.ChannelSummary
import com.wxkzd.yuanlu.domain.model.DeepDiveContent
import com.wxkzd.yuanlu.domain.model.DeepDiveQuizItem
import com.wxkzd.yuanlu.domain.model.DeepDiveResult
import com.wxkzd.yuanlu.domain.model.DeepDiveSentenceItem
import com.wxkzd.yuanlu.domain.model.DeepDiveShadowingItem
import com.wxkzd.yuanlu.domain.model.DeepDiveVocabularyItem
import com.wxkzd.yuanlu.domain.model.TranscriptPreview
import com.wxkzd.yuanlu.domain.model.TranscriptPreviewLine
import com.wxkzd.yuanlu.domain.model.Episode
import com.wxkzd.yuanlu.domain.model.EpisodePage
import com.wxkzd.yuanlu.domain.model.Podcast
import com.wxkzd.yuanlu.domain.model.PodcastDetail
import com.wxkzd.yuanlu.domain.model.Subtitle
import com.wxkzd.yuanlu.domain.model.SubtitleBundle
import com.wxkzd.yuanlu.domain.model.SubtitleWord
import com.wxkzd.yuanlu.domain.model.Tag
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * DTO 与后端 Next.js 路由的 JSON 一一映射（字段名保持原样）。
 * 后端部分接口返回裸数组、部分返回 { success, data } 信封：
 * - 裸数组端点直接用 List<XxxDto> / XxxDto 建模
 * - 信封端点复用 ApiResponse<T>
 * Json 配置了 ignoreUnknownKeys，多余字段自动忽略。
 */

@Serializable
data class TagDto(
    val id: Int,
    val name: String
) {
    fun toDomain() = Tag(id, name)
}

@Serializable
data class SubtitleWordDto(
    val word: String = "",
    val start: Double = 0.0,
    val end: Double = 0.0
) {
    fun toDomain() = SubtitleWord(word, start, end)
}

@Serializable
data class SubtitleDto(
    val id: Int = 0,
    val start: Double = 0.0,
    val end: Double = 0.0,
    val speaker: String? = null,
    val textEn: String = "",
    val textCn: String? = null,
    val words: List<SubtitleWordDto>? = null
) {
    fun toDomain() = Subtitle(
        id = id,
        textEn = textEn,
        textCn = textCn,
        start = start,
        end = end,
        speaker = speaker,
        words = words?.map { it.toDomain() }
    )
}

/** /api/episode/subtitles 的响应：信封外多一个 audioUrl（登录后签发的 OSS 直链） */
@Serializable
data class SubtitlesResponseDto(
    val success: Boolean = true,
    val data: List<SubtitleDto> = emptyList(),
    val audioUrl: String? = null
)

@Serializable
data class PodcastRefDto(
    val podcastid: String = "",
    val title: String? = null
)

@Serializable
data class EpisodeUserStateDto(
    /** 后端 Prisma Float，保留 3 位小数（如 123.456）——必须是 Double，Int 会解析失败 */
    val progressSeconds: Double? = null,
    val isFinished: Boolean? = null,
    val lastListenAt: String? = null,
    val isFavorited: Boolean? = null
)

@Serializable
data class EpisodeDto(
    val episodeid: String = "",
    val title: String = "",
    val description: String? = null,
    val coverUrl: String? = null,
    val coverFileName: String? = null,
    val audioUrl: String? = null,
    val audioFileName: String? = null,
    val duration: Int? = null,
    val playCount: Int? = null,
    val publishAt: String? = null,
    val status: String? = null,
    val isExclusive: Boolean? = null,
    val isCommentEnabled: Boolean? = null,
    val difficulty: String? = null,
    val podcastid: String? = null,
    val podcast: PodcastRefDto? = null,
    val tags: List<TagDto>? = null,
    val isFavorited: Boolean? = null,
    val progressSeconds: Double? = null,
    val isFinished: Boolean? = null,
    val userState: EpisodeUserStateDto? = null
) {
    fun toDomain() = Episode(
        episodeid = episodeid,
        title = title,
        description = description,
        coverUrl = coverUrl,
        audioUrl = audioUrl,
        duration = duration ?: 0,
        playCount = playCount ?: 0,
        publishAt = publishAt,
        status = status,
        isExclusive = isExclusive ?: false,
        isCommentEnabled = isCommentEnabled ?: true,
        difficulty = difficulty,
        podcastid = podcastid ?: podcast?.podcastid,
        podcastTitle = podcast?.title,
        tags = tags.orEmpty().map { it.toDomain() },
        isFavorited = isFavorited ?: userState?.isFavorited ?: false,
        progressSeconds = (progressSeconds ?: userState?.progressSeconds ?: 0.0).toInt(),
        isFinished = isFinished ?: userState?.isFinished ?: false
    )
}

@Serializable
data class PodcastDto(
    val podcastid: String = "",
    val title: String = "",
    val coverUrl: String? = null,
    val coverFileName: String? = null,
    val description: String? = null,
    val platform: String? = null,
    val isEditorPick: Boolean? = null,
    val followerCount: Int? = null,
    val totalPlays: Int? = null,
    val episodeCount: Int? = null,
    val createAt: String? = null,
    val tags: List<TagDto>? = null
) {
    fun toDomain() = Podcast(
        podcastid = podcastid,
        title = title,
        coverUrl = coverUrl,
        description = description,
        platform = platform,
        isEditorPick = isEditorPick ?: false,
        followerCount = followerCount ?: 0,
        totalPlays = totalPlays ?: 0,
        episodeCount = episodeCount ?: 0,
        createAt = createAt,
        tags = tags.orEmpty().map { it.toDomain() }
    )
}

/** /api/podcast/detail 返回播客字段 + episode[] + channelPodcasts[] 的扁平结构 */
@Serializable
data class PodcastDetailDto(
    val podcastid: String = "",
    val title: String = "",
    val coverUrl: String? = null,
    val coverFileName: String? = null,
    val description: String? = null,
    val platform: String? = null,
    val isEditorPick: Boolean? = null,
    val followerCount: Int? = null,
    val totalPlays: Int? = null,
    val tags: List<TagDto>? = null,
    val isFavorited: Boolean? = null,
    val channelPodcasts: List<PodcastDto>? = null,
    /** 全量剧集数组（后端字段名为单数 episode），coverUrl 已签名 */
    val episode: List<EpisodeDto>? = null
) {
    fun toDomain() = PodcastDetail(
        podcast = PodcastDto(
            podcastid = podcastid,
            title = title,
            coverUrl = coverUrl,
            description = description,
            platform = platform,
            isEditorPick = isEditorPick,
            followerCount = followerCount,
            totalPlays = totalPlays,
            tags = tags
        ).toDomain(),
        isFavorited = isFavorited ?: false,
        channelPodcasts = channelPodcasts.orEmpty().map { it.toDomain() },
        episodes = episode.orEmpty().map { it.toDomain() }
    )
}

/** /api/episode/list-by-podcastid 的 data 部分 */
@Serializable
data class EpisodePageDto(
    val episodes: List<EpisodeDto> = emptyList(),
    val total: Int = 0,
    val hasMore: Boolean = false
) {
    fun toDomain() = EpisodePage(
        episodes = episodes.map { it.toDomain() },
        total = total,
        hasMore = hasMore
    )
}

/** /api/channels 的 data 项（服务端聚合排序、品牌横幅或代表封面与集数） */
@Serializable
data class ChannelSummaryDto(
    val name: String = "",
    val coverUrl: String? = null,
    val podcastCount: Int = 0,
    val episodeCount: Int = 0,
    val totalPlays: Int = 0
) {
    fun toDomain() = ChannelSummary(
        name = name,
        coverUrl = coverUrl,
        podcastCount = podcastCount,
        episodeCount = episodeCount,
        totalPlays = totalPlays
    )
}

/** /api/channel/[name] 的 data 部分 */
@Serializable
data class ChannelDataDto(
    val platformName: String = "",
    val podcastCount: Int = 0,
    val topShows: List<PodcastDto> = emptyList(),
    val topEpisodes: List<EpisodeDto> = emptyList()
) {
    fun toDomain() = ChannelData(
        platformName = platformName,
        podcastCount = podcastCount,
        topShows = topShows.map { it.toDomain() },
        topEpisodes = topEpisodes.map { it.toDomain() }
    )
}

fun SubtitlesResponseDto.toBundle() = SubtitleBundle(
    subtitles = data.map { it.toDomain() },
    audioUrl = audioUrl
)

/** GET /api/episode/download：{ success, downloadUrl, error? } */
@Serializable
data class EpisodeDownloadResponseDto(
    val success: Boolean = false,
    val downloadUrl: String? = null,
    val error: String? = null
)

/** GET /api/episode/transcript-preview */
@Serializable
data class TranscriptPreviewLineDto(
    val textEn: String = "",
    val textCn: String? = null
)

@Serializable
data class TranscriptPreviewDataDto(
    val podcastTitle: String = "远路播客",
    val episodeTitle: String = "",
    val coverUrl: String? = null,
    val subtitles: List<TranscriptPreviewLineDto> = emptyList(),
    val totalSubtitles: Int = 0
) {
    fun toDomain() = TranscriptPreview(
        podcastTitle = podcastTitle.ifBlank { "远路播客" },
        episodeTitle = episodeTitle,
        coverUrl = coverUrl,
        subtitles = subtitles.map { TranscriptPreviewLine(it.textEn, it.textCn) },
        totalSubtitles = totalSubtitles
    )
}

@Serializable
data class TranscriptPreviewResponseDto(
    val success: Boolean = false,
    val data: TranscriptPreviewDataDto? = null,
    val error: String? = null
)

/** GET /api/episode/deep-dive?probe=1 与完整生成响应 */
@Serializable
data class DeepDiveVocabularyDto(
    val word: String = "",
    val phonetic: String? = null,
    val meaning: String = "",
    val reason: String? = null
)

@Serializable
data class DeepDiveSentenceSourceDto(
    val subtitleId: Int? = null,
    val startTime: Double = 0.0,
    val endTime: Double = 0.0
) {
    fun toDomain() = com.wxkzd.yuanlu.domain.model.DeepDiveSentenceSource(
        subtitleId = subtitleId,
        startTime = startTime,
        endTime = endTime
    )
}

@Serializable
data class DeepDiveSentenceDto(
    val text: String = "",
    val analysis: String = "",
    val translation: String? = null,
    val source: DeepDiveSentenceSourceDto? = null
)

@Serializable
data class DeepDiveShadowingDto(
    val text: String = "",
    val reason: String? = null,
    val translation: String? = null,
    val source: DeepDiveSentenceSourceDto? = null
)

@Serializable
data class DeepDiveQuizDto(
    val question: String = "",
    val options: List<String> = emptyList(),
    val answer: Int = 0,
    val explanation: String? = null
)

@Serializable
data class DeepDiveContentDto(
    val vocabulary: List<DeepDiveVocabularyDto> = emptyList(),
    val sentences: List<DeepDiveSentenceDto> = emptyList(),
    val shadowing: List<DeepDiveShadowingDto> = emptyList(),
    val quiz: List<DeepDiveQuizDto> = emptyList()
) {
    fun toDomain() = DeepDiveContent(
        vocabulary = vocabulary.map { DeepDiveVocabularyItem(it.word, it.phonetic, it.meaning, it.reason) },
        sentences = sentences.map {
            DeepDiveSentenceItem(
                text = it.text,
                analysis = it.analysis,
                translation = it.translation?.takeIf { t -> t.isNotBlank() },
                source = it.source?.toDomain()
            )
        },
        shadowing = shadowing.map {
            DeepDiveShadowingItem(
                text = it.text,
                reason = it.reason,
                translation = it.translation?.takeIf { t -> t.isNotBlank() },
                source = it.source?.toDomain()
            )
        },
        quiz = quiz.map { DeepDiveQuizItem(it.question, it.options, it.answer, it.explanation) }
    )
}

@Serializable
data class DeepDivePayloadDto(
    val cached: Boolean = false,
    val content: DeepDiveContentDto? = null
)

@Serializable
data class DeepDiveResponseDto(
    val success: Boolean = false,
    val data: DeepDivePayloadDto? = null,
    val code: String? = null,
    val message: String? = null,
    val error: String? = null
) {
    fun toResultOrNull(): DeepDiveResult? = data?.content?.let {
        DeepDiveResult(content = it.toDomain(), cached = data.cached)
    }
}

// ---------- 词典与生词（精听查词，M4 前置 V） ----------

/** GET /api/dict/{word}：信封 { success, data: DictEntryDto, message? }（配额拦截时 403 + message） */
@Serializable
data class DictResponseDto(
    val success: Boolean = false,
    val data: DictEntryDto? = null,
    val message: String? = null,
    val error: String? = null,
    val code: Int? = null
)

@Serializable
data class DictEntryDto(
    val word: String = "",
    val phonetics: DictPhoneticsDto? = null,
    @SerialName("audio_urls") val audioUrls: DictAudioUrlsDto? = null,
    val definitions: List<DictDefinitionDto> = emptyList(),
    val etymology: DictEtymologyDto? = null
) {
    fun toDomain() = com.wxkzd.yuanlu.domain.model.DictEntry(
        word = word,
        phoneticsUk = phonetics?.uk?.takeIf { it.isNotBlank() },
        phoneticsUs = phonetics?.us?.takeIf { it.isNotBlank() },
        audioUk = audioUrls?.uk?.takeIf { it.isNotBlank() },
        audioUs = audioUrls?.us?.takeIf { it.isNotBlank() },
        definitions = definitions.map { it.toDomain() },
        etymology = etymology?.takeIf { it.prefix != null || it.root != null || it.suffix != null || !it.breakdown.isNullOrBlank() || !it.mnemonic.isNullOrBlank() }?.toDomain()
    )
}

@Serializable
data class DictPhoneticsDto(val uk: String? = null, val us: String? = null)

@Serializable
data class DictAudioUrlsDto(val uk: String? = null, val us: String? = null)

@Serializable
data class DictDefinitionDto(
    val pos: String? = null,
    @SerialName("meaning_cn") val meaningCn: String? = null,
    @SerialName("meaning_en") val meaningEn: String? = null
) {
    fun toDomain() = com.wxkzd.yuanlu.domain.model.DictDefinition(
        pos = pos ?: "",
        meaningCn = meaningCn ?: "",
        meaningEn = meaningEn?.takeIf { it.isNotBlank() }
    )
}

@Serializable
data class DictEtymologyDto(
    val prefix: String? = null,
    val root: String? = null,
    val suffix: String? = null,
    val breakdown: String? = null,
    val mnemonic: String? = null
) {
    fun toDomain() = com.wxkzd.yuanlu.domain.model.DictEtymology(prefix, root, suffix, breakdown, mnemonic)
}

/** POST /api/vocabulary/add 请求体（字段对齐 Web handleSaveVocabulary） */
@Serializable
data class VocabularyAddRequestDto(
    val word: String,
    val definition: String,
    val contextSentence: String,
    val translation: String,
    val episodeid: String,
    val timestamp: Int,
    val speakUrl: String,
    val dictUrl: String = "",
    val webUrl: String = "",
    val mobileUrl: String = ""
)

/** 裸 { success } 或 { success:false, message }（400=已在生词本 403=配额） */
@Serializable
data class VocabularyAddResponseDto(
    val success: Boolean = false,
    val message: String? = null
)

/** GET /api/vocabulary/words：信封 { success, data: string[] } */
@Serializable
data class VocabularyWordsResponseDto(
    val success: Boolean = false,
    val data: List<String> = emptyList(),
    val message: String? = null
)

// ---------- 生词本（列表管理与卡片复习，对齐 Web /library/vocabulary） ----------

/** GET /api/vocabulary/all：信封 { success, data: VocabularyItemDto[] }（需登录） */
@Serializable
data class VocabularyAllResponseDto(
    val success: Boolean = false,
    val data: List<VocabularyItemDto> = emptyList(),
    val message: String? = null
)

/** 生词条目：字典段 + SRS 状态（proficiency/status/nextReviewAt）+ 词典富数据 dictData */
@Serializable
data class VocabularyItemDto(
    val vocabularyid: Int = 0,
    val word: String = "",
    val definition: String? = null,
    val translation: String? = null,
    val contextSentence: String? = null,
    val proficiency: Int = 0,
    val status: String = "LEARNING",
    val nextReviewAt: String? = null,
    val addedDate: String? = null,
    val speakUrl: String? = null,
    val webUrl: String? = null,
    val timestamp: Int? = null,
    val episodeid: String? = null,
    val episodeTitle: String? = null,
    val dictData: DictEntryDto? = null
) {
    fun toDomain() = com.wxkzd.yuanlu.domain.model.VocabularyItem(
        vocabularyid = vocabularyid,
        word = word,
        definition = definition?.takeIf { it.isNotBlank() },
        translation = translation?.takeIf { it.isNotBlank() },
        contextSentence = contextSentence?.takeIf { it.isNotBlank() },
        proficiency = proficiency,
        status = status,
        nextReviewAt = nextReviewAt,
        addedDate = addedDate,
        speakUrl = speakUrl?.takeIf { it.isNotBlank() },
        webUrl = webUrl?.takeIf { it.isNotBlank() },
        timestamp = timestamp,
        episodeid = episodeid?.takeIf { it.isNotBlank() },
        episodeTitle = episodeTitle?.takeIf { it.isNotBlank() },
        dictEntry = dictData?.toDomain()
    )
}

/** POST /api/vocabulary/delete 请求体 */
@Serializable
data class VocabularyDeleteRequestDto(val vocabularyid: Int)

/** 裸 { success } 或错误 { message }（404=不存在 403=无权） */
@Serializable
data class VocabularyDeleteResponseDto(
    val success: Boolean = false,
    val message: String? = null
)

/** POST /api/vocabulary/review 请求体（quality: 0=忘记 1=模糊 2=认识 3=简单） */
@Serializable
data class VocabularyReviewRequestDto(
    val vocabularyid: Int,
    val quality: Int
)

/** 信封 { success, message, data }：data 含 SRS 更新后的熟练度与下次复习时间 */
@Serializable
data class VocabularyReviewResponseDto(
    val success: Boolean = false,
    val message: String? = null,
    val data: VocabularyReviewResultDto? = null
)

@Serializable
data class VocabularyReviewResultDto(
    val vocabularyid: Int = 0,
    val nextReviewAt: String? = null,
    val proficiency: Int = 0,
    val daysAdded: Int = 0
)

/** POST /api/vocabulary/status 请求体（LEARNING <-> MASTERED） */
@Serializable
data class VocabularyStatusRequestDto(
    val vocabularyid: Int,
    val status: String
)

/** 信封 { success, message, data: { vocabularyid, status } } */
@Serializable
data class VocabularyStatusResponseDto(
    val success: Boolean = false,
    val message: String? = null,
    val data: VocabularyStatusResultDto? = null
)

@Serializable
data class VocabularyStatusResultDto(
    val vocabularyid: Int = 0,
    val status: String = "LEARNING"
)

// ---------- 播放进度上报（M4 历史联动前置） ----------

/** PATCH /api/episode/{id}/progress 请求体（对齐 Web useSaveProgress） */
@Serializable
data class ProgressUpdateRequestDto(
    val progressSeconds: Float,
    val isFinished: Boolean
)
