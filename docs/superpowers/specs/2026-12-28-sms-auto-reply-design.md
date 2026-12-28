# Réponse automatique aux SMS « test » — design

## Intention
Première fonction de LMBApplicationNouga (remplaçante de Sms2CallBridge) : vérifier que l'appli
capte les SMS reçus et sait y répondre. Usage personnel uniquement (installation directe, pas de Play Store).

## Objectifs
- Capter chaque SMS reçu, même application fermée.
- Si le texte contient « test » (insensible à la casse, espaces ignorés, comme l'ancienne appli),
  répondre « message test bien recu » à l'expéditeur.
- Écran : état des permissions RECEIVE_SMS / SEND_SMS + bouton pour les demander,
  et liste des dernières réponses envoyées (numéro, heure).

## Non-objectifs
- Publication Google Play, appli SMS par défaut.
- Ouverture du portail / appel téléphonique (étapes ultérieures).

## Anti-objectifs
- Envoyer plusieurs réponses pour un même SMS (SMS long multi-parties).
- Répondre à des numéros courts / alphanumériques (opérateurs, banques) : risque de SMS surtaxés ou de boucles.

## Approches
1. **BroadcastReceiver déclaré dans le manifeste sur `SMS_RECEIVED` (retenue).** Android réveille l'appli
   à chaque SMS même fermée (action exemptée des restrictions de broadcast implicite). Simple, pas de batterie consommée.
2. Service au premier plan qui enregistre le receiver dynamiquement (ancienne appli). Notification permanente,
   plus de code, aucun avantage ici.
3. Devenir l'appli SMS par défaut. Nécessaire seulement pour le Play Store ; lourd. Écarté.

## Décisions de construction (mes choix)
- Kotlin, `SmsAutoReplyReceiver` regroupe les parties d'un même message via `Telephony.Sms.Intents.getMessagesFromIntent`
  puis concatène par expéditeur.
- Logique pure testable : `ReplyRules` (`shouldReply(body)`, `isReplyableSender(address)`).
- Envoi via `SmsManager` (`context.getSystemService(SmsManager::class.java)` sur API 31+, `SmsManager.getDefault()` avant).
- Historique : petites entrées stockées en `SharedPreferences` (20 dernières), exposées en `Flow` au ViewModel.
- UI Compose Material 3 sur l'écran principal existant (`MainScreen`), en remplacement de l'exemple généré.
- Numéro « répondable » : contient au moins 8 chiffres et pas de lettres.
