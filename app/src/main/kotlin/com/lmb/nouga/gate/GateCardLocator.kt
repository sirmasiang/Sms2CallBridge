package com.lmb.nouga.gate

/**
 * Repère la carte « Portail rue St Exupery » sur une capture de My Intratone, dont le contenu (Compose) n'est pas
 * exposé à l'accessibilité et dont la position verticale varie d'un lancement à l'autre (y ≈ 516 ou 651).
 * Le titre de la carte est le seul texte orange (#EF7904) de la colonne x 120–440, hors barre de navigation.
 *
 * Valeurs relevées sur le g50 (720×1600) ; elles sont mises à l'échelle si la capture a une autre taille.
 */
object GateCardLocator {
  private const val REF_WIDTH = 720
  private const val REF_HEIGHT = 1600
  private const val SCAN_LEFT = 120
  private const val SCAN_RIGHT = 440
  private const val SCAN_TOP = 140
  private const val SCAN_BOTTOM = 1450 // la barre de navigation commence à 1460
  private const val X_STEP = 2
  private const val MIN_PIXELS_PER_ROW = 3
  private const val MIN_BAND_ROWS = 8
  private const val MAX_GAP_ROWS = 2

  /** Ligne (dans les coordonnées de la capture) au milieu du titre orange, ou `null` s'il est introuvable. */
  fun findTapY(pixels: IntArray, width: Int, height: Int): Int? {
    val left = SCAN_LEFT * width / REF_WIDTH
    val right = minOf(SCAN_RIGHT * width / REF_WIDTH, width)
    val top = SCAN_TOP * height / REF_HEIGHT
    val bottom = minOf(SCAN_BOTTOM * height / REF_HEIGHT, height)

    var bandStart = -1
    var bandEnd = -1
    for (y in top until bottom) {
      if (isOrangeRow(pixels, width, y, left, right)) {
        if (bandStart >= 0 && y - bandEnd > MAX_GAP_ROWS + 1) {
          if (bandEnd - bandStart + 1 >= MIN_BAND_ROWS) return (bandStart + bandEnd) / 2
          bandStart = y
        } else if (bandStart < 0) {
          bandStart = y
        }
        bandEnd = y
      }
    }
    return if (bandStart >= 0 && bandEnd - bandStart + 1 >= MIN_BAND_ROWS) (bandStart + bandEnd) / 2 else null
  }

  private fun isOrangeRow(pixels: IntArray, width: Int, y: Int, left: Int, right: Int): Boolean {
    var count = 0
    var x = left
    while (x < right) {
      if (isTitleOrange(pixels[y * width + x]) && ++count >= MIN_PIXELS_PER_ROW) return true
      x += X_STEP
    }
    return false
  }

  /** Orange du titre (239, 121, 4), avec une marge pour l'anticrénelage. */
  private fun isTitleOrange(argb: Int): Boolean {
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    return r > 200 && g in 91..159 && b < 60
  }
}
