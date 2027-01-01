package com.nexora.learning.data.repository

import com.nexora.learning.core.database.CareerEnrollmentEntity
import com.nexora.learning.core.database.CareerMilestoneEntity
import com.nexora.learning.core.database.NexoraDatabase
import kotlinx.coroutines.flow.Flow

class CareerRepository(db: NexoraDatabase) {
    private val dao = db.careerDao()

    val enrollments: Flow<List<CareerEnrollmentEntity>> = dao.observeEnrollments()
    val milestones: Flow<List<CareerMilestoneEntity>> = dao.observeMilestones()

    suspend fun setEnrolled(careerId: String, enroll: Boolean) {
        if (enroll) {
            dao.enroll(CareerEnrollmentEntity(careerId = careerId, enrolledAtMs = System.currentTimeMillis()))
        } else {
            dao.unenroll(careerId)
        }
    }

    suspend fun setMilestoneCompleted(careerId: String, milestoneId: String, completed: Boolean) {
        dao.upsertMilestone(
            CareerMilestoneEntity(
                milestoneId = milestoneId,
                careerId = careerId,
                completed = completed,
                completedAtMs = System.currentTimeMillis(),
            ),
        )
    }
}
