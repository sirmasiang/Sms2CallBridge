# Réponse automatique aux messages « test » (SMS + RCS) — plan d'implémentation

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Répondre « test bien recu » au premier SMS/RCS contenant « test », puis « test en cours » aux suivants pendant 2 minutes, une réponse par message, même appli fermée ; afficher autorisations + historique.

**Architecture:** Un `BroadcastReceiver` sur `SMS_RECEIVED` (SMS) et un `NotificationListenerService` sur Google Messages (RCS uniquement : les SMS présents dans la boîte de réception sont ignorés) délèguent à une logique pure testée en JVM ; ils partagent une session de test (`TestSession`) et un historique (`ReplyLog`) en SharedPreferences, observé par le ViewModel de l'écran principal Compose.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, Navigation 3 (existant), androidx.core (`NotificationCompat`, `RemoteInput`), coroutines/Flow, JUnit4 + kotlinx-coroutines-test.

**Spec:** `docs/superpowers/specs/2026-12-28-sms-auto-reply-design.md`

## Global Constraints
- Package `com.lmb.nouga`, minSdk 26, compileSdk/targetSdk 37 (inchangés).
- Appareil cible : Motorola g50, **Android 12 (API 31)**. Tout chemin de code doit fonctionner sur API 31 ; les branches API ≥ 33 sont optionnelles.
- Textes exacts : première réponse `test bien recu`, réponses suivantes `test en cours`.
- Normalisation : minuscules + suppression de `\s`. Déclencheur : texte normalisé contient `test` **et** n'est égal à aucune des deux réponses normalisées.
- Session : `120_000` ms à partir de la première réponse ; à `now - start >= 120_000` la session est terminée.
- Expéditeur SMS répondable : aucune lettre et au moins 8 chiffres.
- Expéditeur RCS répondable : non vide ; s'il n'est fait que de chiffres/`+`/espaces, au moins 8 chiffres.
- Paquet Google Messages : `com.google.android.apps.messaging`.
- Détection « c'est un SMS » côté listener : SMS reçu dans la boîte de réception dans les `60_000` ms, au texte normalisé identique.
- Historique : 20 entrées max, plus récentes en premier.
- Permissions : `RECEIVE_SMS`, `SEND_SMS`, `READ_SMS` + accès aux notifications. Aucun service au premier plan.
- Build en ligne de commande : `$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"` avant `.\gradlew.bat`.

## Review Focus
- Nos réponses « test bien recu » / « test en cours » réapparaissent dans la notification Messages → aucune réponse (Task 1 `shouldReply_ownReplies`, Task 5 `fromSelf_noReply`).
- Un SMS « test » vu par le receiver **et** par la notification → une seule réponse (Task 5 `smsAlreadyInInbox_noReply` + vérif Task 7).
- Deux personnes envoient « test » à quelques secondes d'intervalle → « test bien recu » puis « test en cours » (Task 3 `secondWithinWindow_isBusy` + vérif Task 7).
- Notification reposée/mise à jour pour le même message → pas de deuxième réponse (Task 3 `SeenMessages` tests).
- Permission retirée ou action « Répondre » absente → pas de plantage, juste un log (Tasks 4 et 5).

---

### Task 1: Règles de réponse

**Files:**
- Create: `app/src/main/kotlin/com/lmb/nouga/sms/ReplyRules.kt`
- Test: `app/src/test/kotlin/com/lmb/nouga/sms/ReplyRulesTest.kt`

**Interfaces:**
- Produces: `object ReplyRules { const val FIRST_REPLY = "test bien recu"; const val BUSY_REPLY = "test en cours"; fun normalize(text: String): String; fun shouldReply(body: String): Boolean; fun isReplyableSender(address: String?): Boolean; fun isReplyableNotificationSender(name: String?): Boolean }`

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun shouldReply_lowercase() = assertTrue(ReplyRules.shouldReply("ceci est un test"))
@Test fun shouldReply_uppercase() = assertTrue(ReplyRules.shouldReply("TEST"))
@Test fun shouldReply_spaced() = assertTrue(ReplyRules.shouldReply("Te st"))
@Test fun shouldReply_noKeyword() = assertFalse(ReplyRules.shouldReply("bonjour"))
@Test fun shouldReply_empty() = assertFalse(ReplyRules.shouldReply(""))
@Test fun shouldReply_ownReplies() { assertFalse(ReplyRules.shouldReply("Test bien recu")); assertFalse(ReplyRules.shouldReply("test en cours")) }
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
- Produces: `data class SmsPart(val sender: String?, val body: String)`; `object IncomingSmsHandler { fun sendersToReply(parts: List<SmsPart>): List<String> }` — regroupe par expéditeur (ordre conservé), concatène les corps, renvoie les expéditeurs répondables dont le texte complet déclenche une réponse.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun singleMatchingSms_repliesToSender() =
  assertEquals(listOf("0612345678"), IncomingSmsHandler.sendersToReply(listOf(SmsPart("0612345678", "test"))))
