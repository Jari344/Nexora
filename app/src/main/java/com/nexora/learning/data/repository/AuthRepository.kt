package com.nexora.learning.data.repository

import com.nexora.learning.core.database.NexoraDatabase
import com.nexora.learning.core.database.UserAccountEntity
import com.nexora.learning.core.database.UserProfileEntity
import com.nexora.learning.core.datastore.PreferencesManager
import com.nexora.learning.core.security.PasswordHasher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Local salted PBKDF2-HMAC-SHA256 account repository for Login & Registration.
 * Non-destructively preserves existing user_profile progress when signing up or logging in.
 */
class AuthRepository(
    private val db: NexoraDatabase,
    private val prefs: PreferencesManager,
) {
    private val authDao = db.authDao()
    private val profileDao = db.userProfileDao()

    fun observeLatestAccount(): Flow<UserAccountEntity?> = authDao.observeLatestAccount()

    suspend fun getAccountById(id: String): UserAccountEntity? =
        if (id.isBlank()) null else authDao.findById(id)

    suspend fun register(
        displayName: String,
        email: String,
        password: String,
        level: String = "Beginner",
        learningGoal: String = "",
    ): Result<UserAccountEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = displayName.trim()
            val cleanEmail = email.trim().lowercase()
            require(cleanName.length >= 2) { "Enter your name (at least 2 characters)." }
            PasswordHasher.validateEmail(cleanEmail)?.let { error(it) }
            PasswordHasher.validatePassword(password)?.let { error(it) }
            if (authDao.findByEmail(cleanEmail) != null) {
                error("An account with this email already exists on this device. Sign in instead.")
            }
            val now = System.currentTimeMillis()
            val salt = PasswordHasher.generateSalt()
            val hash = PasswordHasher.hashPassword(password, salt)
            val account = UserAccountEntity(
                id = "usr_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                email = cleanEmail,
                displayName = cleanName.take(40),
                passwordHash = hash,
                passwordSalt = salt,
                level = level,
                learningGoal = learningGoal.trim().take(160),
                createdAtMs = now,
                lastLoginMs = now,
            )
            authDao.insertAccount(account)

            // Sync profile non-destructively so existing progress remains attached.
            val existingProfile = profileDao.getProfile()
            profileDao.upsert(
                (existingProfile ?: UserProfileEntity()).copy(
                    id = 1,
                    name = cleanName.take(40),
                    level = level,
                    bio = learningGoal.trim().ifBlank { existingProfile?.bio.orEmpty() },
                    avatarHex = "#FF7900",
                ),
            )
            prefs.setSignedInAccountId(account.id)
            prefs.setPreferredDifficulty(level)
            prefs.setOnboardingCompleted(true)
            account
        }
    }

    suspend fun signIn(email: String, password: String): Result<UserAccountEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanEmail = email.trim().lowercase()
            PasswordHasher.validateEmail(cleanEmail)?.let { error(it) }
            require(password.isNotEmpty()) { "Enter your password." }
            val existing = authDao.findByEmail(cleanEmail)
                ?: error("No account found for this email on this device. Create an account first.")
            val valid = PasswordHasher.verifyPassword(password, existing.passwordSalt, existing.passwordHash)
            if (!valid) {
                error("Incorrect password. Please try again.")
            }
            val updated = existing.copy(lastLoginMs = System.currentTimeMillis())
            authDao.updateAccount(updated)

            val existingProfile = profileDao.getProfile()
            profileDao.upsert(
                (existingProfile ?: UserProfileEntity()).copy(
                    id = 1,
                    name = updated.displayName,
                    level = updated.level,
                    avatarHex = "#FF7900",
                ),
            )
            prefs.setSignedInAccountId(updated.id)
            prefs.setOnboardingCompleted(true)
            updated
        }
    }

    suspend fun signOut() {
        prefs.setSignedInAccountId("")
    }
}
