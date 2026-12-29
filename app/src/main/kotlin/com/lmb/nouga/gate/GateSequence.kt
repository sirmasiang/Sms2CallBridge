package com.lmb.nouga.gate

/** Paramètres de l'ouverture du portail via My Intratone (repris de l'ancienne application). */
object GateSequence {
  const val INTRATONE_PACKAGE = "com.cogelec.notificationpush"

  /**
   * Centre de la carte « Portail rue St Exupery » (écran Raccourcis de My Intratone), en pixels écran du g50
   * (720×1600). L'ancienne valeur (350, 510) tombait sur le titre « Mes portes ».
   */
  const val TAP_X = 350f
  const val TAP_Y = 650f
  const val TAP_DURATION_MS = 100L

  /** Attente entre le lancement de My Intratone et l'appui. */
  const val TAP_DELAY_MS = 10_000L

  /** Attente entre la fin de l'appui et le retour à l'accueil. */
  const val HOME_DELAY_MS = 10_000L

  const val TOTAL_MS = TAP_DELAY_MS + TAP_DURATION_MS + HOME_DELAY_MS
  const val WAKE_LOCK_MS = 25_000L
}
