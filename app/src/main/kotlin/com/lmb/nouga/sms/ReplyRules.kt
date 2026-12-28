package com.lmb.nouga.sms

/** Règles qui décident si un message reçu déclenche une réponse automatique. */
object ReplyRules {
  const val FIRST_REPLY = "test bien recu"
  const val BUSY_REPLY = "test en cours"

  private const val KEYWORD = "test"
  private const val MIN_DIGITS = 8
  private val WHITESPACE = Regex("\\s")
  private val NUMBER_ONLY = Regex("^[0-9+\\s]+$")
  private val OWN_REPLIES = setOf(normalize(FIRST_REPLY), normalize(BUSY_REPLY))

  /** Minuscules, sans aucun espace. */
  fun normalize(text: String): String = text.lowercase().replace(WHITESPACE, "")

  /** Vrai si le texte contient « test » et n'est pas une de nos propres réponses. */
  fun shouldReply(body: String): Boolean {
    val normalized = normalize(body)
    return KEYWORD in normalized && normalized !in OWN_REPLIES
  }

  /** Expéditeur SMS : aucune lettre et au moins 8 chiffres (exclut opérateurs, banques, numéros courts). */
  fun isReplyableSender(address: String?): Boolean {
    if (address == null || address.any { it.isLetter() }) return false
    return address.count { it.isDigit() } >= MIN_DIGITS
  }

  /** Expéditeur d'une notification : un nom de contact, ou un numéro d'au moins 8 chiffres. */
  fun isReplyableNotificationSender(name: String?): Boolean {
    if (name.isNullOrBlank()) return false
    if (NUMBER_ONLY.matches(name)) return name.count { it.isDigit() } >= MIN_DIGITS
    return true
  }
}
