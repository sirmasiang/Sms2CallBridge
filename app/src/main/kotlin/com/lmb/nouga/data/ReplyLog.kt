package com.lmb.nouga.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.lmb.nouga.sms.ReplyKind
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Voie par laquelle la réponse est partie. */
enum class ReplyChannel { SMS, MESSAGES }

/** Une réponse automatique envoyée. */
data class ReplyEntry(val sender: String, val timestampMillis: Long, val channel: ReplyChannel, val kind: ReplyKind)

/** Historique des réponses envoyées, plus récentes en premier. */
interface ReplyLog {
  val entries: Flow<List<ReplyEntry>>

  fun add(entry: ReplyEntry)

  /** Efface tout l'historique. */
  fun clear()
}

object ReplyLogCodec {
  const val MAX_ENTRIES = 20
  private val LINE_BREAKS = Regex("[\\r\\n]+")

  /** Une ligne `timestamp|channel|kind|sender` par entrée. */
  fun encode(entries: List<ReplyEntry>): String =
    entries.joinToString("\n") {
      "${it.timestampMillis}|${it.channel.name}|${it.kind.name}|${it.sender.replace(LINE_BREAKS, " ")}"
    }

  fun decode(raw: String?): List<ReplyEntry> =
    raw.orEmpty().lineSequence().mapNotNull(::decodeLine).toList()

  private fun decodeLine(line: String): ReplyEntry? {
    val parts = line.split('|', limit = 4)
    if (parts.size != 4) return null
    val time = parts[0].toLongOrNull() ?: return null
    val channel = ReplyChannel.entries.firstOrNull { it.name == parts[1] } ?: return null
    val kind = ReplyKind.entries.firstOrNull { it.name == parts[2] } ?: return null
    return ReplyEntry(parts[3], time, channel, kind)
  }

  /** Ajoute en tête et garde les [MAX_ENTRIES] plus récentes. */
  fun prepend(entries: List<ReplyEntry>, entry: ReplyEntry): List<ReplyEntry> =
    (listOf(entry) + entries).take(MAX_ENTRIES)
}

/** [ReplyLog] stocké en SharedPreferences, observable depuis l'interface. */
class SharedPrefsReplyLog(context: Context) : ReplyLog {
  private val prefs = context.applicationContext.getSharedPreferences("reply_log", Context.MODE_PRIVATE)

  override val entries: Flow<List<ReplyEntry>> = callbackFlow {
    val listener =
      SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key == KEY_ENTRIES) trySend(read()) }
    prefs.registerOnSharedPreferenceChangeListener(listener)
    trySend(read())
    awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
  }

  override fun add(entry: ReplyEntry) {
    synchronized(LOCK) {
      prefs.edit(commit = true) { putString(KEY_ENTRIES, ReplyLogCodec.encode(ReplyLogCodec.prepend(read(), entry))) }
    }
  }

  override fun clear() {
    synchronized(LOCK) { prefs.edit(commit = true) { putString(KEY_ENTRIES, "") } }
  }

  private fun read(): List<ReplyEntry> = ReplyLogCodec.decode(prefs.getString(KEY_ENTRIES, null))

  private companion object {
    const val KEY_ENTRIES = "entries"
    val LOCK = Any()
  }
}
