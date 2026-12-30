package com.example

import android.app.Application
import androidx.room.Room
import com.example.ai.JarvisAiEngine
import com.example.ai.ModelManager
import com.example.data.JarvisDatabase
import com.example.data.JarvisPreferences
import com.example.data.JarvisRepository
import com.example.tools.JarvisTools
import com.example.tools.LocalCommandParser
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class JarvisApp : Application() {

    lateinit var preferences: JarvisPreferences
        private set
    lateinit var database: JarvisDatabase
        private set
    lateinit var repository: JarvisRepository
        private set
    lateinit var modelManager: ModelManager
        private set
    lateinit var tools: JarvisTools
        private set
    lateinit var parser: LocalCommandParser
        private set
    lateinit var aiEngine: JarvisAiEngine
        private set
    lateinit var voiceProfileEngine: com.example.voice.VoiceProfileEngine
        private set

    private val _openNotesSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val openNotesSignal: SharedFlow<Unit> = _openNotesSignal.asSharedFlow()

    override fun onCreate() {
        super.onCreate()
        preferences = JarvisPreferences(this)
        database = Room.databaseBuilder(
            applicationContext,
            JarvisDatabase::class.java,
            "jarvis_offline.db",
        )
            .addMigrations(JarvisDatabase.MIGRATION_1_2)
            .build()
        repository = JarvisRepository(database.jarvisDao())
        modelManager = ModelManager(this)
        voiceProfileEngine = com.example.voice.VoiceProfileEngine(this)

        lateinit var createdEngine: JarvisAiEngine
        tools = JarvisTools(
            context = this,
            repository = repository,
            onToolExecuted = { toolName -> createdEngine.notifyToolTriggered(toolName) },
            onOpenNotesRequested = { _openNotesSignal.tryEmit(Unit) },
        )
        createdEngine = JarvisAiEngine(this, tools)
        aiEngine = createdEngine
        parser = LocalCommandParser(tools)
    }

    override fun onTerminate() {
        aiEngine.shutdown()
        super.onTerminate()
    }

    companion object {
        const val EXTRA_AUTO_LISTEN = "com.aistudio.jarvisoffline.EXTRA_AUTO_LISTEN"
    }
}
