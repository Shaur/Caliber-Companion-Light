package org.home.ccl

import android.content.Context
import androidx.room.Room
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.home.ccl.core.security.CredentialStore
import org.home.ccl.data.api.InMemoryCookieJar
import org.home.ccl.data.auth.SessionManager
import org.home.ccl.data.epub.EpubReaderRepository
import org.home.ccl.data.local.AppDatabase
import org.home.ccl.data.local.EpubProgressRepository
import org.home.ccl.data.local.SettingsStore
import org.home.ccl.data.repository.BookFileRepositoryImpl
import org.home.ccl.data.repository.CatalogRepositoryImpl
import org.home.ccl.data.sync.KoSyncClient
import org.home.ccl.data.sync.ReadingProgressRepository
import org.home.ccl.data.sync.WorkManagerProgressSyncScheduler

class AppContainer(
    context: Context,
) {
    private val cookieJar = InMemoryCookieJar()

    val settingsStore = SettingsStore(context.applicationContext)
    val epubReaderRepository = EpubReaderRepository(context.applicationContext)
    val credentialStore = CredentialStore(context.applicationContext)
    val json = Json { ignoreUnknownKeys = true }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val sessionManager = SessionManager(
        settingsStore = settingsStore,
        credentialStore = credentialStore,
        cookieJar = cookieJar,
        httpClient = okHttpClient,
        json = json,
    )

    val catalogRepository = CatalogRepositoryImpl(sessionManager)
    val bookFileRepository = BookFileRepositoryImpl(
        filesRoot = File(context.filesDir, "books"),
        sessionManager = sessionManager,
    )

    private val database by lazy {
        Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "ccl.db")
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .build()
    }
    private val koSyncClient by lazy { KoSyncClient(sessionManager, settingsStore, okHttpClient, json) }
    val epubProgressRepository by lazy { EpubProgressRepository(database.readingProgressDao()) }
    private val progressSyncScheduler by lazy { WorkManagerProgressSyncScheduler(context.applicationContext) }

    val readingProgressRepository by lazy {
        ReadingProgressRepository(
            sessionManager = sessionManager,
            dao = database.readingProgressDao(),
            client = koSyncClient,
            scheduler = progressSyncScheduler,
        )
    }
}
