package com.nexora.learning

import android.app.Application
import com.nexora.learning.core.database.NexoraDatabase
import com.nexora.learning.core.datastore.PreferencesManager
import com.nexora.learning.core.network.ApiClientFactory
import com.nexora.learning.core.network.NetworkMonitor
import com.nexora.learning.core.network.StreamingTutorClient
import com.nexora.learning.core.security.SecureCredentialStore
import com.nexora.learning.data.repository.AiCourseService
import com.nexora.learning.data.repository.AuthRepository
import com.nexora.learning.data.repository.CareerRepository
import com.nexora.learning.data.repository.CurriculumRepository
import com.nexora.learning.data.repository.LessonAiService
import com.nexora.learning.data.repository.ProgressRepository
import com.nexora.learning.data.repository.TutorRepository

class AppContainer(application: Application) {
    val database: NexoraDatabase by lazy { NexoraDatabase.getInstance(application) }
    val preferences: PreferencesManager by lazy { PreferencesManager(application) }
    val secureCredentials: SecureCredentialStore by lazy { SecureCredentialStore(application) }
    val networkMonitor: NetworkMonitor by lazy { NetworkMonitor(application) }
    val auth: AuthRepository by lazy { AuthRepository(database, preferences) }
    val curriculum: CurriculumRepository by lazy { CurriculumRepository(application, database) }
    val progress: ProgressRepository by lazy { ProgressRepository(database) }
    val aiCourses: AiCourseService by lazy { AiCourseService(database, preferences, secureCredentials, curriculum, networkMonitor) }
    val tutor: TutorRepository by lazy { TutorRepository(database, preferences, curriculum, secureCredentials, networkMonitor, aiCourses) }
    val lessonAi: LessonAiService by lazy { LessonAiService(database, preferences, secureCredentials, aiCourses, networkMonitor) }
    val careers: CareerRepository by lazy { CareerRepository(database) }
}

class NexoraApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ApiClientFactory.setAppTokenProvider { container.secureCredentials.loadBackendAppToken() }
        StreamingTutorClient.setAppTokenProvider { container.secureCredentials.loadBackendAppToken() }
    }
}
