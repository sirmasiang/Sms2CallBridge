# Commande « ouvrir » : ouverture du portail via My Intratone — design

## Intention

Remplacer, dans la nouvelle application (com.lmb.nouga), la fonction « ouvrir » de l'ancienne application
com.lmb.fr.lmbapplicationnouga (désactivée sur le g50). Un message SMS ou RCS contenant « ouvrir » déclenche
l'ouverture du portail : réponse à l'expéditeur, lancement de My Intratone, appui sur le bouton du portail,
puis My Intratone est renvoyée en arrière-plan.

Référence : `origin/Add_System_Listener`, `LMBNotificationListenerService.java` et `LMBAccessibilityService.java`
(coordonnées confirmées dans l'APK installé : (350, 510)).

## Comportement

- **Déclencheur** : le texte normalisé (minuscules, sans espaces) contient `ouvrir` ou `ouvir` (faute de frappe
  tolérée, comme l'ancienne appli). N'importe quel expéditeur répondable (mêmes règles que « test »).
- **Priorité** : un message contenant « ouvrir » et « test » est traité uniquement comme « ouvrir ».
- **Réponse** (texte exact, repris de l'ancienne appli) :
  `Ouverture du portail en cours. Si rien ne se passe, veillez ré-essayer dans 30 secondes.`
  Envoyée par SMS pour un SMS, via « Répondre » de la notification pour un RCS. Elle n'interagit pas avec la
  session « test » de 2 minutes. Elle est notée dans l'historique.
- **Anti-doublon SMS/RCS** : mêmes mécanismes que « test » (SmsClaims, SeenMessages, délai de 3 s) — un message
  « ouvrir » reçoit une seule réponse et déclenche une seule ouverture.
- **Séquence d'ouverture** (dans un service d'accessibilité de la nouvelle appli) :
  1. allumer l'écran (wake lock 25 s) ;
  2. lancer `com.cogelec.notificationpush` au premier plan (NEW_TASK | REORDER_TO_FRONT | CLEAR_TOP) ;
  3. 10 s après : appui de 100 ms en (350, 650) px (carte « Portail rue St Exupery » ; l'ancienne valeur (350, 510) tombait sur le titre « Mes portes », corrigé le 29/12) ;
  4. 10 s après la fin de l'appui : action globale Accueil → My Intratone passe en arrière-plan.
- **Ouverture déjà en cours** : pendant 25 s après le début d'une séquence (10 s + appui + 10 s, plus une marge),
  tout nouveau message « ouvrir », de n'importe quel expéditeur, reçoit `portail deja en cours d'ouverture`
  et ne relance pas la séquence. Cette fenêtre est persistée (partagée entre le receiver SMS et l'écoute des
  notifications).
- **Cas d'échec** (journalisés sous le tag `SmsAutoReply`) : service d'accessibilité non activé → My Intratone est
  lancée mais pas d'appui ; My Intratone absente → rien n'est lancé ; geste annulé → journalisé, retour Accueil quand même.
- **Écran principal** : une troisième carte d'accès indique si le service d'accessibilité est activé, avec un
  bouton vers les réglages d'accessibilité.

## Contraintes

- g50, Android 12 (API 31), sideload. Écran 720×1600 : coordonnées en pixels absolus, comme l'ancienne appli.
- Le téléphone ne doit pas avoir de verrouillage d'écran (sinon l'appui tombe sur l'écran de verrouillage) —
  limite déjà présente dans l'ancienne appli, non traitée.
- Le lancement d'activité depuis l'arrière-plan est autorisé car l'appli a un service d'accessibilité lié.
- Nouvelle permission : `WAKE_LOCK`.

## Approches

1. **Service d'accessibilité qui porte toute la séquence (retenue)** : le receiver SMS et l'écoute des
   notifications appellent le service ; celui-ci lance l'appli, appuie, puis fait Accueil. Le service, lié par le
   système, garde le processus vivant pendant les ~20 s de la séquence. C'est aussi ce que faisait l'ancienne appli.
2. Séquence dans le receiver (goAsync) : limité à ~10 s, insuffisant pour 10 s + appui + 10 s.
3. Appui via `adb shell input tap` : nécessite un PC, écarté.

## Non-objectifs

- Pas de commande « help », pas de liste d'expéditeurs autorisés, pas de gestion du verrouillage d'écran.
- Pas de détection du bouton par son texte : coordonnées fixes, comme demandé.
