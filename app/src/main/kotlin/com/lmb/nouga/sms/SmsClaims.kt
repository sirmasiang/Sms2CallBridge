package com.lmb.nouga.sms

import android.content.Context
import androidx.core.content.edit

/**
 * SMS déclencheurs reçus par le [SmsAutoReplyReceiver]. Chaque SMS couvre exactement une notification
 * Google Messages au même texte : celle-ci est alors reconnue comme SMS (déjà traité) et non comme RCS.
 */
object SmsClaims {
  const val WINDOW_MS = 60_000L

  data class Claim(val fingerprint: String, val timeMillis: Long)

  fun add(claims: List<Claim>, text: String, now: Long): List<Claim> =
    fresh(claims, now) + Claim(ReplyRules.normalize(text), now)

  /** `(true, claims sans le SMS consommé)` si un SMS récent non encore consommé a le même texte. */
  fun consume(claims: List<Claim>, text: String, now: Long): Pair<Boolean, List<Claim>> {
    val live = fresh(claims, now)
    val index = live.indexOfFirst { it.fingerprint == ReplyRules.normalize(text) }
    return if (index < 0) false to live else true to live.filterIndexed { i, _ -> i != index }
  }

  private fun fresh(claims: List<Claim>, now: Long) = claims.filter { now - it.timeMillis < WINDOW_MS }

  /** Une ligne `time|fingerprint` par SMS. */
  fun encode(claims: List<Claim>): String = claims.joinToString("\n") { "${it.timeMillis}|${it.fingerprint}" }

  fun decode(raw: String?): List<Claim> =
    raw.orEmpty().lineSequence().mapNotNull { line ->
      val parts = line.split('|', limit = 2)
      val time = parts.getOrNull(0)?.toLongOrNull()
      val fingerprint = parts.getOrNull(1)
      if (time == null || fingerprint.isNullOrEmpty()) null else Claim(fingerprint, time)
    }.toList()
}

/** [SmsClaims] persistées, partagées entre le receiver SMS et l'écoute des notifications. */
class SharedPrefsSmsClaims private constructor(context: Context) {
  private val prefs = context.getSharedPreferences("sms_claims", Context.MODE_PRIVATE)

  @Synchronized
  fun add(text: String, now: Long = System.currentTimeMillis()) {
    save(SmsClaims.add(load(), text, now))
  }

  @Synchronized
  fun consume(text: String, now: Long = System.currentTimeMillis()): Boolean {
    val (hit, remaining) = SmsClaims.consume(load(), text, now)
    save(remaining)
    return hit
  }

  private fun load() = SmsClaims.decode(prefs.getString(KEY_CLAIMS, null))

  private fun save(claims: List<SmsClaims.Claim>) = prefs.edit(commit = true) { putString(KEY_CLAIMS, SmsClaims.encode(claims)) }

  companion object {
    private const val KEY_CLAIMS = "claims"
    @Volatile private var instance: SharedPrefsSmsClaims? = null

    fun get(context: Context): SharedPrefsSmsClaims =
      instance ?: synchronized(this) {
        instance ?: SharedPrefsSmsClaims(context.applicationContext).also { instance = it }
      }
  }
}

/**
 * Décide si une notification RCS candidate doit recevoir une réponse. Le message est d'abord marqué
 * comme vu — quelle que soit l'issue — pour qu'une notification reposée plus tard ne soit jamais
 * réévaluée ; ensuite seulement, un SMS correspondant (déjà traité par le receiver) est consommé.
 */
class RcsReplyGate(
  private val markSeen: (key: String) -> Boolean,
  private val consumeSmsClaim: (text: String) -> Boolean,
) {
  fun decide(key: String, text: String): GateOutcome =
    when {
      !markSeen(key) -> GateOutcome.ALREADY_SEEN
      consumeSmsClaim(text) -> GateOutcome.KNOWN_SMS
      else -> GateOutcome.SEND
    }
}

/** Issue de [RcsReplyGate.decide], avec son libellé pour les logs. */
enum class GateOutcome(val label: String) {
  SEND("RCS : réponse envoyée"),
  ALREADY_SEEN("notification déjà traitée (repost)"),
  KNOWN_SMS("SMS déjà traité par le receiver"),
}
