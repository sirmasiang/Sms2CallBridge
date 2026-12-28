# Réponse automatique aux SMS « test » — plan d'implémentation

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Répondre « message test bien recu » à tout SMS reçu contenant « test », même appli fermée, et afficher permissions + historique.

**Architecture:** Un `BroadcastReceiver` déclaré dans le manifeste sur `SMS_RECEIVED` délègue à une logique pure (`ReplyRules`, `IncomingSmsHandler`) testée en JVM, envoie via `SmsManager` de la SIM qui a reçu, et enregistre l'envoi dans un `ReplyLog` (SharedPreferences) observé par le ViewModel de l'écran principal Compose.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, Navigation 3 (existant), coroutines/Flow, JUnit4 + kotlinx-coroutines-test.

**Spec:** `docs/superpowers/specs/2026-12-28-sms-auto-reply-design.md`

## Global Constraints
- Package `com.lmb.nouga`, minSdk 26, compileSdk/targetSdk 37 (inchangés).
- Texte de réponse exact : `message test bien recu`.
- Déclencheur : le corps, en minuscules et sans espaces (`\s`), contient `test`.
- Expéditeur « répondable » : aucune lettre et au moins 8 chiffres.
- Historique : 20 entrées max, les plus récentes en premier.
- Permissions : `RECEIVE_SMS`, `SEND_SMS` uniquement. Aucun service au premier plan.
- Build en ligne de commande : `$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"` avant `.\gradlew.bat`.

## Review Focus
- SMS long en plusieurs parties contenant « test » → une seule réponse (test Task 2 `multipartMessage_repliesOnce`).
- « TEST », « Te st » → réponse ; « bonjour » → rien (tests Task 1).
- Expéditeur alphanumérique (« ORANGE ») ou numéro court (« 36173 ») → aucune réponse (tests Task 1).
- Permission SEND_SMS retirée après coup → le receiver ne plante pas (`SecurityException` attrapée et loguée, Task 3).
- Téléphone double SIM → réponse envoyée par la SIM qui a reçu le message (extra `subscription`, Task 3 ; vérif manuelle Task 5).

---

### Task 1: Règles de réponse

**Files:**
- Create: `app/src/main/kotlin/com/lmb/nouga/sms/ReplyRules.kt`
- Test: `app/src/test/kotlin/com/lmb/nouga/sms/ReplyRulesTest.kt`

