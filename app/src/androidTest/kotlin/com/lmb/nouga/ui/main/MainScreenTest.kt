package com.lmb.nouga.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.lmb.nouga.data.ReplyChannel
import com.lmb.nouga.data.ReplyEntry
import com.lmb.nouga.sms.ReplyKind
import org.junit.Rule
import org.junit.Test

/** UI tests for [com.lmb.nouga.ui.main.MainScreen]. */
class MainScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private fun show(state: MainScreenUiState) {
    composeTestRule.setContent {
      MainScreen(state = state, onRequestSms = {}, onOpenNotificationAccess = {}, onOpenAccessibility = {})
    }
  }

  @Test
  fun missingSms_showsButton() {
    show(MainScreenUiState())
    composeTestRule.onNodeWithText("Autoriser les SMS").assertExists()
  }

  @Test
  fun missingNotifAccess_showsButton() {
    show(MainScreenUiState())
    composeTestRule.onNodeWithText("Activer l'accès aux notifications").assertExists()
  }

  @Test
  fun missingAccessibility_showsButton() {
    show(MainScreenUiState())
    composeTestRule.onNodeWithText("Activer le service d'accessibilité").assertExists()
  }

  @Test
  fun allGranted_hidesButtons() {
    show(MainScreenUiState(smsPermissionsGranted = true, notificationAccessGranted = true, accessibilityEnabled = true))
    composeTestRule.onNodeWithText("Autoriser les SMS").assertDoesNotExist()
    composeTestRule.onNodeWithText("Activer l'accès aux notifications").assertDoesNotExist()
    composeTestRule.onNodeWithText("Activer le service d'accessibilité").assertDoesNotExist()
    composeTestRule.onNodeWithText("Portail : service d'accessibilité activé").assertExists()
  }

  @Test
  fun reply_isListed() {
    show(
      MainScreenUiState(
        smsPermissionsGranted = true,
        notificationAccessGranted = true,
        replies = listOf(ReplyEntry("Marie", 0, ReplyChannel.MESSAGES, ReplyKind.BUSY)),
      )
    )
    composeTestRule.onNodeWithText("Marie", substring = true).assertExists()
    composeTestRule.onNodeWithText("test en cours", substring = true).assertExists()
  }
}
