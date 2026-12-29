package com.mateof.tfmtv.di

import android.content.Context
import android.util.Log
import com.mateof.tfmtv.BuildConfig
import com.mateof.tfmtv.data.api.AuthApi
import com.mateof.tfmtv.data.api.ChannelsApi
import com.mateof.tfmtv.data.api.FilesApi
import com.mateof.tfmtv.data.api.LibraryApi
import com.mateof.tfmtv.data.api.SearchApi
import com.mateof.tfmtv.data.api.SystemApi
import com.mateof.tfmtv.data.net.ApiKeyInterceptor
import com.mateof.tfmtv.data.net.HostSelectionInterceptor
import com.mateof.tfmtv.playback.segments.SegmentRepository
import com.mateof.tfmtv.playback.segments.SegmentSource
import com.mateof.tfmtv.playback.segments.TheIntroDbSource
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
        encodeDefaults = true
    }

    @Provides
    @Singleton
    fun provideOkHttp(
        hostSelection: HostSelectionInterceptor,
        apiKey: ApiKeyInterceptor
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(hostSelection)
        .addInterceptor(apiKey)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        // Placeholder; HostSelectionInterceptor rewrites every request
        // to the configured server.
        .baseUrl("http://placeholder.invalid/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides @Singleton fun provideSystemApi(r: Retrofit): SystemApi = r.create(SystemApi::class.java)
    @Provides @Singleton fun provideAuthApi(r: Retrofit): AuthApi = r.create(AuthApi::class.java)
    @Provides @Singleton fun provideWebAuthApi(r: Retrofit): com.mateof.tfmtv.data.api.WebAuthApi = r.create(com.mateof.tfmtv.data.api.WebAuthApi::class.java)
    @Provides @Singleton fun provideChannelsApi(r: Retrofit): ChannelsApi = r.create(ChannelsApi::class.java)
    @Provides @Singleton fun provideFilesApi(r: Retrofit): FilesApi = r.create(FilesApi::class.java)
    @Provides @Singleton fun provideSearchApi(r: Retrofit): SearchApi = r.create(SearchApi::class.java)
    @Provides @Singleton fun provideLibraryApi(r: Retrofit): LibraryApi = r.create(LibraryApi::class.java)

    @Provides
    @Singleton
    fun provideSegmentSource(json: Json): SegmentSource =
        TheIntroDbSource.create(json, userAgent = "TFM-TV/${BuildConfig.VERSION_NAME}")

    @Provides
    @Singleton
    fun provideSegmentRepository(@ApplicationContext context: Context, source: SegmentSource, json: Json): SegmentRepository =
        SegmentRepository(source, context.cacheDir.resolve("segments.json"), json, onFailure = {
            Log.w("SegmentRepository", "Segments: ${it.message}")
        })
}
