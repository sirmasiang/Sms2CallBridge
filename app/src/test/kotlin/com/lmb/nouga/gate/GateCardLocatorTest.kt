package com.lmb.nouga.gate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GateCardLocatorTest {
  private val width = 720
  private val height = 1600
  private val white = 0xFFFFFFFF.toInt()
  private val orange = 0xFFEF7904.toInt() // titre « Portail rue St Exupery » relevé sur le g50

  private fun screen(paint: (IntArray) -> Unit = {}) = IntArray(width * height) { white }.also(paint)

  private fun IntArray.fill(xs: IntRange, ys: IntRange, color: Int) {
    for (y in ys) for (x in xs) this[y * width + x] = color
  }

  @Test fun noOrange_isNull() = assertNull(GateCardLocator.findTapY(screen(), width, height))

  /** Lancement normal : titre aux lignes 503–529. */
  @Test
  fun titleAt503_tapsItsMiddle() =
    assertEquals(516, GateCardLocator.findTapY(screen { it.fill(124..415, 503..529, orange) }, width, height))

  /** Mise en page avec « Raccourcis » en double : titre aux lignes 638–664. */
  @Test
  fun titleAt638_tapsItsMiddle() =
    assertEquals(651, GateCardLocator.findTapY(screen { it.fill(124..415, 638..664, orange) }, width, height))

  /** Onglet « Raccourcis » orange de la barre du bas : ignoré. */
  @Test
  fun bottomNavOrange_isIgnored() =
    assertNull(GateCardLocator.findTapY(screen { it.fill(28..151, 1520..1545, orange) }, width, height))

  /** Étoile orange à droite de la carte : hors de la zone du titre. */
  @Test
  fun starOnly_isIgnored() =
    assertNull(GateCardLocator.findTapY(screen { it.fill(600..634, 500..532, orange) }, width, height))

  /** Quelques pixels isolés (anticrénelage) ne suffisent pas. */
  @Test
  fun thinNoise_isIgnored() =
    assertNull(GateCardLocator.findTapY(screen { it.fill(200..202, 300..301, orange) }, width, height))

  @Test
  fun twoTitles_tapsFirst() =
    assertEquals(
      516,
      GateCardLocator.findTapY(
        screen {
          it.fill(124..415, 503..529, orange)
          it.fill(124..415, 900..926, orange)
        },
        width,
        height,
      ),
    )

  @Test
  fun nearOrangeShade_isDetected() =
    assertEquals(516, GateCardLocator.findTapY(screen { it.fill(124..415, 503..529, 0xFFE8800A.toInt()) }, width, height))
}
