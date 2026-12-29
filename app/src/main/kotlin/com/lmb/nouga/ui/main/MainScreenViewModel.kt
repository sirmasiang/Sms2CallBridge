package com.lmb.nouga.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lmb.nouga.data.ReplyEntry
import com.lmb.nouga.data.ReplyLog
import com.lmb.nouga.data.ServiceSwitch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class MainScreenViewModel(private val replyLog: ReplyLog, private val serviceSwitch: ServiceSwitch) : ViewModel() {
  private data class Access(val sms: Boolean = false, val notifications: Boolean = false, val accessibility: Boolean = false)

  private val access = MutableStateFlow(Access())

  val uiState: StateFlow<MainScreenUiState> =
    combine(access, replyLog.entries, serviceSwitch.enabled) { access, replies, enabled ->
        MainScreenUiState(
          serviceEnabled = enabled,
          smsPermissionsGranted = access.sms,
          notificationAccessGranted = access.notifications,
          accessibilityEnabled = access.accessibility,
          replies = replies,
        )
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MainScreenUiState())

  /** Appelé à chaque retour sur l'écran, après vérification des autorisations. */
  fun onAccessChecked(smsGranted: Boolean, notificationAccess: Boolean, accessibilityEnabled: Boolean) {
    access.value = Access(smsGranted, notificationAccess, accessibilityEnabled)
  }

  /** Interrupteur Marche/Arrêt en haut de l'écran. */
  fun onServiceToggled(enabled: Boolean) = serviceSwitch.setEnabled(enabled)

  /** Bouton « Effacer les réponses envoyées ». */
  fun onClearReplies() = replyLog.clear()
}

data class MainScreenUiState(
  val serviceEnabled: Boolean = true,
  val smsPermissionsGranted: Boolean = false,
  val notificationAccessGranted: Boolean = false,
  val accessibilityEnabled: Boolean = false,
  val replies: List<ReplyEntry> = emptyList(),
)
