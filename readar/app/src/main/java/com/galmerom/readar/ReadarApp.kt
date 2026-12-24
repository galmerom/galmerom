package com.galmerom.readar

import android.app.Application
import androidx.room.Room
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import java.io.File
import okhttp3.OkHttpClient
import com.galmerom.readar.data.BookLookup
import com.galmerom.readar.data.GeminiGateway
import com.galmerom.readar.data.ReadarRepository
import com.galmerom.readar.data.SettingsStore
import com.galmerom.readar.data.db.ReadarDatabase
import com.galmerom.readar.work.SyncKick
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class ReadarApp : Application(), SingletonImageLoader.Factory {
    lateinit var settings: SettingsStore
        private set
    lateinit var repository: ReadarRepository
        private set
    lateinit var gemini: GeminiGateway
        private set
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)
        AppCheckInstaller.install(this)
        settings = SettingsStore(this)
        val database = Room.databaseBuilder(this, ReadarDatabase::class.java, "readar.db")
            .addMigrations(ReadarDatabase.MIGRATION_1_2)
            .build()
        gemini = GeminiGateway()
        repository = ReadarRepository(
            context = this,
            dao = database.dao(),
            settings = settings,
            gemini = gemini,
            lookup = BookLookup(),
            scope = scope,
        )
        SyncKick.kick(this)
    }

    override fun newImageLoader(context: coil3.PlatformContext): ImageLoader {
        val cacheDir = File(cacheDir, "coil-http").apply { mkdirs() }
        val http = OkHttpClient.Builder()
            .cache(okhttp3.Cache(cacheDir, 50L * 1024L * 1024L))
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", "Readar/1.0.1 (com.galmerom.readar)")
                        .build(),
                )
            }
            .build()
        return ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { http })) }
            .build()
    }
}
