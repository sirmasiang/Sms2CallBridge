# Commande « ouvrir » Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Un SMS/RCS contenant « ouvrir » répond, lance My Intratone, appuie en (350, 510), puis revient à l'accueil.

**Architecture:** `ReplyRules.command()` classe le message (OPEN prioritaire sur TEST). Une session persistée de 25 s
choisit `OPEN` ou `OPEN_BUSY`, comme la session « test ». Le receiver SMS et l'écoute des notifications passent par
`CommandProcessor` ; sur `OPEN`, `GateOpener` délègue la séquence au `GateAccessibilityService`.

**Tech Stack:** Kotlin, AccessibilityService (dispatchGesture, performGlobalAction), JUnit4.

**Spec:** docs/superpowers/specs/2026-12-28-ouvrir-portail-design.md

## Global Constraints

- Textes exacts : `Ouverture du portail en cours. Si rien ne se passe, veillez ré-essayer dans 30 secondes.` et
  `portail deja en cours d'ouverture`.
- Paquet `com.cogelec.notificationpush` ; appui (350f, 510f) 100 ms ; 10 s avant l'appui ; 10 s après l'appui → Accueil.
- Fenêtre « ouverture en cours » : 25 s, persistée. Wake lock 25 s.
- g50 Android 12 (API 31). Commit par chemin uniquement ; ne pas toucher aux fichiers gradle/.idea de l'utilisateur.

## Review Focus

- « ouvrir » + « test » dans le même message → uniquement OPEN.
- Nos deux réponses « ouvrir » ne redéclenchent rien (anti-boucle).
- Fenêtre 25 s ≥ durée réelle de la séquence (10 s + 100 ms + 10 s).
- Service d'accessibilité absent → pas de crash, journalisé.
- Doublon SMS/RCS d'un « ouvrir » → une seule séquence (SmsClaims via `shouldReply`).

---

### Task 1: Règles et session « ouvrir »

**Files:** Modify `sms/ReplyRules.kt`, `sms/TestSession.kt` ; Test `ReplyRulesTest.kt`, `TestSessionTest.kt`, new `OpenSessionTest.kt`.

**Produces:** `enum class Command { OPEN, TEST }` ; `ReplyRules.command(body): Command?` ; `ReplyRules.OPEN_REPLY`,
`OPEN_BUSY_REPLY` ; `ReplyKind.OPEN`, `ReplyKind.OPEN_BUSY` ; `OpenSession.next(start, now)` (DURATION_MS 25 000) ;
`SharedPrefsReplySession.test(ctx)` / `.open(ctx)` avec `nextReply()` (remplace `SharedPrefsTestSession`).

- [ ] Tests : `command("Ouvrir")==OPEN`, `command("ouvir")==OPEN`, `command("ouvrir test")==OPEN`, `command("test")==TEST`,
  `command("bonjour")==null`, nos 4 réponses → null ; `OpenSession.next(null,0)==OPEN to 0`, `next(0,24_999).first==OPEN_BUSY`,
  `next(0,25_000)==OPEN to 25_000`. Voir RED, implémenter, voir GREEN, commit.

### Task 2: SMS et notifications par commande

**Files:** Modify `sms/IncomingSmsHandler.kt`, `sms/NotificationReplyDecider.kt` ; tests associés.

**Produces:** `data class SmsCommand(val sender: String, val command: Command)` ; `IncomingSmsHandler.commandsToReply(parts): List<SmsCommand>`.

- [ ] Tests : SMS « ouvrir » → `SmsCommand(sender, OPEN)` ; « test » → TEST ; multi-parties « ouv » + « rir » → une OPEN ;
  `triggerBodies` inclut « ouvrir » ; notification « ouvrir » non rejetée. RED → GREEN → commit.

### Task 3: Séquence d'ouverture et branchement

**Files:** Create `gate/GateSequence.kt`, `gate/GateAccessibilityService.kt`, `gate/GateOpener.kt`,
`sms/CommandProcessor.kt`, `res/xml/gate_accessibility_service.xml` ; Modify receiver, listener, manifest, strings ;
Test `gate/GateSequenceTest.kt`.

- [ ] Test : `OpenSession.DURATION_MS >= TAP_DELAY_MS + TAP_DURATION_MS + HOME_DELAY_MS` et constantes exactes. RED → GREEN.
- [ ] `CommandProcessor.replyFor(ctx, command): ReplyKind` ; `afterReply(ctx, kind)` lance `GateOpener.open` si `OPEN`.
- [ ] Manifest : `WAKE_LOCK`, `<queries>` du paquet Intratone, service BIND_ACCESSIBILITY_SERVICE + meta-data.
- [ ] `assembleDebug` OK, tous les tests JVM verts, commit.

### Task 4: Carte d'accès accessibilité

**Files:** Modify `ui/main/MainScreen.kt`, `MainScreenViewModel.kt`, strings ; tests VM et `MainScreenTest`.

- [ ] Test VM : `onAccessChecked(sms, notif, accessibility)` → `accessibilityEnabled`. Test UI : bouton affiché si désactivé.
  RED → GREEN → commit.

## Vérification finale

- Tests JVM, `connectedDebugAndroidTest` sur l'émulateur, installation sur le g50, activation du service, SMS/RCS « ouvrir » réels.
