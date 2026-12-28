# Réponse automatique aux messages « test » (SMS + RCS) — plan d'implémentation

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Répondre « message test bien recu » à tout SMS ou RCS reçu contenant « test », une seule fois, même appli fermée, et afficher autorisations + historique.

**Architecture:** Un `BroadcastReceiver` sur `SMS_RECEIVED` (SMS) et un `NotificationListenerService` sur Google Messages (RCS) délèguent à une logique pure testée en JVM ; ils partagent un anti-doublon (`DuplicateGuard`) et un historique (`ReplyLog`) en SharedPreferences, observé par le ViewModel de l'écran principal Compose.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, Navigation 3 (existant), androidx.core (`NotificationCompat`, `RemoteInput`), coroutines/Flow, JUnit4 + kotlinx-coroutines-test.

**Spec:** `docs/superpowers/specs/2026-12-28-sms-auto-reply-design.md`

## Global Constraints
- Package `com.lmb.nouga`, minSdk 26, compileSdk/targetSdk 37 (inchangés).
- Texte de réponse exact : `message test bien recu`.
- Normalisation : minuscules + suppression de `\s`. Déclencheur : le texte normalisé contient `test` **et** n'est pas égal au texte normalisé de la réponse.
- Expéditeur SMS répondable : aucune lettre et au moins 8 chiffres.
- Expéditeur RCS répondable : non vide ; s'il n'est fait que de chiffres/`+`/espaces, au moins 8 chiffres.
- Paquet Google Messages : `com.google.android.apps.messaging`.
- Anti-doublon : fenêtre `60_000` ms, partagée par les deux voies.
- Historique : 20 entrées max, plus récentes en premier.
- Permissions : `RECEIVE_SMS`, `SEND_SMS` + accès aux notifications. Aucun service au premier plan.
- Build en ligne de commande : `$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"` avant `.\gradlew.bat`.

## Review Focus
- Notre propre réponse « message test bien recu » réapparaît dans la notification Messages → aucune nouvelle réponse (tests Task 1 `shouldReply_ownReply` et Task 5 `fromSelf_noReply`).
- Un SMS « test » vu par le receiver **et** par la notification → une seule réponse, quel que soit l'ordre (tests Task 3).
- SMS long multi-parties → une seule réponse (Task 2 `multipartMessage_repliesOnce`).
- Permission SEND_SMS retirée ou action « Répondre » absente → pas de plantage, juste un log (Tasks 4 et 5).
- Double SIM → réponse SMS par la SIM qui a reçu (Task 4 ; vérif manuelle Task 7).

---

### Task 1: Règles de réponse

**Files:**
- Create: `app/src/main/kotlin/com/lmb/nouga/sms/ReplyRules.kt`
- Test: `app/src/test/kotlin/com/lmb/nouga/sms/ReplyRulesTest.kt`

