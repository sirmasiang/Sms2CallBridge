package com.lmb.nouga.sms

import android.content.Context
import androidx.core.content.edit

/** Type de réponse envoyée, avec son texte exact. */
enum class ReplyKind(val text: String) {
  FIRST(ReplyRules.FIRST_REPLY),
  BUSY(ReplyRules.BUSY_REPLY),
}

/**
 * Session de test : le premier message déclencheur ouvre une session de 2 minutes et reçoit
 * [ReplyKind.FIRST] ; les suivants pendant la session reçoivent [ReplyKind.BUSY] sans la prolonger.
 */
object TestSession {
  const val DURATION_MS = 120_000L

  /** Renvoie la réponse à envoyer et le début de session à mémoriser. */
  fun next(sessionStart: Long?, now: Long): Pair<ReplyKind, Long> =
    if (sessionStart == null || now - sessionStart >= DURATION_MS) {
      ReplyKind.FIRST to now
    } else {
      ReplyKind.BUSY to sessionStart
    }
}

/** [TestSession] persistée, partagée par le receiver SMS et l'écoute des notifications. */
class SharedPrefsTestSession private constructor(context: Context) {
  private val prefs = context.getSharedPreferences("test_session", Context.MODE_PRIVATE)

  @Synchronized
  fun nextReply(now: Long = System.currentTimeMillis()): ReplyKind {
    val stored = if (prefs.contains(KEY_START)) prefs.getLong(KEY_START, 0L) else null
    val (kind, start) = TestSession.next(stored, now)
    prefs.edit(commit = true) { putLong(KEY_START, start) }
    return kind
  }

  companion object {
    private const val KEY_START = "start"
    @Volatile private var instance: SharedPrefsTestSession? = null

    fun get(context: Context): SharedPrefsTestSession =
      instance ?: synchronized(this) {
        instance ?: SharedPrefsTestSession(context.applicationContext).also { instance = it }
      }
  }
}
