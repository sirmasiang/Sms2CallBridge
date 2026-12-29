package com.lmb.nouga.sms

import android.content.Context
import androidx.core.content.edit

/** Mémoire des messages déjà traités, pour ne pas répondre deux fois à une notification reposée. */
object SeenMessages {
  const val RETENTION_MS = 600_000L

  /** `(true, seen + key)` si la clé est nouvelle, sinon `(false, seen)` ; purge les clés expirées. */
  fun tryMark(seen: Map<String, Long>, key: String, now: Long): Pair<Boolean, Map<String, Long>> {
    val fresh = seen.filterValues { now - it < RETENTION_MS }
    return if (key in fresh) false to fresh else true to (fresh + (key to now))
  }

  /** Une ligne `time|key` par entrée. */
  fun encode(seen: Map<String, Long>): String = seen.entries.joinToString("\n") { "${it.value}|${it.key}" }

  fun decode(raw: String?): Map<String, Long> =
    raw.orEmpty()
      .lineSequence()
      .mapNotNull { line ->
        val parts = line.split('|', limit = 2)
        val time = parts.getOrNull(0)?.toLongOrNull()
        val key = parts.getOrNull(1)
        if (time == null || key.isNullOrEmpty()) null else key to time
      }
      .toMap()
}

/** [SeenMessages] persistée. */
class SharedPrefsSeenMessages private constructor(context: Context) {
  private val prefs = context.getSharedPreferences("seen_messages", Context.MODE_PRIVATE)

  @Synchronized
  fun tryMark(key: String, now: Long = System.currentTimeMillis()): Boolean {
    val (isNew, seen) = SeenMessages.tryMark(SeenMessages.decode(prefs.getString(KEY_SEEN, null)), key, now)
    prefs.edit(commit = true) { putString(KEY_SEEN, SeenMessages.encode(seen)) }
    return isNew
  }

  companion object {
    private const val KEY_SEEN = "seen"
    @Volatile private var instance: SharedPrefsSeenMessages? = null

    fun get(context: Context): SharedPrefsSeenMessages =
      instance ?: synchronized(this) {
        instance ?: SharedPrefsSeenMessages(context.applicationContext).also { instance = it }
      }
  }
}
