package com.santra.skor.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.santra.domain.DemoData
import com.santra.skor.data.local.FavoriteDao
import com.santra.skor.data.local.LeaguePrefDao
import com.santra.skor.data.local.NoticeDao
import com.santra.skor.data.local.PayloadDao
import com.santra.skor.data.local.SantraDatabase
import com.santra.skor.data.local.SettingsStore
import com.santra.skor.data.remote.DemoSource
import com.santra.skor.data.remote.HttpSource
import com.santra.skor.data.remote.SantraApi
import com.santra.skor.data.remote.ServerInterceptor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun scope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(ExperimentalSerializationApi::class)
    @Provides
    @Singleton
    fun json(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    @Provides
    @Singleton
    fun dataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("santra") }

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): SantraDatabase =
        Room.databaseBuilder(context, SantraDatabase::class.java, "santra.db").build()

    @Provides
    fun payloads(db: SantraDatabase): PayloadDao = db.payloads()

    @Provides
    fun leaguePrefs(db: SantraDatabase): LeaguePrefDao = db.leaguePrefs()

    @Provides
    fun favorites(db: SantraDatabase): FavoriteDao = db.favorites()

    @Provides
    fun notices(db: SantraDatabase): NoticeDao = db.notices()

    @Provides
    @Singleton
    fun okHttp(settings: SettingsStore): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        // Araya giren kod OkHttp'nin kendi iş parçacığında çalışır; ana iş parçacığı beklemez.
        .addInterceptor(ServerInterceptor { runBlocking { settings.settings.first().serverUrl } })
        .build()

    @Provides
    @Singleton
    fun api(client: OkHttpClient, json: Json): SantraApi = Retrofit.Builder()
        .baseUrl("https://sunucu.invalid/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(SantraApi::class.java)

    @Provides
    @Singleton
    fun httpSource(api: SantraApi) = HttpSource(api)

    @Provides
    @Singleton
    fun demoSource() = DemoSource(DemoData(ZoneId.systemDefault()))
}