**Interfaces:**
- Produces: `object ReplyRules { const val REPLY_TEXT = "message test bien recu"; fun normalize(text: String): String; fun shouldReply(body: String): Boolean; fun isReplyableSender(address: String?): Boolean; fun isReplyableNotificationSender(name: String?): Boolean }`

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun shouldReply_lowercase() = assertTrue(ReplyRules.shouldReply("ceci est un test"))
@Test fun shouldReply_uppercase() = assertTrue(ReplyRules.shouldReply("TEST"))
@Test fun shouldReply_spaced() = assertTrue(ReplyRules.shouldReply("Te st"))
@Test fun shouldReply_noKeyword() = assertFalse(ReplyRules.shouldReply("bonjour"))
@Test fun shouldReply_empty() = assertFalse(ReplyRules.shouldReply(""))
@Test fun shouldReply_ownReply() = assertFalse(ReplyRules.shouldReply("Message test bien recu"))
@Test fun sender_mobileNumber() = assertTrue(ReplyRules.isReplyableSender("+33612345678"))
@Test fun sender_localNumber() = assertTrue(ReplyRules.isReplyableSender("0612345678"))
@Test fun sender_alphanumeric() = assertFalse(ReplyRules.isReplyableSender("ORANGE"))
@Test fun sender_shortCode() = assertFalse(ReplyRules.isReplyableSender("36173"))
@Test fun sender_null() = assertFalse(ReplyRules.isReplyableSender(null))
@Test fun notifSender_contactName() = assertTrue(ReplyRules.isReplyableNotificationSender("Marie"))
@Test fun notifSender_number() = assertTrue(ReplyRules.isReplyableNotificationSender("+33 6 12 34 56 78"))
@Test fun notifSender_shortCode() = assertFalse(ReplyRules.isReplyableNotificationSender("36173"))
@Test fun notifSender_blank() = assertFalse(ReplyRules.isReplyableNotificationSender(" "))
```

- [ ] **Step 2: Run to verify failure** — `.\gradlew.bat :app:testDebugUnitTest --tests "com.lmb.nouga.sms.ReplyRulesTest"` → FAIL (unresolved `ReplyRules`).
- [ ] **Step 3: Implement `ReplyRules`** per Global Constraints.
- [ ] **Step 4: Run tests** → PASS.
- [ ] **Step 5: Commit** — `git commit -m "Add message reply rules"`.

### Task 2: Regroupement des SMS entrants

**Files:**
- Create: `app/src/main/kotlin/com/lmb/nouga/sms/IncomingSmsHandler.kt`
- Test: `app/src/test/kotlin/com/lmb/nouga/sms/IncomingSmsHandlerTest.kt`

**Interfaces:**
- Consumes: `ReplyRules` (Task 1).
- Produces: `data class SmsPart(val sender: String?, val body: String)`; `data class SmsToReply(val address: String, val body: String)`; `object IncomingSmsHandler { fun messagesToReply(parts: List<SmsPart>): List<SmsToReply> }` — regroupe par expéditeur (ordre conservé), concatène les corps, garde les expéditeurs répondables dont le texte complet déclenche une réponse.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun singleMatchingSms_repliesToSender() =
  assertEquals(listOf(SmsToReply("0612345678", "test")), IncomingSmsHandler.messagesToReply(listOf(SmsPart("0612345678", "test"))))
@Test fun multipartMessage_repliesOnce() =
  assertEquals(listOf(SmsToReply("0612345678", "un long test ici")), IncomingSmsHandler.messagesToReply(listOf(SmsPart("0612345678", "un long te"), SmsPart("0612345678", "st ici"))))
@Test fun nonMatchingSms_noReply() =
  assertEquals(emptyList<SmsToReply>(), IncomingSmsHandler.messagesToReply(listOf(SmsPart("0612345678", "salut"))))
@Test fun alphanumericSender_noReply() =
  assertEquals(emptyList<SmsToReply>(), IncomingSmsHandler.messagesToReply(listOf(SmsPart("ORANGE", "test"))))
@Test fun emptyParts_noReply() = assertEquals(emptyList<SmsToReply>(), IncomingSmsHandler.messagesToReply(emptyList()))
```
(`multipartMessage_repliesOnce` couvre aussi le mot-clé coupé entre deux parties.)

- [ ] **Step 2: Run to verify failure** — `--tests "com.lmb.nouga.sms.IncomingSmsHandlerTest"` → FAIL.
- [ ] **Step 3: Implement `IncomingSmsHandler.messagesToReply`.**
- [ ] **Step 4: Run tests** → PASS.
- [ ] **Step 5: Commit** — `git commit -m "Add incoming SMS handler"`.

### Task 3: Anti-doublon partagé

**Files:**
- Create: `app/src/main/kotlin/com/lmb/nouga/sms/DuplicateGuard.kt`
- Test: `app/src/test/kotlin/com/lmb/nouga/sms/DuplicateGuardTest.kt`