**Interfaces:**
- Produces: `object ReplyRules { const val REPLY_TEXT = "message test bien recu"; fun shouldReply(body: String): Boolean; fun isReplyableSender(address: String?): Boolean }`

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun shouldReply_lowercase() = assertTrue(ReplyRules.shouldReply("ceci est un test"))
@Test fun shouldReply_uppercase() = assertTrue(ReplyRules.shouldReply("TEST"))
@Test fun shouldReply_spaced() = assertTrue(ReplyRules.shouldReply("Te st"))
@Test fun shouldReply_noKeyword() = assertFalse(ReplyRules.shouldReply("bonjour"))
@Test fun shouldReply_empty() = assertFalse(ReplyRules.shouldReply(""))
@Test fun sender_mobileNumber() = assertTrue(ReplyRules.isReplyableSender("+33612345678"))
@Test fun sender_localNumber() = assertTrue(ReplyRules.isReplyableSender("0612345678"))
@Test fun sender_alphanumeric() = assertFalse(ReplyRules.isReplyableSender("ORANGE"))
@Test fun sender_shortCode() = assertFalse(ReplyRules.isReplyableSender("36173"))
@Test fun sender_null() = assertFalse(ReplyRules.isReplyableSender(null))
```

- [ ] **Step 2: Run to verify failure** — `.\gradlew.bat :app:testDebugUnitTest --tests "com.lmb.nouga.sms.ReplyRulesTest"` → FAIL (unresolved `ReplyRules`).
- [ ] **Step 3: Implement `ReplyRules`** as per Global Constraints.
- [ ] **Step 4: Run tests** — same command → PASS.
- [ ] **Step 5: Commit** — `git commit -m "Add SMS reply rules"`.

### Task 2: Traitement des SMS entrants

**Files:**
- Create: `app/src/main/kotlin/com/lmb/nouga/sms/IncomingSmsHandler.kt`
- Test: `app/src/test/kotlin/com/lmb/nouga/sms/IncomingSmsHandlerTest.kt`

**Interfaces:**
- Consumes: `ReplyRules` (Task 1).
- Produces: `data class SmsPart(val sender: String?, val body: String)`; `object IncomingSmsHandler { fun recipientsToReply(parts: List<SmsPart>): List<String> }` — regroupe les parties par expéditeur (ordre conservé), concatène les corps, renvoie chaque expéditeur répondable dont le texte complet déclenche une réponse, sans doublon.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun singleMatchingSms_repliesToSender() =
  assertEquals(listOf("0612345678"), IncomingSmsHandler.recipientsToReply(listOf(SmsPart("0612345678", "test"))))
@Test fun multipartMessage_repliesOnce() =
  assertEquals(listOf("0612345678"), IncomingSmsHandler.recipientsToReply(listOf(SmsPart("0612345678", "un long te"), SmsPart("0612345678", "st ici"))))
@Test fun nonMatchingSms_noReply() =
  assertEquals(emptyList<String>(), IncomingSmsHandler.recipientsToReply(listOf(SmsPart("0612345678", "salut"))))
@Test fun alphanumericSender_noReply() =
  assertEquals(emptyList<String>(), IncomingSmsHandler.recipientsToReply(listOf(SmsPart("ORANGE", "test"))))
@Test fun emptyParts_noReply() = assertEquals(emptyList<String>(), IncomingSmsHandler.recipientsToReply(emptyList()))
```
(`multipartMessage_repliesOnce` couvre aussi le mot-clé coupé entre deux parties : « te » + « st ».)

- [ ] **Step 2: Run to verify failure** — `--tests "com.lmb.nouga.sms.IncomingSmsHandlerTest"` → FAIL.
- [ ] **Step 3: Implement `IncomingSmsHandler.recipientsToReply`.**
- [ ] **Step 4: Run tests** → PASS.
- [ ] **Step 5: Commit** — `git commit -m "Add incoming SMS handler"`.

### Task 3: Historique des réponses + receiver + manifeste

