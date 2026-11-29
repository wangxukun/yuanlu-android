package com.wxkzd.yuanlu.core.update

import com.wxkzd.yuanlu.core.network.ApiResponse
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query

@Serializable
data class AppVersionReleaseDto(
    val platform: String = "android",
    val latestVersionCode: Int = 0,
    val latestVersionName: String = "",
    val minSupportedVersionCode: Int = 1,
    val forceUpdate: Boolean = false,
    val releaseNotes: String = "",
    val apkUrl: String = "",
    val sha256: String = "",
    val fileSizeBytes: Long = 0L,
    val publishedAt: String? = null
) {
    fun toDomain(): AppVersionRelease = AppVersionRelease(
        latestVersionCode = latestVersionCode,
        latestVersionName = latestVersionName,
        minSupportedVersionCode = minSupportedVersionCode,
        forceUpdate = forceUpdate,
        releaseNotes = releaseNotes,
        apkUrl = apkUrl,
        sha256 = sha256,
        fileSizeBytes = fileSizeBytes,
        publishedAt = publishedAt
    )
}

interface AppUpdateApi {
    @GET("api/mobile/v1/app/version")
    suspend fun getLatestVersion(
        @Query("platform") platform: String = "android",
        @Query("currentVersionCode") currentVersionCode: Int
    ): ApiResponse<AppVersionReleaseDto>
}