**Interfaces:**
- Consumes: `ReplyRules.normalize` (Task 1).
- Produces:
  - `data class Handled(val fingerprint: String, val timeMillis: Long)`
  - `object DuplicateGuard { const val WINDOW_MS = 60_000L; fun tryClaim(history: List<Handled>, text: String, now: Long): Pair<Boolean, List<Handled>> }` — renvoie `(true, historique + entrée)` si aucune entrée de même empreinte dans la fenêtre, sinon `(false, historique)` ; purge toujours les entrées plus vieilles que la fenêtre. Empreinte = `ReplyRules.normalize(text)`.
  - `fun encode(history: List<Handled>): String` / `fun decode(raw: String?): List<Handled>` dans le même objet (une ligne `time|fingerprint`, lignes invalides ignorées).
  - `class SharedPrefsDuplicateGuard(context: Context) { @Synchronized fun tryClaim(text: String, now: Long = System.currentTimeMillis()): Boolean }` — prefs `duplicate_guard`, clé `handled`, écriture `commit()`. `@Synchronized` sur un singleton : instance unique via `companion object { fun get(context): SharedPrefsDuplicateGuard }` (receiver et listener tournent dans le même processus).

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun firstClaim_succeeds() = assertTrue(DuplicateGuard.tryClaim(emptyList(), "test", 1_000).first)
@Test fun sameTextWithinWindow_rejected() { val (_, h) = DuplicateGuard.tryClaim(emptyList(), "test", 1_000); assertFalse(DuplicateGuard.tryClaim(h, "TE ST", 30_000).first) }
@Test fun sameTextAfterWindow_accepted() { val (_, h) = DuplicateGuard.tryClaim(emptyList(), "test", 1_000); assertTrue(DuplicateGuard.tryClaim(h, "test", 62_000).first) }
@Test fun differentText_accepted() { val (_, h) = DuplicateGuard.tryClaim(emptyList(), "test", 1_000); assertTrue(DuplicateGuard.tryClaim(h, "test 2", 2_000).first) }
@Test fun oldEntries_purged() { val (_, h) = DuplicateGuard.tryClaim(listOf(Handled("x", 0)), "test", 100_000); assertEquals(listOf("test"), h.map { it.fingerprint }) }
@Test fun encodeDecode_roundTrip() { val h = listOf(Handled("test", 5)); assertEquals(h, DuplicateGuard.decode(DuplicateGuard.encode(h))) }
```

- [ ] **Step 2: Run to verify failure** — `--tests "com.lmb.nouga.sms.DuplicateGuardTest"` → FAIL.
- [ ] **Step 3: Implement `DuplicateGuard` + `SharedPrefsDuplicateGuard`.**
- [ ] **Step 4: Run tests** → PASS.
- [ ] **Step 5: Commit** — `git commit -m "Add shared duplicate guard"`.

### Task 4: Historique + receiver SMS + manifeste

**Files:**
- Create: `app/src/main/kotlin/com/lmb/nouga/data/ReplyLog.kt`
- Create: `app/src/main/kotlin/com/lmb/nouga/sms/SmsAutoReplyReceiver.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Test: `app/src/test/kotlin/com/lmb/nouga/data/ReplyLogTest.kt`

**Interfaces:**
- Consumes: `IncomingSmsHandler`, `SmsPart`, `SmsToReply`, `ReplyRules.REPLY_TEXT`, `SharedPrefsDuplicateGuard`.
- Produces:
  - `enum class ReplyChannel { SMS, MESSAGES }`
  - `data class ReplyEntry(val sender: String, val timestampMillis: Long, val channel: ReplyChannel)`
  - `interface ReplyLog { val entries: Flow<List<ReplyEntry>>; fun add(entry: ReplyEntry) }`
  - `object ReplyLogCodec { const val MAX_ENTRIES = 20; fun encode(entries: List<ReplyEntry>): String; fun decode(raw: String?): List<ReplyEntry>; fun prepend(entries: List<ReplyEntry>, entry: ReplyEntry): List<ReplyEntry> }` — une ligne `timestamp|channel|sender` (le sender peut contenir `|` : découper en 3 au maximum) ; lignes invalides ignorées ; `prepend` met en tête et tronque à 20.
  - `class SharedPrefsReplyLog(context: Context) : ReplyLog` — prefs `reply_log`, clé `entries` ; `entries` = `callbackFlow` sur `OnSharedPreferenceChangeListener` émettant la valeur initiale.
  - `class SmsAutoReplyReceiver : BroadcastReceiver`

- [ ] **Step 1: Write the failing tests** (`ReplyLogTest`)

```kotlin
@Test fun encodeDecode_roundTrip() { val l = listOf(ReplyEntry("0612345678", 1000L, ReplyChannel.SMS), ReplyEntry("Marie|Pro", 2000L, ReplyChannel.MESSAGES)); assertEquals(l, ReplyLogCodec.decode(ReplyLogCodec.encode(l))) }
@Test fun decode_nullOrGarbage_isEmpty() { assertEquals(emptyList<ReplyEntry>(), ReplyLogCodec.decode(null)); assertEquals(emptyList<ReplyEntry>(), ReplyLogCodec.decode("abc")) }
@Test fun prepend_newestFirst() = assertEquals("B", ReplyLogCodec.prepend(listOf(ReplyEntry("A", 1, ReplyChannel.SMS)), ReplyEntry("B", 2, ReplyChannel.SMS)).first().sender)
@Test fun prepend_capsAt20() = assertEquals(20, ReplyLogCodec.prepend(List(20) { ReplyEntry("$it", it.toLong(), ReplyChannel.SMS) }, ReplyEntry("x", 99, ReplyChannel.SMS)).size)
```

