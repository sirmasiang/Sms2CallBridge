package com.lmb.nouga.ui.main

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lmb.nouga.R
import com.lmb.nouga.data.ReplyChannel
import com.lmb.nouga.data.ReplyEntry
import com.lmb.nouga.data.SharedPrefsReplyLog
import com.lmb.nouga.data.SharedPrefsServiceSwitch
import com.lmb.nouga.gate.GateAccessibilityService
import com.lmb.nouga.sms.ReplyKind
import com.lmb.nouga.ui.theme.LMBApplicationNougaTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SMS_PERMISSIONS =
  arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.SEND_SMS)

@Composable
fun MainScreen(modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val viewModel: MainScreenViewModel = viewModel {
    MainScreenViewModel(SharedPrefsReplyLog(context), SharedPrefsServiceSwitch(context))
  }
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  fun refreshAccess() =
    viewModel.onAccessChecked(hasSmsPermissions(context), hasNotificationAccess(context), hasGateAccessibility(context))

  val smsLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refreshAccess() }

  LifecycleResumeEffect(Unit) {
    refreshAccess()
    onPauseOrDispose {}
  }

  MainScreen(
    state = state,
    onServiceToggled = viewModel::onServiceToggled,
    onClearReplies = viewModel::onClearReplies,
    onRequestSms = { smsLauncher.launch(SMS_PERMISSIONS) },
    onOpenNotificationAccess = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
    onOpenAccessibility = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
    modifier = modifier,
  )
}

private fun hasSmsPermissions(context: Context): Boolean =
  SMS_PERMISSIONS.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

private fun hasNotificationAccess(context: Context): Boolean =
  context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

private fun hasGateAccessibility(context: Context): Boolean {
  val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
  val component = ComponentName(context, GateAccessibilityService::class.java)
  return enabled.orEmpty().split(':').any { ComponentName.unflattenFromString(it) == component }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainScreen(
  state: MainScreenUiState,
  onServiceToggled: (Boolean) -> Unit,
  onClearReplies: () -> Unit,
  onRequestSms: () -> Unit,
  onOpenNotificationAccess: () -> Unit,
  onOpenAccessibility: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Scaffold(
    modifier = modifier,
    topBar = {
      CenterAlignedTopAppBar(
        title = { Text(stringResource(R.string.app_name)) },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            titleContentColor = MaterialTheme.colorScheme.primary,
          ),
      )
    }
  ) { innerPadding ->
    Column(
      modifier = Modifier.padding(innerPadding).padding(16.dp).fillMaxSize(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ServiceSwitchCard(enabled = state.serviceEnabled, onToggled = onServiceToggled)
      OutlinedButton(
        onClick = onClearReplies,
        enabled = state.replies.isNotEmpty(),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(stringResource(R.string.clear_replies))
      }
      AccessCard(
        granted = state.smsPermissionsGranted,
        grantedText = stringResource(R.string.sms_ok),
        missingText = stringResource(R.string.sms_missing),
        buttonText = stringResource(R.string.request_sms),
        onClick = onRequestSms,
      )
      AccessCard(
        granted = state.notificationAccessGranted,
        grantedText = stringResource(R.string.notif_ok),
        missingText = stringResource(R.string.notif_missing),
        buttonText = stringResource(R.string.open_notif_access),
        hint = if (Build.VERSION.SDK_INT >= 33) stringResource(R.string.notif_hint) else null,
        onClick = onOpenNotificationAccess,
      )
      AccessCard(
        granted = state.accessibilityEnabled,
        grantedText = stringResource(R.string.gate_ok),
        missingText = stringResource(R.string.gate_missing),
        buttonText = stringResource(R.string.open_accessibility),
        onClick = onOpenAccessibility,
      )
      Text(stringResource(R.string.replies_title), style = MaterialTheme.typography.titleMedium)
      if (state.replies.isEmpty()) {
        Text(stringResource(R.string.no_replies), style = MaterialTheme.typography.bodyMedium)
      } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          items(state.replies) { ReplyRow(it) }
        }
      }
    }
  }
}

@Composable
private fun ServiceSwitchCard(enabled: Boolean, onToggled: (Boolean) -> Unit) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    colors =
      CardDefaults.cardColors(
        containerColor =
          if (enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
      ),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .testTag("service_switch")
          .toggleable(value = enabled, role = Role.Switch, onValueChange = onToggled)
          .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        stringResource(if (enabled) R.string.service_on else R.string.service_off),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.weight(1f),
      )
      Switch(checked = enabled, onCheckedChange = null)
    }
  }
}

@Composable
private fun AccessCard(
  granted: Boolean,
  grantedText: String,
  missingText: String,
  buttonText: String,
  onClick: () -> Unit,
  hint: String? = null,
) {
  Card(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(if (granted) grantedText else missingText, style = MaterialTheme.typography.bodyLarge)
      if (!granted) {
        Button(onClick = onClick) { Text(buttonText) }
        hint?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
      }
    }
  }
}

@Composable
private fun ReplyRow(entry: ReplyEntry) {
  val channel =
    stringResource(if (entry.channel == ReplyChannel.SMS) R.string.channel_sms else R.string.channel_messages)
  val date = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(entry.timestampMillis))
  Column {
    Text("${entry.sender} · $channel · ${entry.kind.text}", style = MaterialTheme.typography.bodyMedium)
    Text(date, style = MaterialTheme.typography.bodySmall)
    HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
  }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun MainScreenPreview() {
  LMBApplicationNougaTheme {
    MainScreen(
      state =
        MainScreenUiState(
          smsPermissionsGranted = true,
          replies =
            listOf(
              ReplyEntry("0612345678", 0L, ReplyChannel.SMS, ReplyKind.FIRST),
              ReplyEntry("Marie", 0L, ReplyChannel.MESSAGES, ReplyKind.BUSY),
            ),
        ),
      onServiceToggled = {},
      onClearReplies = {},
      onRequestSms = {},
      onOpenNotificationAccess = {},
      onOpenAccessibility = {},
    )
  }
}
