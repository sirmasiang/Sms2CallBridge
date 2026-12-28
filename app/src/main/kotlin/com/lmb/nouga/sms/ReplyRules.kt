package com.lmb.nouga.sms

/** Commande reconnue dans un message reçu. */
enum class Command { OPEN, TEST }

/** Règles qui décident si un message reçu déclenche une réponse automatique. */
object ReplyRules {
  const val FIRST_REPLY = "test bien recu"
  const val BUSY_REPLY = "test en cours"
  const val OPEN_REPLY = "Ouverture du portail en cours. Si rien ne se passe, veillez ré-essayer dans 30 secondes."
  const val OPEN_BUSY_REPLY = "portail deja en cours d'ouverture"

  private const val TEST_KEYWORD = "test"
  private val OPEN_KEYWORDS = listOf("ouvrir", "ouvir")
  private const val MIN_DIGITS = 8
  private val WHITESPACE = Regex("\\s")
  private val NUMBER_ONLY = Regex("^[0-9+\\s]+$")
  private val OWN_REPLIES = setOf(FIRST_REPLY, BUSY_REPLY, OPEN_REPLY, OPEN_BUSY_REPLY).map(::normalize).toSet()

  /** Minuscules, sans aucun espace. */
  fun normalize(text: String): String = text.lowercase().replace(WHITESPACE, "")

  /** Commande du message (« ouvrir » prioritaire sur « test »), `null` sinon ou si c'est une de nos réponses. */
  fun command(body: String): Command? {
    val normalized = normalize(body)
    return when {
      normalized in OWN_REPLIES -> null
      OPEN_KEYWORDS.any { it in normalized } -> Command.OPEN
      TEST_KEYWORD in normalized -> Command.TEST
      else -> null
    }
  }

  /** Vrai si le texte contient une commande et n'est pas une de nos propres réponses. */
  fun shouldReply(body: String): Boolean = command(body) != null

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