@Test fun multipartMessage_repliesOnce() =
  assertEquals(listOf("0612345678"), IncomingSmsHandler.sendersToReply(listOf(SmsPart("0612345678", "un long te"), SmsPart("0612345678", "st ici"))))
@Test fun nonMatchingSms_noReply() =
  assertEquals(emptyList<String>(), IncomingSmsHandler.sendersToReply(listOf(SmsPart("0612345678", "salut"))))
@Test fun alphanumericSender_noReply() =
  assertEquals(emptyList<String>(), IncomingSmsHandler.sendersToReply(listOf(SmsPart("ORANGE", "test"))))
@Test fun emptyParts_noReply() = assertEquals(emptyList<String>(), IncomingSmsHandler.sendersToReply(emptyList()))
```
(`multipartMessage_repliesOnce` couvre aussi le mot-clé coupé entre deux parties.)

- [ ] **Step 2: Run to verify failure** — `--tests "com.lmb.nouga.sms.IncomingSmsHandlerTest"` → FAIL.
- [ ] **Step 3: Implement `IncomingSmsHandler.sendersToReply`.**
- [ ] **Step 4: Run tests** → PASS.
- [ ] **Step 5: Commit** — `git commit -m "Add incoming SMS handler"`.

### Task 3: Session de test et messages déjà vus

**Files:**
- Create: `app/src/main/kotlin/com/lmb/nouga/sms/TestSession.kt`
- Create: `app/src/main/kotlin/com/lmb/nouga/sms/SeenMessages.kt`
- Test: `app/src/test/kotlin/com/lmb/nouga/sms/TestSessionTest.kt`
- Test: `app/src/test/kotlin/com/lmb/nouga/sms/SeenMessagesTest.kt`

**Interfaces:**
- Consumes: `ReplyRules.FIRST_REPLY`, `ReplyRules.BUSY_REPLY`.
- Produces:
  - `enum class ReplyKind(val text: String) { FIRST(ReplyRules.FIRST_REPLY), BUSY(ReplyRules.BUSY_REPLY) }`
  - `object TestSession { const val DURATION_MS = 120_000L; fun next(sessionStart: Long?, now: Long): Pair<ReplyKind, Long> }` — `(FIRST, now)` si `sessionStart == null` ou `now - sessionStart >= DURATION_MS`, sinon `(BUSY, sessionStart)`.
  - `class SharedPrefsTestSession private constructor(context: Context) { @Synchronized fun nextReply(now: Long = System.currentTimeMillis()): ReplyKind; companion object { fun get(context: Context): SharedPrefsTestSession } }` — prefs `test_session`, clé `start` (Long, absent = null), écriture `commit()`.
  - `object SeenMessages { const val RETENTION_MS = 600_000L; fun tryMark(seen: Map<String, Long>, key: String, now: Long): Pair<Boolean, Map<String, Long>> }` — `(true, seen + key)` si clé absente, sinon `(false, seen)` ; purge les clés plus vieilles que `RETENTION_MS`.
  - `class SharedPrefsSeenMessages private constructor(context: Context) { @Synchronized fun tryMark(key: String, now: Long = System.currentTimeMillis()): Boolean; companion object { fun get(context: Context): SharedPrefsSeenMessages } }` — prefs `seen_messages`, une ligne `time|key` par entrée.

- [ ] **Step 1: Write the failing tests**

```kotlin
// TestSessionTest
@Test fun noSession_isFirst() = assertEquals(ReplyKind.FIRST to 1_000L, TestSession.next(null, 1_000))
@Test fun secondWithinWindow_isBusy() = assertEquals(ReplyKind.BUSY to 1_000L, TestSession.next(1_000, 30_000))
@Test fun justBeforeEnd_isBusy() = assertEquals(ReplyKind.BUSY, TestSession.next(0, 119_999).first)
@Test fun atEnd_isFirstAgain() = assertEquals(ReplyKind.FIRST to 120_000L, TestSession.next(0, 120_000))
@Test fun busyDoesNotExtendSession() { val (_, s) = TestSession.next(0, 100_000); assertEquals(ReplyKind.FIRST, TestSession.next(s, 125_000).first) }
@Test fun replyTexts() { assertEquals("test bien recu", ReplyKind.FIRST.text); assertEquals("test en cours", ReplyKind.BUSY.text) }
// SeenMessagesTest
@Test fun newKey_marked() = assertTrue(SeenMessages.tryMark(emptyMap(), "k1", 0).first)
@Test fun sameKey_rejected() { val (_, s) = SeenMessages.tryMark(emptyMap(), "k1", 0); assertFalse(SeenMessages.tryMark(s, "k1", 5_000).first) }
@Test fun oldKeys_purged() { val (_, s) = SeenMessages.tryMark(mapOf("old" to 0L), "k1", 700_000); assertEquals(setOf("k1"), s.keys) }
```

- [ ] **Step 2: Run to verify failure** — `--tests "com.lmb.nouga.sms.TestSessionTest" --tests "com.lmb.nouga.sms.SeenMessagesTest"` → FAIL.
- [ ] **Step 3: Implement `TestSession.kt` et `SeenMessages.kt`.**
- [ ] **Step 4: Run tests** → PASS.
- [ ] **Step 5: Commit** — `git commit -m "Add test session and seen-message tracking"`.

### Task 4: Historique + receiver SMS + manifeste

**Files:**
- Create: `app/src/main/kotlin/com/lmb/nouga/data/ReplyLog.kt`
- Create: `app/src/main/kotlin/com/lmb/nouga/sms/SmsAutoReplyReceiver.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Test: `app/src/test/kotlin/com/lmb/nouga/data/ReplyLogTest.kt`

