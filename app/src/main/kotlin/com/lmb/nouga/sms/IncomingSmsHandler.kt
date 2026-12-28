package com.lmb.nouga.sms

/** Une partie d'un SMS reçu (un SMS long arrive en plusieurs parties). */
data class SmsPart(val sender: String?, val body: String)

object IncomingSmsHandler {
  /**
   * Regroupe les parties par expéditeur (ordre d'arrivée conservé), reconstitue chaque message et
   * renvoie les expéditeurs à qui répondre — un seul par message, même s'il est multi-parties.
   */
  fun sendersToReply(parts: List<SmsPart>): List<String> =
    parts
      .groupBy { it.sender }
      .mapNotNull { (sender, senderParts) ->
        val body = senderParts.joinToString("") { it.body }
        sender?.takeIf { ReplyRules.isReplyableSender(it) && ReplyRules.shouldReply(body) }
      }
}
