# Réponse automatique aux messages « test » (SMS + RCS) — design

## Intention
Première fonction de LMBApplicationNouga (remplaçante de Sms2CallBridge) : vérifier que l'appli
capte les messages reçus (SMS et RCS) et sait y répondre. Usage personnel uniquement
(installation directe, pas de Play Store).

## Objectifs
- Capter chaque SMS reçu, même application fermée.
- Capter les messages RCS reçus via les notifications de Google Messages.
- Si le texte contient « test » (insensible à la casse, espaces ignorés, comme l'ancienne appli),
  répondre « message test bien recu » à l'expéditeur — une seule fois par message.
- Écran : état des permissions RECEIVE_SMS / SEND_SMS et de l'accès aux notifications, boutons pour
  les accorder, liste des dernières réponses envoyées (expéditeur, heure, voie).

## Non-objectifs
- Publication Google Play, appli SMS par défaut.
- Ouverture du portail / appel téléphonique (étapes ultérieures).
- Autres messageries que Google Messages (WhatsApp, etc.).

## Anti-objectifs
- Répondre deux fois au même message (SMS long multi-parties, SMS vu à la fois par le receiver et par la notification,
  notification mise à jour).
- Répondre à sa propre réponse (« message test bien recu » contient « test ») ou à ses propres messages.
- Répondre à des numéros courts / alphanumériques en SMS (opérateurs, banques) : risque de SMS surtaxés ou de boucles.

## Contraintes connues
- Android n'offre aucune API RCS aux applis tierces : seule voie = notifications de Google Messages
  (`com.google.android.apps.messaging`) et leur action « Répondre ».
- Pas de réponse RCS si les notifications de Messages sont coupées ou si la conversation est ouverte à l'écran.
- La notification donne le nom du contact, pas forcément le numéro.
- L'accès aux notifications s'active à la main ; une appli installée hors Play Store peut exiger
  « Autoriser les paramètres restreints » au préalable.

## Approches
1. **Receiver SMS + écoute des notifications Google Messages, avec anti-doublon (retenue).** Les SMS passent
   par la voie la plus fiable (`SMS_RECEIVED`) ; les RCS par le `NotificationListenerService`. Comme un SMS
   produit aussi une notification, les deux voies partagent un anti-doublon : le premier qui traite un texte donné
   l'enregistre, l'autre l'ignore pendant 60 s.
2. Notifications seulement. Plus simple, mais même les SMS dépendraient de Google Messages et de ses limites.
3. Désactiver le RCS dans Google Messages, aucun code. Écarté : l'utilisateur veut garder le RCS.

## Décisions de construction (mes choix)
- Kotlin. Logique pure testable en JVM : `ReplyRules`, `IncomingSmsHandler`, `DuplicateGuard`, `ReplyLogCodec`,
  `NotificationReplyDecider`.
- SMS : `SmsAutoReplyReceiver` regroupe les parties via `Telephony.Sms.Intents.getMessagesFromIntent`, répond via
  `SmsManager` de la SIM qui a reçu (extra `subscription`).
- RCS : `MessagesNotificationListener` lit le dernier message via `NotificationCompat.MessagingStyle`, ignore résumés de
  groupe et messages de l'utilisateur, répond via l'action à `RemoteInput`.
- Anti-doublon : empreinte = texte en minuscules sans espaces ; fenêtre 60 s ; stocké en `SharedPreferences`.
  Conséquence acceptée : deux personnes envoyant exactement le même texte en moins de 60 s → une seule réponse.
- Expéditeur RCS : refusé s'il est vide, ou s'il n'est composé que de chiffres et en compte moins de 8.
  Les comptes « entreprise » RCS (nom en lettres) reçoivent une réponse : envoi gratuit, accepté.
- Historique : 20 dernières entrées en `SharedPreferences`, exposées en `Flow`, avec la voie (SMS / Messages).
- UI Compose Material 3 sur l'écran principal existant (`MainScreen`), en remplacement de l'exemple généré.
- Numéro SMS « répondable » : aucune lettre et au moins 8 chiffres.