**Interfaces:**
- Consumes: `IncomingSmsHandler`, `SmsPart`, `SharedPrefsTestSession`, `ReplyKind`.
- Produces:
  - `enum class ReplyChannel { SMS, MESSAGES }`
  - `data class ReplyEntry(val sender: String, val timestampMillis: Long, val channel: ReplyChannel, val kind: ReplyKind)`
  - `interface ReplyLog { val entries: Flow<List<ReplyEntry>>; fun add(entry: ReplyEntry) }`
  - `object ReplyLogCodec { const val MAX_ENTRIES = 20; fun encode(entries: List<ReplyEntry>): String; fun decode(raw: String?): List<ReplyEntry>; fun prepend(entries: List<ReplyEntry>, entry: ReplyEntry): List<ReplyEntry> }` — une ligne `timestamp|channel|kind|sender` (découper en 4 au maximum : le sender peut contenir `|`) ; lignes invalides ignorées ; `prepend` met en tête et tronque à 20.
  - `class SharedPrefsReplyLog(context: Context) : ReplyLog` — prefs `reply_log`, clé `entries` ; `entries` = `callbackFlow` sur `OnSharedPreferenceChangeListener` émettant la valeur initiale.
  - `class SmsAutoReplyReceiver : BroadcastReceiver`

- [ ] **Step 1: Write the failing tests** (`ReplyLogTest`)

```kotlin
@Test fun encodeDecode_roundTrip() { val l = listOf(ReplyEntry("0612345678", 1000L, ReplyChannel.SMS, ReplyKind.FIRST), ReplyEntry("Marie|Pro", 2000L, ReplyChannel.MESSAGES, ReplyKind.BUSY)); assertEquals(l, ReplyLogCodec.decode(ReplyLogCodec.encode(l))) }
@Test fun decode_nullOrGarbage_isEmpty() { assertEquals(emptyList<ReplyEntry>(), ReplyLogCodec.decode(null)); assertEquals(emptyList<ReplyEntry>(), ReplyLogCodec.decode("abc")) }
@Test fun prepend_newestFirst() = assertEquals("B", ReplyLogCodec.prepend(listOf(ReplyEntry("A", 1, ReplyChannel.SMS, ReplyKind.FIRST)), ReplyEntry("B", 2, ReplyChannel.SMS, ReplyKind.BUSY)).first().sender)
@Test fun prepend_capsAt20() = assertEquals(20, ReplyLogCodec.prepend(List(20) { ReplyEntry("$it", it.toLong(), ReplyChannel.SMS, ReplyKind.FIRST) }, ReplyEntry("x", 99, ReplyChannel.SMS, ReplyKind.FIRST)).size)
```

