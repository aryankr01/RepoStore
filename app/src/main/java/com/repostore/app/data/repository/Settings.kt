package com.repostore.app.data.repository

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("settings")
data class Options(val pre: Boolean = false, val wifi: Boolean = false)
class Settings(private val context: Context) {
    private val pre = booleanPreferencesKey("pre")
    private val wifi = booleanPreferencesKey("wifi")
    val options = context.store.data.map { Options(it[pre] ?: false, it[wifi] ?: false) }
    suspend fun save(value: Options) {
        context.store.edit { it[pre] = value.pre; it[wifi] = value.wifi }
    }
}
