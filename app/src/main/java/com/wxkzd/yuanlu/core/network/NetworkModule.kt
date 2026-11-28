package com.wxkzd.yuanlu.core.network

import com.wxkzd.yuanlu.BuildConfig
import com.wxkzd.yuanlu.core.auth.AuthInterceptor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(authInterceptor: AuthInterceptor): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            // AI 精讲首次生成（30-60s）与双语 A5 PDF 渲染耗时较长，定向放宽读超时
            .addInterceptor { chain ->
                val request = chain.request()
                val path = request.url.encodedPath
                val adjustedChain = when {
                    path.endsWith("/api/episode/deep-dive") ->
                        chain.withReadTimeout(120, TimeUnit.SECONDS)
                    path.endsWith("/api/episode/transcript-pdf") ->
                        chain.withReadTimeout(90, TimeUnit.SECONDS)
                    else -> chain
                }
                adjustedChain.proceed(request)
            }
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)

        // 日志分级：仅 debug 构建打印完整请求/响应体（含 Authorization 头），release 关闭防泄漏
        if (BuildConfig.DEBUG) {
            builder.addInterceptor(HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BODY
            })
        }

        return builder.build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient, json: Json): Retrofit {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }
}
