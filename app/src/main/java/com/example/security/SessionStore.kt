package com.example.security

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore by preferencesDataStore(name = "royalmoney_session")

data class UserPreferences(
    val authToken: String? = null,
    val rememberMe: Boolean = true,
    val rememberedIdentifier: String = "",
    val hideBalance: Boolean = false,
    val dailyRemindersEnabled: Boolean = true,
    val paymentAlertsEnabled: Boolean = true
)

class SessionStore(private val context: Context) {
    private val keyAuthToken = stringPreferencesKey("auth_token")
    private val keyRememberMe = booleanPreferencesKey("remember_me")
    private val keyRememberedIdentifier = stringPreferencesKey("remembered_identifier")
    private val keyHideBalance = booleanPreferencesKey("hide_balance")
    private val keyDailyReminders = booleanPreferencesKey("daily_reminders")
    private val keyPaymentAlerts = booleanPreferencesKey("payment_alerts")

    val tokenFlow: Flow<String?> = context.sessionDataStore.data.map { prefs ->
        prefs[keyAuthToken]
    }

    val preferencesFlow: Flow<UserPreferences> = context.sessionDataStore.data.map { prefs ->
        UserPreferences(
            authToken = prefs[keyAuthToken],
            rememberMe = prefs[keyRememberMe] ?: true,
            rememberedIdentifier = prefs[keyRememberedIdentifier].orEmpty(),
            hideBalance = prefs[keyHideBalance] ?: false,
            dailyRemindersEnabled = prefs[keyDailyReminders] ?: true,
            paymentAlertsEnabled = prefs[keyPaymentAlerts] ?: true
        )
    }

    suspend fun saveSession(token: String, rememberMe: Boolean, identifier: String) {
        context.sessionDataStore.edit { prefs ->
            prefs[keyAuthToken] = token
            prefs[keyRememberMe] = rememberMe
            if (rememberMe) {
                prefs[keyRememberedIdentifier] = identifier
            } else {
                prefs.remove(keyRememberedIdentifier)
            }
        }
    }

    suspend fun getToken(): String? = context.sessionDataStore.data.first()[keyAuthToken]

    suspend fun clearSessionToken() {
        context.sessionDataStore.edit { prefs ->
            prefs.remove(keyAuthToken)
        }
    }

    suspend fun setHideBalance(hidden: Boolean) {
        context.sessionDataStore.edit { prefs ->
            prefs[keyHideBalance] = hidden
        }
    }

    suspend fun setNotificationPreferences(dailyReminders: Boolean, paymentAlerts: Boolean) {
        context.sessionDataStore.edit { prefs ->
            prefs[keyDailyReminders] = dailyReminders
            prefs[keyPaymentAlerts] = paymentAlerts
        }
    }
}
