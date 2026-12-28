package com.lmb.nouga.sms

/** Une partie d'un SMS reçu (un SMS long arrive en plusieurs parties). */
data class SmsPart(val sender: String?, val body: String)

object IncomingSmsHandler {
  /**
   * Regroupe les parties par expéditeur (ordre d'arrivée conservé), reconstitue chaque message et
   * renvoie les expéditeurs à qui répondre — un seul par message, même s'il est multi-parties.
   */
  fun sendersToReply(parts: List<SmsPart>): List<String> =
    messages(parts).mapNotNull { (sender, body) ->
      sender?.takeIf { ReplyRules.isReplyableSender(it) && ReplyRules.shouldReply(body) }
    }

  /** Textes complets des SMS déclencheurs, quel que soit l'expéditeur. */
  fun triggerBodies(parts: List<SmsPart>): List<String> =
    messages(parts).map { it.second }.filter { ReplyRules.shouldReply(it) }

  private fun messages(parts: List<SmsPart>): List<Pair<String?, String>> =
    parts.groupBy { it.sender }.map { (sender, senderParts) -> sender to senderParts.joinToString("") { it.body } }
}