- [ ] **Step 2: Run to verify failure** — `--tests "com.lmb.nouga.data.ReplyLogTest"` → FAIL.
- [ ] **Step 3: Implement `ReplyLog.kt`.**
- [ ] **Step 4: Run tests** → PASS.
- [ ] **Step 5: Implement `SmsAutoReplyReceiver.onReceive`** — ignore toute action ≠ `Telephony.Sms.Intents.SMS_RECEIVED_ACTION` ; parties via `Telephony.Sms.Intents.getMessagesFromIntent(intent)` → `SmsPart(originatingAddress, messageBody ?: "")` ; subId = `intent.getIntExtra("subscription", SubscriptionManager.getDefaultSmsSubscriptionId())` ; SmsManager = API ≥ 31 : `context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)`, sinon `SmsManager.getSmsManagerForSubscriptionId(subId)` ; pour chaque `SmsToReply` : si `SharedPrefsDuplicateGuard.get(context).tryClaim(body)` est faux → log et passer ; sinon `sendTextMessage(address, null, REPLY_TEXT, null, null)` puis `SharedPrefsReplyLog(context).add(ReplyEntry(address, now, ReplyChannel.SMS))` ; `SecurityException`/`IllegalArgumentException` attrapées et loguées (tag `SmsAutoReply`).
- [ ] **Step 6: Manifest** — `<uses-feature android:name="android.hardware.telephony" android:required="false"/>`, `uses-permission` `RECEIVE_SMS` et `SEND_SMS`, et
  `<receiver android:name=".sms.SmsAutoReplyReceiver" android:exported="true" android:permission="android.permission.BROADCAST_SMS"><intent-filter><action android:name="android.provider.Telephony.SMS_RECEIVED"/></intent-filter></receiver>`.
- [ ] **Step 7: Build** — `.\gradlew.bat assembleDebug` → BUILD SUCCESSFUL.
- [ ] **Step 8: Commit** — `git commit -m "Add SMS auto-reply receiver and reply log"`.

### Task 5: Écoute des notifications Google Messages (RCS)

