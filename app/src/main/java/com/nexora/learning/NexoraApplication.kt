package com.nexora.learning

import android.app.Application
import com.nexora.learning.core.database.NexoraDatabase
import com.nexora.learning.core.datastore.PreferencesManager
import com.nexora.learning.core.security.SecureCredentialStore
import com.nexora.learning.data.repository.CareerRepository
import com.nexora.learning.data.repository.CurriculumRepository
import com.nexora.learning.data.repository.LessonAiService
import com.nexora.learning.data.repository.ProgressRepository
import com.nexora.learning.data.repository.TutorRepository

class AppContainer(application: Application) {
    val database: NexoraDatabase by lazy { NexoraDatabase.getInstance(application) }
    val preferences: PreferencesManager by lazy { PreferencesManager(application) }
    val secureCredentials: SecureCredentialStore by lazy { SecureCredentialStore(application) }
    val curriculum: CurriculumRepository by lazy { CurriculumRepository(application) }
    val progress: ProgressRepository by lazy { ProgressRepository(database) }
    val tutor: TutorRepository by lazy { TutorRepository(database, preferences, curriculum) }
    val lessonAi: LessonAiService by lazy { LessonAiService(database, preferences, secureCredentials) }
    val careers: CareerRepository by lazy { CareerRepository(database) }
}

class NexoraApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
