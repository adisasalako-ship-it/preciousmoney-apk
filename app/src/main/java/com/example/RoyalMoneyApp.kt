package com.example

import android.app.Application
import com.example.data.local.DatabaseBackupManager
import com.example.data.local.RoyalMoneyDatabase
import com.example.data.repository.RoyalMoneyRepository
import com.example.security.FirebaseEmailVerificationGateway
import com.example.security.FirebaseSecurityGateway
import com.example.security.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RoyalMoneyApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: RoyalMoneyDatabase by lazy { RoyalMoneyDatabase.build(this) }
    val backupManager: DatabaseBackupManager by lazy { DatabaseBackupManager(this, database) }
    val sessionStore: SessionStore by lazy { SessionStore(this) }
    val emailVerificationGateway: FirebaseEmailVerificationGateway by lazy {
        FirebaseEmailVerificationGateway(this)
    }
    val masterSecurityGateway: FirebaseSecurityGateway by lazy {
        FirebaseSecurityGateway(this)
    }
    val repository: RoyalMoneyRepository by lazy {
        RoyalMoneyRepository(
            database = database,
            backupManager = backupManager,
            sessionStore = sessionStore,
            emailVerificationGateway = emailVerificationGateway,
            masterSecurityGateway = masterSecurityGateway
        )
    }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            repository.ensureAutomatedDailyBackup()
        }
    }
}