- [ ] **Step 2: Run to verify failure** — `--tests "com.lmb.nouga.data.ReplyLogTest"` → FAIL.
- [ ] **Step 3: Implement `ReplyLog.kt`.**
- [ ] **Step 4: Run tests** → PASS.
- [ ] **Step 5: Implement `SmsAutoReplyReceiver.onReceive`** — ignore toute action ≠ `Telephony.Sms.Intents.SMS_RECEIVED_ACTION` ; parties via `Telephony.Sms.Intents.getMessagesFromIntent(intent)` → `SmsPart(originatingAddress, messageBody ?: "")` ; subId = `intent.getIntExtra("subscription", SubscriptionManager.getDefaultSmsSubscriptionId())` ; SmsManager = API ≥ 31 : `context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)`, sinon `SmsManager.getSmsManagerForSubscriptionId(subId)` ; pour chaque expéditeur : `kind = SharedPrefsTestSession.get(context).nextReply()`, `sendTextMessage(address, null, kind.text, null, null)`, puis `SharedPrefsReplyLog(context).add(ReplyEntry(address, now, ReplyChannel.SMS, kind))` ; `SecurityException`/`IllegalArgumentException` attrapées et loguées (tag `SmsAutoReply`).
- [ ] **Step 6: Manifest** — `<uses-feature android:name="android.hardware.telephony" android:required="false"/>`, `uses-permission` `RECEIVE_SMS`, `SEND_SMS`, `READ_SMS`, et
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
- Consumes: `ReplyRules`, `SharedPrefsTestSession`, `SharedPrefsSeenMessages`, `SharedPrefsReplyLog`, `ReplyEntry`, `ReplyChannel.MESSAGES`, `ReplyKind`.
- Produces:
  - `data class NotificationMessage(val packageName: String, val sender: String?, val text: String, val fromSelf: Boolean, val isGroupSummary: Boolean, val hasReplyAction: Boolean, val isKnownSms: Boolean)`
  - `object NotificationReplyDecider { const val MESSAGES_PACKAGE = "com.google.android.apps.messaging"; const val SMS_MATCH_WINDOW_MS = 60_000L; fun shouldReply(message: NotificationMessage): Boolean; fun matchesRecentSms(text: String, inboxBodies: List<String>): Boolean }` — `shouldReply` vrai seulement si bon paquet, pas résumé de groupe, pas `fromSelf`, pas `isKnownSms`, action Répondre présente, `isReplyableNotificationSender(sender)` et `shouldReply(text)`. `matchesRecentSms` compare les textes normalisés.
  - `class MessagesNotificationListener : NotificationListenerService`

- [ ] **Step 1: Write the failing tests** (base `ok = NotificationMessage(MESSAGES_PACKAGE, "Marie", "test", false, false, true, false)`)

```kotlin
@Test fun matchingMessage_replies() = assertTrue(NotificationReplyDecider.shouldReply(ok))
@Test fun otherApp_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(packageName = "com.whatsapp")))
@Test fun fromSelf_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(fromSelf = true)))
@Test fun ownReplyText_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(text = "test en cours")))
@Test fun smsAlreadyInInbox_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(isKnownSms = true)))
@Test fun groupSummary_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(isGroupSummary = true)))
@Test fun noReplyAction_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(hasReplyAction = false)))
@Test fun shortCodeSender_noReply() = assertFalse(NotificationReplyDecider.shouldReply(ok.copy(sender = "36173")))
@Test fun recentSms_matchesIgnoringCaseAndSpaces() = assertTrue(NotificationReplyDecider.matchesRecentSms("Ceci est un TEST", listOf("ceci est un test")))
@Test fun recentSms_noMatch() = assertFalse(NotificationReplyDecider.matchesRecentSms("test", listOf("bonjour")))
```

