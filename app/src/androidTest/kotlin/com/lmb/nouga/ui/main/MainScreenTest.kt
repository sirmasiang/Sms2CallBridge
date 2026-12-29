package com.lmb.nouga.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import com.lmb.nouga.data.ReplyChannel
import com.lmb.nouga.data.ReplyEntry
import com.lmb.nouga.sms.ReplyKind
import org.junit.Rule
import org.junit.Test

/** UI tests for [com.lmb.nouga.ui.main.MainScreen]. */
class MainScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private fun show(
    state: MainScreenUiState,
    onServiceToggled: (Boolean) -> Unit = {},
    onClearReplies: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      MainScreen(
        state = state,
        onServiceToggled = onServiceToggled,
        onClearReplies = onClearReplies,
        onRequestSms = {},
        onOpenNotificationAccess = {},
        onOpenAccessibility = {},
      )
    }
  }

  @Test
  fun serviceSwitch_showsStateAndToggles() {
    var toggled: Boolean? = null
    show(MainScreenUiState(serviceEnabled = true), onServiceToggled = { toggled = it })
    composeTestRule.onNodeWithText("Service actif").assertExists()
    composeTestRule.onNodeWithTag("service_switch").assertIsOn().performClick()
    assertEquals(false, toggled)
  }

  @Test
  fun clearButton_clearsReplies() {
    var cleared = false
    show(
      MainScreenUiState(replies = listOf(ReplyEntry("Marie", 0, ReplyChannel.MESSAGES, ReplyKind.BUSY))),
      onClearReplies = { cleared = true },
    )
    composeTestRule.onNodeWithText("Effacer les réponses envoyées").assertIsEnabled().performClick()
    assertTrue(cleared)
  }

  @Test
  fun clearButton_disabledWhenEmpty() {
    show(MainScreenUiState())
    composeTestRule.onNodeWithText("Effacer les réponses envoyées").assertIsNotEnabled()
  }

  @Test
  fun serviceStopped_isShown() {
    show(MainScreenUiState(serviceEnabled = false))
    composeTestRule.onNodeWithText("Service arrêté", substring = true).assertExists()
    composeTestRule.onNodeWithTag("service_switch").assertIsOff()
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
