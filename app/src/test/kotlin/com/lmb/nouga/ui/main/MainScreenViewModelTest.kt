package com.lmb.nouga.ui.main

import com.lmb.nouga.data.ReplyChannel
import com.lmb.nouga.data.ReplyEntry
import com.lmb.nouga.data.ReplyLog
import com.lmb.nouga.data.ServiceSwitch
import com.lmb.nouga.sms.ReplyKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainScreenViewModelTest {
  private val fake = FakeReplyLog()
  private val switch = FakeServiceSwitch()
  private lateinit var vm: MainScreenViewModel

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    vm = MainScreenViewModel(fake, switch)
  }

  @Test
  fun service_enabledByDefault() = runTest { assertTrue(vm.uiState.first { it.serviceEnabled }.serviceEnabled) }

  @Test
  fun toggleOff_persistsAndShows() = runTest {
    vm.onServiceToggled(false)
    assertFalse(switch.isEnabled())
    assertFalse(vm.uiState.first { !it.serviceEnabled }.serviceEnabled)
  }

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun uiState_reflectsAccess() = runTest {
    vm.onAccessChecked(smsGranted = true, notificationAccess = false, accessibilityEnabled = false)
    val state = vm.uiState.first { it.smsPermissionsGranted }
    assertFalse(state.notificationAccessGranted)
    assertFalse(state.accessibilityEnabled)
  }

  @Test
  fun uiState_reflectsAccessibility() = runTest {
    vm.onAccessChecked(smsGranted = false, notificationAccess = false, accessibilityEnabled = true)
    assertTrue(vm.uiState.first { it.accessibilityEnabled }.accessibilityEnabled)
  }

  @Test
  fun clearReplies_emptiesHistory() = runTest {
    fake.add(ReplyEntry("0612345678", 1L, ReplyChannel.SMS, ReplyKind.FIRST))
    vm.uiState.first { it.replies.isNotEmpty() }
    vm.onClearReplies()
    assertTrue(vm.uiState.first { it.replies.isEmpty() }.replies.isEmpty())
    assertTrue(fake.entries.value.isEmpty())
  }

  @Test
  fun uiState_showsReplies() = runTest {
    fake.add(ReplyEntry("0612345678", 1L, ReplyChannel.SMS, ReplyKind.FIRST))
    assertEquals("0612345678", vm.uiState.first { it.replies.isNotEmpty() }.replies.first().sender)
  }
}

private class FakeServiceSwitch : ServiceSwitch {
  override val enabled = MutableStateFlow(true)

  override fun isEnabled() = enabled.value

  override fun setEnabled(enabled: Boolean) {
    this.enabled.value = enabled
  }
}

private class FakeReplyLog : ReplyLog {
  override val entries = MutableStateFlow<List<ReplyEntry>>(emptyList())

  override fun add(entry: ReplyEntry) {
    entries.value = listOf(entry) + entries.value
  }

  override fun clear() {
    entries.value = emptyList()
  }
}