**Files:**
- Create: `app/src/main/kotlin/com/lmb/nouga/sms/NotificationReplyDecider.kt`
- Create: `app/src/main/kotlin/com/lmb/nouga/sms/MessagesNotificationListener.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Test: `app/src/test/kotlin/com/lmb/nouga/sms/NotificationReplyDeciderTest.kt`

**Interfaces:**
- Consumes: `ReplyRules`, `SharedPrefsDuplicateGuard`, `SharedPrefsReplyLog`, `ReplyEntry`, `ReplyChannel.MESSAGES`.
- Produces:
  - `data class NotificationMessage(val packageName: String, val sender: String?, val text: String, val fromSelf: Boolean, val isGroupSummary: Boolean, val hasReplyAction: Boolean)`
  - `object NotificationReplyDecider { const val MESSAGES_PACKAGE = "com.google.android.apps.messaging"; fun shouldReply(message: NotificationMessage): Boolean }` — vrai seulement si bon paquet, pas résumé de groupe, pas `fromSelf`, action Répondre présente, `isReplyableNotificationSender(sender)` et `shouldReply(text)`.
  - `class MessagesNotificationListener : NotificationListenerService`

- [ ] **Step 1: Write the failing tests** (base `ok = NotificationMessage(MESSAGES_PACKAGE, "Marie", "test", false, false, true)`)

```kotlin
@Test fun matchingMessage_replies() = assertTrue(NotificationReplyDecider.shouldReply(ok))
@Test fun otherApp_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(packageName = "com.whatsapp")))
@Test fun fromSelf_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(fromSelf = true)))
@Test fun ownReplyText_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(text = ReplyRules.REPLY_TEXT)))
@Test fun groupSummary_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(isGroupSummary = true)))
@Test fun noReplyAction_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(hasReplyAction = false)))
@Test fun shortCodeSender_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(sender = "36173")))
```

- [ ] **Step 2: Run to verify failure** — `--tests "com.lmb.nouga.sms.NotificationReplyDeciderTest"` → FAIL.
- [ ] **Step 3: Implement `NotificationReplyDecider`.**
- [ ] **Step 4: Run tests** → PASS.
- [ ] **Step 5: Implement `MessagesNotificationListener.onNotificationPosted(sbn)`** — ignorer si `sbn.packageName != MESSAGES_PACKAGE` ; `style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(sbn.notification)` ; dernier message = `style?.messages?.lastOrNull()` → `text`, `sender = msg.person?.name?.toString() ?: style.conversationTitle`, `fromSelf = msg.person == null || msg.person?.key == style.user.key` ; sans style : `EXTRA_TITLE` / `EXTRA_TEXT`, `fromSelf = false` ; `isGroupSummary = (flags and FLAG_GROUP_SUMMARY) != 0` ; action Répondre = première action de `NotificationCompat.getAction(n, i)` ayant des `remoteInputs` non vides (préférer `semanticAction == SEMANTIC_ACTION_REPLY`). Si `shouldReply` et `SharedPrefsDuplicateGuard.get(this).tryClaim(text)` : remplir via `RemoteInput.addResultsToIntent(action.remoteInputs, Intent(), Bundle().apply { action.remoteInputs.forEach { putCharSequence(it.resultKey, REPLY_TEXT) } })`, `action.actionIntent.send(this, 0, fillIn)`, puis `SharedPrefsReplyLog(this).add(ReplyEntry(sender, now, ReplyChannel.MESSAGES))`. Attraper `PendingIntent.CanceledException` et `RuntimeException` → log (tag `SmsAutoReply`).
- [ ] **Step 6: Manifest** —
  `<service android:name=".sms.MessagesNotificationListener" android:exported="true" android:label="@string/app_name" android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"><intent-filter><action android:name="android.service.notification.NotificationListenerService"/></intent-filter></service>`.
- [ ] **Step 7: Build** — `.\gradlew.bat assembleDebug` → BUILD SUCCESSFUL.
- [ ] **Step 8: Commit** — `git commit -m "Reply to RCS messages via Google Messages notifications"`.

### Task 6: Écran principal (autorisations + historique)

**Files:**
- Modify: `app/src/main/kotlin/com/lmb/nouga/ui/main/MainScreenViewModel.kt`
- Modify: `app/src/main/kotlin/com/lmb/nouga/ui/main/MainScreen.kt`
- Modify: `app/src/main/kotlin/com/lmb/nouga/Navigation.kt` (appel `MainScreen()` sans `onItemClick`)
- Modify: `app/src/main/res/values/strings.xml`
- Delete: `app/src/main/kotlin/com/lmb/nouga/data/DataRepository.kt`
- Test: `app/src/test/kotlin/com/lmb/nouga/ui/main/MainScreenViewModelTest.kt` (réécrit)
- Test: `app/src/androidTest/kotlin/com/lmb/nouga/ui/main/MainScreenTest.kt` (réécrit)

**Interfaces:**
- Consumes: `ReplyLog`, `ReplyEntry`, `ReplyChannel`, `SharedPrefsReplyLog`.
- Produces:
  - `data class MainScreenUiState(val smsPermissionsGranted: Boolean = false, val notificationAccessGranted: Boolean = false, val replies: List<ReplyEntry> = emptyList())`
  - `class MainScreenViewModel(replyLog: ReplyLog) : ViewModel { val uiState: StateFlow<MainScreenUiState>; fun onAccessChecked(smsGranted: Boolean, notificationAccess: Boolean) }` — combine un `MutableStateFlow` et `replyLog.entries`, `stateIn(WhileSubscribed(5000), MainScreenUiState())`.
  - `@Composable fun MainScreen(modifier: Modifier = Modifier, viewModel: MainScreenViewModel = viewModel { MainScreenViewModel(SharedPrefsReplyLog(context)) })` — à chaque `ON_RESUME` (`LifecycleResumeEffect`) : SMS via `ContextCompat.checkSelfPermission`, notifications via `NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)` ; demande SMS via `rememberLauncherForActivityResult(RequestMultiplePermissions())` ; accès notifications via `startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))`.
  - `@Composable internal fun MainScreen(state: MainScreenUiState, onRequestSms: () -> Unit, onOpenNotificationAccess: () -> Unit, modifier: Modifier = Modifier)` — sans état.
