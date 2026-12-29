package com.lmb.nouga.sms

import android.content.Context
import android.util.Log
import com.lmb.nouga.gate.GateAccessibilityService

/** Traitement commun aux SMS et aux RCS, une fois la commande reconnue et dédoublonnée. */
object CommandProcessor {
  private const val TAG = "SmsAutoReply"

  /** Réponse à envoyer ; démarre la fenêtre de la commande. */
  fun replyFor(context: Context, command: Command): ReplyKind = SharedPrefsReplySession.replyFor(context, command)

  /** Action à lancer après l'envoi de la réponse : seule [ReplyKind.OPEN] ouvre le portail. */
  fun afterReply(context: Context, kind: ReplyKind) {
    if (kind != ReplyKind.OPEN) return
    val service = GateAccessibilityService.instance
    if (service != null) {
      service.runOpening()
    } else {
      Log.e(TAG, "Portail : service d'accessibilité non activé, My Intratone lancée sans appui")
      try {
        GateAccessibilityService.launchIntratone(context)
      } catch (e: RuntimeException) {
        Log.w(TAG, "Portail : lancement de My Intratone impossible", e)
      }
    }
  }
}
