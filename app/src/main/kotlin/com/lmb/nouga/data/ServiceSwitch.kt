package com.lmb.nouga.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Interrupteur général : arrêté, l'appli ignore tous les messages (ni réponse, ni ouverture du portail). */
interface ServiceSwitch {
  val enabled: Flow<Boolean>

  fun isEnabled(): Boolean

  fun setEnabled(enabled: Boolean)
}

/** [ServiceSwitch] persisté, actif par défaut ; lu par le receiver SMS et l'écoute des notifications. */
class SharedPrefsServiceSwitch(context: Context) : ServiceSwitch {
  private val prefs = context.applicationContext.getSharedPreferences("service_switch", Context.MODE_PRIVATE)

  override val enabled: Flow<Boolean> = callbackFlow {
    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key == KEY) trySend(isEnabled()) }
    prefs.registerOnSharedPreferenceChangeListener(listener)
    trySend(isEnabled())
    awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
  }

  override fun isEnabled(): Boolean = prefs.getBoolean(KEY, true)

  override fun setEnabled(enabled: Boolean) = prefs.edit(commit = true) { putBoolean(KEY, enabled) }

  private companion object {
    const val KEY = "enabled"
  }
}
