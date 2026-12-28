package com.lmb.nouga.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lmb.nouga.data.ReplyEntry
import com.lmb.nouga.data.ReplyLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class MainScreenViewModel(replyLog: ReplyLog) : ViewModel() {
  private val access = MutableStateFlow(false to false)

  val uiState: StateFlow<MainScreenUiState> =
    combine(access, replyLog.entries) { (sms, notifications), replies ->
        MainScreenUiState(smsPermissionsGranted = sms, notificationAccessGranted = notifications, replies = replies)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MainScreenUiState())

  /** Appelé à chaque retour sur l'écran, après vérification des autorisations. */
  fun onAccessChecked(smsGranted: Boolean, notificationAccess: Boolean) {
    access.value = smsGranted to notificationAccess
  }
}

data class MainScreenUiState(
  val smsPermissionsGranted: Boolean = false,
  val notificationAccessGranted: Boolean = false,
  val replies: List<ReplyEntry> = emptyList(),
)