- [ ] **Step 2: Run to verify failure** — `--tests "com.lmb.nouga.sms.NotificationReplyDeciderTest"` → FAIL.
- [ ] **Step 3: Implement `NotificationReplyDecider`.**
- [ ] **Step 4: Run tests** → PASS.
- [ ] **Step 5: Implement `MessagesNotificationListener.onNotificationPosted(sbn)`**:
  - ignorer si `sbn.packageName != MESSAGES_PACKAGE` ;
  - `style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(sbn.notification)` ; dernier message `msg = style?.messages?.lastOrNull()` → `text`, `sender = msg.person?.name?.toString() ?: style.conversationTitle?.toString()`, `fromSelf = msg.person == null || msg.person?.key == style.user.key` ; sans style : `EXTRA_TITLE` / `EXTRA_TEXT`, `fromSelf = false` ;
  - clé du message = `"${sbn.key}|${msg?.timestamp ?: sbn.postTime}|${ReplyRules.normalize(text)}"` ;
  - `isKnownSms` : si `READ_SMS` non accordée → log + return ; sinon requête `Telephony.Sms.Inbox.CONTENT_URI`, projection `BODY`, sélection `DATE > ?` avec `now - SMS_MATCH_WINDOW_MS`, puis `matchesRecentSms(text, bodies)` ;
  - action Répondre = première action de `NotificationCompat.getAction(n, i)` avec `remoteInputs` non vides (préférer `semanticAction == SEMANTIC_ACTION_REPLY`) ;
  - si `shouldReply(...)` et `SharedPrefsSeenMessages.get(this).tryMark(key)` : `kind = SharedPrefsTestSession.get(this).nextReply()` ; remplir via `RemoteInput.addResultsToIntent(action.remoteInputs, fillIn, Bundle().apply { action.remoteInputs.forEach { putCharSequence(it.resultKey, kind.text) } })` ; `action.actionIntent.send(this, 0, fillIn)` ; `SharedPrefsReplyLog(this).add(ReplyEntry(sender, now, ReplyChannel.MESSAGES, kind))` ;
  - attraper `PendingIntent.CanceledException` et `RuntimeException` → log (tag `SmsAutoReply`).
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
- Consumes: `ReplyLog`, `ReplyEntry`, `ReplyChannel`, `ReplyKind`, `SharedPrefsReplyLog`.
- Produces:
  - `data class MainScreenUiState(val smsPermissionsGranted: Boolean = false, val notificationAccessGranted: Boolean = false, val replies: List<ReplyEntry> = emptyList())`
  - `class MainScreenViewModel(replyLog: ReplyLog) : ViewModel { val uiState: StateFlow<MainScreenUiState>; fun onAccessChecked(smsGranted: Boolean, notificationAccess: Boolean) }` — combine un `MutableStateFlow` et `replyLog.entries`, `stateIn(WhileSubscribed(5000), MainScreenUiState())`.
  - `@Composable fun MainScreen(modifier: Modifier = Modifier, viewModel: MainScreenViewModel = viewModel { MainScreenViewModel(SharedPrefsReplyLog(context)) })` — à chaque `ON_RESUME` (`LifecycleResumeEffect`) : SMS = les 3 permissions via `ContextCompat.checkSelfPermission`, notifications via `NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)` ; demande SMS via `rememberLauncherForActivityResult(RequestMultiplePermissions())` ; accès notifications via `startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))`.
  - `@Composable internal fun MainScreen(state: MainScreenUiState, onRequestSms: () -> Unit, onOpenNotificationAccess: () -> Unit, modifier: Modifier = Modifier)` — sans état.
- Textes (`strings.xml`) : `sms_ok` = « SMS : réception, lecture et envoi autorisés », `sms_missing` = « SMS : autorisations manquantes », `request_sms` = « Autoriser les SMS », `notif_ok` = « RCS : accès aux notifications activé », `notif_missing` = « RCS : accès aux notifications désactivé », `open_notif_access` = « Activer l'accès aux notifications », `notif_hint` = « Si l'option est grisée : Infos de l'appli → ⋮ → Autoriser les paramètres restreints » (affiché seulement si `Build.VERSION.SDK_INT >= 33` : la restriction n'existe pas sur Android 12), `replies_title` = « Réponses envoyées », `no_replies` = « Aucune réponse envoyée pour l'instant », `channel_sms` = « SMS », `channel_messages` = « Messages ». Ligne d'historique : expéditeur · voie · texte envoyé (`kind.text`) · date `dd/MM HH:mm`.