- Textes (`strings.xml`) : `sms_ok` = « SMS : réception et envoi autorisés », `sms_missing` = « SMS : autorisations manquantes », `request_sms` = « Autoriser les SMS », `notif_ok` = « RCS : accès aux notifications activé », `notif_missing` = « RCS : accès aux notifications désactivé », `open_notif_access` = « Activer l'accès aux notifications », `notif_hint` = « Si l'option est grisée : Infos de l'appli → ⋮ → Autoriser les paramètres restreints », `replies_title` = « Réponses envoyées », `no_replies` = « Aucune réponse envoyée pour l'instant », `channel_sms` = « SMS », `channel_messages` = « Messages ». Ligne d'historique : expéditeur + voie + date `dd/MM HH:mm`.

- [ ] **Step 1: Write the failing tests**

ViewModel (fake `ReplyLog` sur `MutableStateFlow`, `Dispatchers.setMain(UnconfinedTestDispatcher())`) :
```kotlin
@Test fun uiState_reflectsAccess() = runTest { vm.onAccessChecked(true, false); val s = vm.uiState.first { it.smsPermissionsGranted }; assertFalse(s.notificationAccessGranted) }
@Test fun uiState_showsReplies() = runTest { fake.add(ReplyEntry("0612345678", 1L, ReplyChannel.SMS)); assertEquals("0612345678", vm.uiState.first { it.replies.isNotEmpty() }.replies.first().sender) }
```
UI (`MainScreen(state, {}, {})`) :
```kotlin
@Test fun missingSms_showsButton()            // state() → onNodeWithText("Autoriser les SMS").assertExists()
@Test fun missingNotifAccess_showsButton()    // state() → onNodeWithText("Activer l'accès aux notifications").assertExists()
@Test fun allGranted_hidesButtons()           // state(true, true) → les deux boutons assertDoesNotExist()
@Test fun reply_isListed()                    // state(true, true, listOf(ReplyEntry("Marie", 0, ReplyChannel.MESSAGES))) → onNodeWithText("Marie", substring = true).assertExists()
```

- [ ] **Step 2: Run unit tests to verify failure** — `.\gradlew.bat :app:testDebugUnitTest` → FAIL (compilation).
- [ ] **Step 3: Implement ViewModel, écran, strings ; supprimer `DataRepository.kt` ; mettre à jour `Navigation.kt`.**
- [ ] **Step 4: Run unit tests** → PASS ; `.\gradlew.bat :app:compileDebugAndroidTestKotlin` → BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** — `git commit -m "Show SMS/notification access and reply history on main screen"`.

### Task 7: Vérification sur appareil

- [ ] **Step 1:** `adb devices` — un émulateur ou le téléphone doit apparaître. Sinon, s'arrêter et demander à l'utilisateur de brancher son téléphone (débogage USB) ou de lancer un émulateur.
- [ ] **Step 2:** `.\gradlew.bat installDebug connectedDebugAndroidTest` → tests UI PASS.
- [ ] **Step 3:** Accorder les accès : `adb shell pm grant com.lmb.nouga android.permission.RECEIVE_SMS`, idem `SEND_SMS`, puis `adb shell cmd notification allow_listener com.lmb.nouga/com.lmb.nouga.sms.MessagesNotificationListener`. Ouvrir l'appli : les deux statuts sont « autorisé / activé ». Fermer l'appli.
- [ ] **Step 4 (émulateur, SMS + anti-doublon):** `adb emu sms send 0612345678 "Ceci est un TEST"` ; `adb logcat -d -s SmsAutoReply` → une seule réponse envoyée, l'autre voie loguée comme doublon ; l'historique montre une ligne. `adb emu sms send 0612345678 bonjour` → rien.
- [ ] **Step 5 (téléphone réel, RCS):** l'utilisateur envoie « test » en RCS depuis un autre téléphone (conversation fermée sur le téléphone cible) et confirme la réception de « message test bien recu », une seule fois, et une ligne « Messages » dans l'historique. Puis un « test » en SMS → une seule réponse.
- [ ] **Step 6:** Rapport à l'utilisateur.
