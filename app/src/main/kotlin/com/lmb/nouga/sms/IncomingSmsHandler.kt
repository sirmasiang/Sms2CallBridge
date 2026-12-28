package com.lmb.nouga.sms

/** Une partie d'un SMS reçu (un SMS long arrive en plusieurs parties). */
data class SmsPart(val sender: String?, val body: String)

/** Un expéditeur à qui répondre, et la commande de son message. */
data class SmsCommand(val sender: String, val command: Command)

object IncomingSmsHandler {
  /**
   * Regroupe les parties par expéditeur (ordre d'arrivée conservé), reconstitue chaque message et
   * renvoie les commandes à traiter — une seule par message, même s'il est multi-parties.
   */
  fun commandsToReply(parts: List<SmsPart>): List<SmsCommand> =
    messages(parts).mapNotNull { (sender, body) ->
      val command = ReplyRules.command(body)
      if (sender != null && command != null && ReplyRules.isReplyableSender(sender)) SmsCommand(sender, command) else null
    }

  /** Textes complets des SMS déclencheurs, quel que soit l'expéditeur. */
  fun triggerBodies(parts: List<SmsPart>): List<String> =
    messages(parts).map { it.second }.filter { ReplyRules.shouldReply(it) }

  private fun messages(parts: List<SmsPart>): List<Pair<String?, String>> =
    parts.groupBy { it.sender }.map { (sender, senderParts) -> sender to senderParts.joinToString("") { it.body } }
}