- [ ] **Step 1: Write the failing tests**

ViewModel (fake `ReplyLog` sur `MutableStateFlow`, `Dispatchers.setMain(UnconfinedTestDispatcher())`) :
```kotlin
@Test fun uiState_reflectsAccess() = runTest { vm.onAccessChecked(true, false); val s = vm.uiState.first { it.smsPermissionsGranted }; assertFalse(s.notificationAccessGranted) }
@Test fun uiState_showsReplies() = runTest { fake.add(ReplyEntry("0612345678", 1L, ReplyChannel.SMS, ReplyKind.FIRST)); assertEquals("0612345678", vm.uiState.first { it.replies.isNotEmpty() }.replies.first().sender) }
```
UI (`MainScreen(state, {}, {})`) :
```kotlin
@Test fun missingSms_showsButton()            // state() → onNodeWithText("Autoriser les SMS").assertExists()
@Test fun missingNotifAccess_showsButton()    // state() → onNodeWithText("Activer l'accès aux notifications").assertExists()
@Test fun allGranted_hidesButtons()           // state(true, true) → les deux boutons assertDoesNotExist()
@Test fun reply_isListed()                    // state(true, true, listOf(ReplyEntry("Marie", 0, ReplyChannel.MESSAGES, ReplyKind.BUSY))) → onNodeWithText("Marie", substring = true).assertExists() ; onNodeWithText("test en cours", substring = true).assertExists()
```

- [ ] **Step 2: Run unit tests to verify failure** — `.\gradlew.bat :app:testDebugUnitTest` → FAIL (compilation).
- [ ] **Step 3: Implement ViewModel, écran, strings ; supprimer `DataRepository.kt` ; mettre à jour `Navigation.kt`.**
- [ ] **Step 4: Run unit tests** → PASS ; `.\gradlew.bat :app:compileDebugAndroidTestKotlin` → BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** — `git commit -m "Show SMS/notification access and reply history on main screen"`.

### Task 7: Vérification sur appareil

- [ ] **Step 1:** `adb devices` — le Motorola g50 (débogage USB activé) et/ou un émulateur API 31 doit apparaître. Sinon, s'arrêter et demander à l'utilisateur de brancher son téléphone. Sur le g50 : `adb shell getprop ro.build.version.sdk` → `31`, et `adb shell cmd role get-role-holders android.app.role.SMS` → `com.google.android.apps.messaging` (sinon prévenir l'utilisateur : le RCS ne sera pas capté).
- [ ] **Step 2:** `.\gradlew.bat installDebug connectedDebugAndroidTest` → tests UI PASS.
- [ ] **Step 3:** Accorder les accès : `adb shell pm grant com.lmb.nouga android.permission.RECEIVE_SMS`, idem `SEND_SMS` et `READ_SMS`, puis `adb shell cmd notification allow_listener com.lmb.nouga/com.lmb.nouga.sms.MessagesNotificationListener`. Ouvrir l'appli : les deux statuts sont « autorisé / activé ». Fermer l'appli.
- [ ] **Step 4 (émulateur, SMS):** `adb emu sms send 0612345678 "Ceci est un TEST"` puis `adb emu sms send 0698765432 test` ; `adb logcat -d -s SmsAutoReply` → première réponse « test bien recu » à 0612345678, « test en cours » à 0698765432, et le listener logue les deux notifications comme SMS déjà traités ; l'historique montre deux lignes. `adb emu sms send 0612345678 bonjour` → rien.
- [ ] **Step 5 (téléphone réel, RCS):** l'utilisateur envoie « test » en RCS depuis un autre téléphone (conversation fermée sur le téléphone cible) → « test bien recu » une seule fois ; un second « test » dans les 2 minutes → « test en cours » ; après 2 minutes → « test bien recu ». Puis un « test » en SMS → une seule réponse.
- [ ] **Step 6:** Rapport à l'utilisateur.
