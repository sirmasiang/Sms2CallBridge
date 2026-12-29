package com.lmb.nouga.sms

import android.content.Context
import androidx.core.content.edit

/** Type de réponse envoyée, avec son texte exact. */
enum class ReplyKind(val text: String) {
  FIRST(ReplyRules.FIRST_REPLY),
  BUSY(ReplyRules.BUSY_REPLY),
  OPEN(ReplyRules.OPEN_REPLY),
  OPEN_BUSY(ReplyRules.OPEN_BUSY_REPLY),
}

/**
 * Fenêtre de [durationMs] : le premier message ouvre la fenêtre et reçoit [first] ; les suivants pendant la
 * fenêtre reçoivent [busy] sans la prolonger.
 */
class ReplyWindow(val durationMs: Long, private val first: ReplyKind, private val busy: ReplyKind) {
  /** Renvoie la réponse à envoyer et le début de fenêtre à mémoriser. */
  fun next(start: Long?, now: Long): Pair<ReplyKind, Long> =
    if (start == null || now - start >= durationMs) first to now else busy to start
}

/** Session « test » de 2 minutes : « test bien recu » puis « test en cours ». */
object TestSession {
  const val DURATION_MS = 120_000L
  private val window = ReplyWindow(DURATION_MS, ReplyKind.FIRST, ReplyKind.BUSY)

  fun next(sessionStart: Long?, now: Long): Pair<ReplyKind, Long> = window.next(sessionStart, now)
}

/** Ouverture du portail : couvre toute la séquence (10 s + appui + 10 s) avec une marge. */
object OpenSession {
  const val DURATION_MS = 25_000L
  private val window = ReplyWindow(DURATION_MS, ReplyKind.OPEN, ReplyKind.OPEN_BUSY)

  fun next(openingStart: Long?, now: Long): Pair<ReplyKind, Long> = window.next(openingStart, now)
}

/** Fenêtre persistée, partagée par le receiver SMS et l'écoute des notifications. */
class SharedPrefsReplySession private constructor(
  context: Context,
  prefsName: String,
  private val rule: (Long?, Long) -> Pair<ReplyKind, Long>,
) {
  private val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

  @Synchronized
  fun nextReply(now: Long = System.currentTimeMillis()): ReplyKind {
    val stored = if (prefs.contains(KEY_START)) prefs.getLong(KEY_START, 0L) else null
    val (kind, start) = rule(stored, now)
    prefs.edit(commit = true) { putLong(KEY_START, start) }
    return kind
  }

  companion object {
    private const val KEY_START = "start"
    @Volatile private var testInstance: SharedPrefsReplySession? = null
    @Volatile private var openInstance: SharedPrefsReplySession? = null

    fun test(context: Context): SharedPrefsReplySession =
      testInstance ?: synchronized(this) {
        testInstance ?: SharedPrefsReplySession(context.applicationContext, "test_session", TestSession::next)
          .also { testInstance = it }
      }

    fun open(context: Context): SharedPrefsReplySession =
      openInstance ?: synchronized(this) {
        openInstance ?: SharedPrefsReplySession(context.applicationContext, "open_session", OpenSession::next)
          .also { openInstance = it }
      }

    /** Réponse à envoyer pour [command], selon sa fenêtre. */
    fun replyFor(context: Context, command: Command): ReplyKind =
      when (command) {
        Command.TEST -> test(context).nextReply()
        Command.OPEN -> open(context).nextReply()
      }
  }
}
