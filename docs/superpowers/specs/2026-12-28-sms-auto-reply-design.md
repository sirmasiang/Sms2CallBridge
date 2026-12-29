# Réponse automatique aux messages « test » (SMS + RCS) — design

## Intention
Première fonction de LMBApplicationNouga (remplaçante de Sms2CallBridge) : vérifier que l'appli
capte les messages reçus (SMS et RCS) et sait y répondre, avec une notion de « test en cours »
(même logique que l'ancien « ouverture du portail en cours / déjà en cours »). Usage personnel uniquement
(installation directe, pas de Play Store).

## Objectifs
- Capter chaque SMS reçu, même application fermée.
- Capter les messages RCS reçus via les notifications de Google Messages.
- Déclencheur : le texte contient « test » (insensible à la casse, espaces ignorés, comme l'ancienne appli).
- Session de test de **2 minutes** :
  - premier message déclencheur hors session → réponse « test bien recu », la session démarre ;
  - tout autre message déclencheur pendant la session (même ou autre expéditeur, SMS ou RCS) → « test en cours » ;
  - après 2 minutes, le prochain déclencheur → « test bien recu » et nouvelle session.
- Une seule réponse par message reçu.
- Écran : état des permissions SMS et de l'accès aux notifications, boutons pour les accorder,
  liste des dernières réponses envoyées (expéditeur, heure, voie, type de réponse).

## Non-objectifs
- Publication Google Play, appli SMS par défaut.
- Ouverture du portail / appel téléphonique (étapes ultérieures).
- Autres messageries que Google Messages.

## Anti-objectifs
- Répondre deux fois au même message (SMS multi-parties, SMS vu à la fois par le receiver et par la notification,
  notification mise à jour/reposée).
- Répondre à ses propres réponses (« test bien recu » et « test en cours » contiennent « test ») ou à ses propres messages.
- Répondre en SMS à des numéros courts / alphanumériques (opérateurs, banques).

## Contraintes connues
- Appareil cible : Motorola g50 sous Android 12 (API 31) ; Google Messages doit être l'appli SMS par défaut pour le RCS.
- Aucune API RCS pour les applis tierces : seule voie = notifications de Google Messages
  (`com.google.android.apps.messaging`) et leur action « Répondre ».
- Pas de réponse RCS si les notifications de Messages sont coupées ou si la conversation est ouverte à l'écran.
- La notification donne le nom du contact, pas forcément le numéro.
- L'accès aux notifications s'active à la main ; « Autoriser les paramètres restreints » peut être requis au préalable.

## Approches
1. **Receiver SMS + écoute des notifications Google Messages (retenue).** Les SMS passent par `SMS_RECEIVED`.
   Le listener ne traite que les RCS : pour chaque notification, il vérifie dans la boîte de réception SMS
   (`READ_SMS`) si un SMS au même texte est arrivé dans les 60 dernières secondes ; si oui c'est un SMS, déjà
   traité par le receiver, il l'ignore. Les reposts d'une même notification sont filtrés par identifiant de message.
2. Notifications seulement. Écarté : même les SMS dépendraient de Google Messages.
3. Désactiver le RCS. Écarté : l'utilisateur veut le RCS.
(L'anti-doublon « même texte pendant 60 s » de la version précédente est abandonné : il empêchait une deuxième
personne de recevoir « test en cours ».)

## Révision après relecture (2026-12-28)
Le tri SMS / RCS par lecture de la boîte de réception (`READ_SMS`) est remplacé : le receiver SMS mémorise chaque
SMS déclencheur (`SmsClaims`, 60 s) ; le listener attend 3 s puis, via `RcsReplyGate`, marque d'abord la notification
comme vue (les reposts ne sont jamais réévalués) et consomme un SMS mémorisé au même texte — chaque SMS ne masque
qu'une seule notification, donc un RCS « test » d'une autre personne reçoit bien sa réponse. `READ_SMS` n'est plus demandée.

## Décisions de construction (mes choix)
- Kotlin. Logique pure testable en JVM : `ReplyRules`, `IncomingSmsHandler`, `TestSession`, `SeenMessages`,
  `ReplyLogCodec`, `NotificationReplyDecider`.
- Session : début de session stocké en `SharedPreferences`, accès synchronisé (receiver et listener dans le même processus).
- SMS : regroupement des parties via `Telephony.Sms.Intents.getMessagesFromIntent`, réponse via `SmsManager`
  de la SIM qui a reçu (extra `subscription`).
- RCS : dernier message via `NotificationCompat.MessagingStyle`, réponse via l'action à `RemoteInput`.
  Si `READ_SMS` n'est pas accordée, le listener ne répond pas (évite les doubles réponses) et le logue.
- Expéditeur RCS refusé s'il est vide ou n'est qu'un numéro de moins de 8 chiffres.
- Historique : 20 dernières entrées en `SharedPreferences`, exposées en `Flow`.
- UI Compose Material 3 sur l'écran principal existant (`MainScreen`).