**Files:**
- Create: `app/src/main/kotlin/com/lmb/nouga/data/ReplyLog.kt`
- Create: `app/src/main/kotlin/com/lmb/nouga/sms/SmsAutoReplyReceiver.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Test: `app/src/test/kotlin/com/lmb/nouga/data/ReplyLogTest.kt`

**Interfaces:**
- Consumes: `IncomingSmsHandler`, `SmsPart`, `ReplyRules.REPLY_TEXT`.
- Produces:
  - `data class ReplyEntry(val address: String, val timestampMillis: Long)`
  - `interface ReplyLog { val entries: Flow<List<ReplyEntry>>; fun add(entry: ReplyEntry) }`
  - `object ReplyLogCodec { const val MAX_ENTRIES = 20; fun encode(entries: List<ReplyEntry>): String; fun decode(raw: String?): List<ReplyEntry>; fun prepend(entries: List<ReplyEntry>, entry: ReplyEntry): List<ReplyEntry> }` — une ligne par entrée `timestamp|address` ; `decode` ignore les lignes invalides ; `prepend` met l'entrée en tête et tronque à 20.
  - `class SharedPrefsReplyLog(context: Context) : ReplyLog` — fichier prefs `reply_log`, clé `entries`; `entries` = `callbackFlow` sur `OnSharedPreferenceChangeListener` émettant la valeur initiale.
  - `class SmsAutoReplyReceiver : BroadcastReceiver`

- [ ] **Step 1: Write the failing tests** (`ReplyLogTest`)

```kotlin
@Test fun encodeDecode_roundTrip() { val l = listOf(ReplyEntry("0612345678", 1000L)); assertEquals(l, ReplyLogCodec.decode(ReplyLogCodec.encode(l))) }
@Test fun decode_nullOrGarbage_isEmpty() { assertEquals(emptyList<ReplyEntry>(), ReplyLogCodec.decode(null)); assertEquals(emptyList<ReplyEntry>(), ReplyLogCodec.decode("abc")) }
@Test fun prepend_newestFirst() = assertEquals("B", ReplyLogCodec.prepend(listOf(ReplyEntry("A", 1)), ReplyEntry("B", 2)).first().address)
@Test fun prepend_capsAt20() = assertEquals(20, ReplyLogCodec.prepend(List(20) { ReplyEntry("$it", it.toLong()) }, ReplyEntry("x", 99)).size)
```

- [ ] **Step 2: Run to verify failure** — `--tests "com.lmb.nouga.data.ReplyLogTest"` → FAIL.
- [ ] **Step 3: Implement `ReplyLog.kt`.**
- [ ] **Step 4: Run tests** → PASS.
- [ ] **Step 5: Implement `SmsAutoReplyReceiver.onReceive`** — ignore toute action ≠ `Telephony.Sms.Intents.SMS_RECEIVED_ACTION`; parties via `Telephony.Sms.Intents.getMessagesFromIntent(intent)` → `SmsPart(originatingAddress, messageBody ?: "")`; subId = `intent.getIntExtra("subscription", SubscriptionManager.getDefaultSmsSubscriptionId())`; SmsManager = API ≥ 31 : `context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)`, sinon `SmsManager.getSmsManagerForSubscriptionId(subId)`; pour chaque destinataire : `sendTextMessage(addr, null, REPLY_TEXT, null, null)` puis `SharedPrefsReplyLog(context).add(ReplyEntry(addr, System.currentTimeMillis()))`; `SecurityException`/`IllegalArgumentException` attrapées et loguées (tag `SmsAutoReply`).
- [ ] **Step 6: Manifest** — ajouter `<uses-feature android:name="android.hardware.telephony" android:required="false"/>`, `uses-permission` `RECEIVE_SMS` et `SEND_SMS`, et
  `<receiver android:name=".sms.SmsAutoReplyReceiver" android:exported="true" android:permission="android.permission.BROADCAST_SMS"><intent-filter><action android:name="android.provider.Telephony.SMS_RECEIVED"/></intent-filter></receiver>`.
- [ ] **Step 7: Build** — `.\gradlew.bat assembleDebug` → BUILD SUCCESSFUL.
- [ ] **Step 8: Commit** — `git commit -m "Add SMS auto-reply receiver and reply log"`.

### Task 4: Écran principal (permissions + historique)

**Files:**
- Modify: `app/src/main/kotlin/com/lmb/nouga/ui/main/MainScreenViewModel.kt`
- Modify: `app/src/main/kotlin/com/lmb/nouga/ui/main/MainScreen.kt`
- Modify: `app/src/main/kotlin/com/lmb/nouga/Navigation.kt` (appel `MainScreen()` sans `onItemClick`)
- Modify: `app/src/main/res/values/strings.xml`
- Delete: `app/src/main/kotlin/com/lmb/nouga/data/DataRepository.kt`
- Test: `app/src/test/kotlin/com/lmb/nouga/ui/main/MainScreenViewModelTest.kt` (réécrit)
- Test: `app/src/androidTest/kotlin/com/lmb/nouga/ui/main/MainScreenTest.kt` (réécrit)

**Interfaces:**
- Consumes: `ReplyLog`, `ReplyEntry`, `SharedPrefsReplyLog` (Task 3).
- Produces:
  - `data class MainScreenUiState(val permissionsGranted: Boolean = false, val replies: List<ReplyEntry> = emptyList())`
  - `class MainScreenViewModel(replyLog: ReplyLog) : ViewModel { val uiState: StateFlow<MainScreenUiState>; fun onPermissionsChecked(granted: Boolean) }` — combine un `MutableStateFlow<Boolean>` et `replyLog.entries`, `stateIn(WhileSubscribed(5000), MainScreenUiState())`.
  - `@Composable fun MainScreen(modifier: Modifier = Modifier, viewModel: MainScreenViewModel = viewModel { MainScreenViewModel(SharedPrefsReplyLog(context)) })` — vérifie les permissions via `ContextCompat.checkSelfPermission` au démarrage et à chaque `ON_RESUME` (`LifecycleResumeEffect`), demande via `rememberLauncherForActivityResult(RequestMultiplePermissions())`.
  - `@Composable internal fun MainScreen(state: MainScreenUiState, onRequestPermissions: () -> Unit, modifier: Modifier = Modifier)` — sans état.
- Textes (`strings.xml`) : `permissions_ok` = « Réception et envoi de SMS autorisés », `permissions_missing` = « Autorisations SMS manquantes », `request_permissions` = « Autoriser les SMS », `replies_title` = « Réponses envoyées », `no_replies` = « Aucune réponse envoyée pour l'instant ». Ligne d'historique : numéro + date `dd/MM HH:mm`.

- [ ] **Step 1: Write the failing tests**

ViewModel (fake `ReplyLog` à base de `MutableStateFlow`, `Dispatchers.setMain(UnconfinedTestDispatcher())`) :
```kotlin
@Test fun uiState_reflectsPermission() = runTest { vm.onPermissionsChecked(true); assertTrue(vm.uiState.first { it.permissionsGranted }.permissionsGranted) }
@Test fun uiState_showsReplies() = runTest { fake.add(ReplyEntry("0612345678", 1L)); assertEquals("0612345678", vm.uiState.first { it.replies.isNotEmpty() }.replies.first().address) }
```
UI (`MainScreen(state, onRequestPermissions = {})`) :
```kotlin
@Test fun missingPermissions_showsButton() // state(permissionsGranted=false) → onNodeWithText("Autoriser les SMS").assertExists()
@Test fun grantedPermissions_hidesButton() // state(true) → onNodeWithText("Autoriser les SMS").assertDoesNotExist()
@Test fun reply_isListed() // state(true, listOf(ReplyEntry("0612345678", 0))) → onNodeWithText("0612345678", substring = true).assertExists()
```

- [ ] **Step 2: Run unit tests to verify failure** — `.\gradlew.bat :app:testDebugUnitTest` → FAIL (compilation).
- [ ] **Step 3: Implement ViewModel, écran, strings ; supprimer `DataRepository.kt` ; mettre à jour `Navigation.kt`.**
- [ ] **Step 4: Run unit tests** → PASS ; `.\gradlew.bat :app:compileDebugAndroidTestKotlin` → BUILD SUCCESSFUL (tests UI exécutés en Task 5 si un appareil est connecté).
- [ ] **Step 5: Commit** — `git commit -m "Show SMS permissions and reply history on main screen"`.

### Task 5: Vérification sur appareil

- [ ] **Step 1:** `adb devices` — un émulateur ou le téléphone doit apparaître. Sinon, s'arrêter et demander à l'utilisateur de brancher son téléphone (débogage USB) ou de lancer un émulateur.
- [ ] **Step 2:** `.\gradlew.bat installDebug connectedDebugAndroidTest` → tests UI PASS.
- [ ] **Step 3:** Lancer l'appli, accorder les permissions (`adb shell pm grant com.lmb.nouga android.permission.RECEIVE_SMS` et `SEND_SMS` si besoin), fermer l'appli.
- [ ] **Step 4 (émulateur):** `adb emu sms send 0612345678 "Ceci est un TEST"` puis `adb logcat -d -s SmsAutoReply` et rouvrir l'appli → une ligne « 0612345678 » dans l'historique. `adb emu sms send 0612345678 bonjour` → rien de nouveau. **(téléphone réel):** l'utilisateur envoie « test » depuis un autre téléphone et confirme la réception de « message test bien recu ».
- [ ] **Step 5:** Commit final éventuel ; rapport à l'utilisateur.
