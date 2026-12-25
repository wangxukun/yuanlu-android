package com.wxkzd.yuanlu.data.remote.dto

import com.wxkzd.yuanlu.domain.model.SavedSentence
import com.wxkzd.yuanlu.domain.model.SentenceKeysResult
import com.wxkzd.yuanlu.domain.model.SentenceReviewOutcome
import com.wxkzd.yuanlu.domain.model.SentenceToggleResult
import kotlinx.serialization.Serializable

@Serializable
data class SavedSentenceDto(
    val id: Int,
    val episodeid: String = "",
    val episodeTitle: String = "",
    val podcastTitle: String? = null,
    val subtitleId: Int? = null,
    val startTime: Double = 0.0,
    val endTime: Double = 0.0,
    val enText: String = "",
    val zhText: String? = null,
    val note: String? = null,
    val tags: List<String> = emptyList(),
    val proficiency: Int = 0,
    val nextReviewAt: String? = null,
    val createAt: String = "",
    val updateAt: String = "",
    val clipAudioUrl: String? = null,
    val clipOffset: Double? = null,
    val clipDuration: Double? = null
) {
    fun toDomain() = SavedSentence(
        id = id,
        episodeid = episodeid,
        episodeTitle = episodeTitle,
        podcastTitle = podcastTitle,
        subtitleId = subtitleId,
        startTime = startTime,
        endTime = endTime,
        enText = enText,
        zhText = zhText,
        note = note,
        tags = tags,
        proficiency = proficiency,
        nextReviewAt = nextReviewAt,
        createAt = createAt,
        updateAt = updateAt,
        clipAudioUrl = clipAudioUrl,
        clipOffset = clipOffset,
        clipDuration = clipDuration
    )
}

@Serializable
data class SentenceListResponseDto(
    val success: Boolean = false,
    val message: String? = null,
    val data: List<SavedSentenceDto> = emptyList()
)

@Serializable
data class SentenceKeysRangeDto(
    val startTime: Double = 0.0,
    val endTime: Double = 0.0,
    val enText: String = ""
)

@Serializable
data class SentenceKeysDataDto(
    val subtitleIds: List<Int> = emptyList(),
    val ranges: List<SentenceKeysRangeDto> = emptyList(),
    val allTags: List<String> = emptyList()
) {
    fun toDomain() = SentenceKeysResult(
        subtitleIds = subtitleIds.toSet(),
        ranges = ranges.map {
            com.wxkzd.yuanlu.domain.model.SavedSentenceRange(
                startTime = it.startTime,
                endTime = it.endTime,
                enText = it.enText
            )
        },
        allTags = allTags
    )
}

@Serializable
data class SentenceKeysResponseDto(
    val success: Boolean = false,
    val message: String? = null,
    val data: SentenceKeysDataDto? = null
)

@Serializable
data class ToggleSentenceRequestDto(
    val episodeid: String,
    val subtitleId: Int? = null,
    val startTime: Double,
    val endTime: Double,
    val enText: String,
    val zhText: String? = null,
    val matchByRange: Boolean? = null
)

@Serializable
data class ToggleSentenceDataDto(
    val saved: Boolean = false,
    val sentence: SavedSentenceDto? = null,
    val quotaExceeded: Boolean = false,
    val totalCount: Int? = null,
    val limit: Int? = null
) {
    fun toDomain() = SentenceToggleResult(
        saved = saved,
        sentence = sentence?.toDomain(),
        quotaExceeded = quotaExceeded,
        totalCount = totalCount,
        limit = limit
    )
}

@Serializable
data class ToggleSentenceResponseDto(
    val success: Boolean = false,
    val code: String? = null,
    val message: String? = null,
    val data: ToggleSentenceDataDto? = null
)

@Serializable
data class UpdateSentenceMetaRequestDto(
    val id: Int,
    val tags: List<String>? = null,
    val note: String? = null
)

@Serializable
data class UpdateSentenceMetaResponseDto(
    val success: Boolean = false,
    val message: String? = null,
    val data: SavedSentenceDto? = null
)

@Serializable
data class SubmitSentenceReviewRequestDto(
    val id: Int,
    val quality: Int
)

@Serializable
data class SentenceReviewDataDto(
    val id: Int = 0,
    val proficiency: Int = 0,
    val nextReviewAt: String? = null,
    val daysAdded: Int = 0
) {
    fun toDomain(fallbackId: Int) = SentenceReviewOutcome(
        id = if (id > 0) id else fallbackId,
        proficiency = proficiency,
        nextReviewAt = nextReviewAt,
        daysAdded = daysAdded
    )
}

@Serializable
data class SentenceReviewResponseDto(
    val success: Boolean = false,
    val message: String? = null,
    val data: SentenceReviewDataDto? = null
)

@Serializable
data class DeleteSentenceRequestDto(
    val id: Int
)

@Serializable
data class SentenceSimpleResponseDto(
    val success: Boolean = false,
    val message: String? = null,
    val error: String? = null
)
