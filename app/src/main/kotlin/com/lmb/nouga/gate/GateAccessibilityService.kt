package com.lmb.nouga.gate

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import androidx.annotation.RequiresApi

/**
 * Service d'accessibilité qui ouvre le portail : lance My Intratone, appuie sur le bouton du portail,
 * puis revient à l'accueil. Lié par le système, il garde le processus vivant pendant la séquence et
 * autorise le lancement d'activité depuis l'arrière-plan.
 */
class GateAccessibilityService : AccessibilityService() {
  private val handler = Handler(Looper.getMainLooper())

  override fun onServiceConnected() {
    super.onServiceConnected()
    instance = this
    Log.i(TAG, "Portail : service d'accessibilité connecté")
  }

  override fun onUnbind(intent: Intent?): Boolean {
    instance = null
    Log.w(TAG, "Portail : service d'accessibilité déconnecté")
    return super.onUnbind(intent)
  }

  override fun onDestroy() {
    instance = null
    handler.removeCallbacksAndMessages(null)
    super.onDestroy()
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

  override fun onInterrupt() = Unit

  /** Démarre la séquence complète (≈ [GateSequence.TOTAL_MS]). */
  fun runOpening() {
    handler.post {
      wakeScreen()
      if (!launchIntratone(this)) return@post
      Log.i(TAG, "Portail : My Intratone lancée, appui dans ${GateSequence.TAP_DELAY_MS / 1000} s")
      handler.postDelayed(::locateAndTap, GateSequence.TAP_DELAY_MS)
    }
  }

  @Suppress("DEPRECATION") // Seul moyen d'allumer l'écran depuis un service.
  private fun wakeScreen() {
    val power = getSystemService(PowerManager::class.java) ?: return
    power
      .newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "LMBNouga:gate")
      .acquire(GateSequence.WAKE_LOCK_MS)
  }

  /** Cherche la carte du portail sur une capture d'écran, puis appuie dessus (position par défaut sinon). */
  private fun locateAndTap() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
      tap(GateSequence.FALLBACK_TAP_Y, "position par défaut (capture impossible avant Android 11)")
      return
    }
    takeScreenshot(
      Display.DEFAULT_DISPLAY,
      mainExecutor,
      object : TakeScreenshotCallback {
        override fun onSuccess(screenshot: ScreenshotResult) {
          val y =
            try {
              locateCard(screenshot)
            } catch (e: RuntimeException) {
              Log.w(TAG, "Portail : analyse de la capture impossible", e)
              null
            }
          if (y != null) tap(y.toFloat(), "carte trouvée sur la capture")
          else tap(GateSequence.FALLBACK_TAP_Y, "carte introuvable sur la capture, position par défaut")
        }

        override fun onFailure(errorCode: Int) {
          tap(GateSequence.FALLBACK_TAP_Y, "capture refusée (code $errorCode), position par défaut")
        }
      },
    )
  }

  @RequiresApi(Build.VERSION_CODES.R)
  private fun locateCard(screenshot: ScreenshotResult): Int? {
    val buffer = screenshot.hardwareBuffer
    try {
      val hardware = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace) ?: return null
      val bitmap = hardware.copy(Bitmap.Config.ARGB_8888, false)
      hardware.recycle()
      val pixels = IntArray(bitmap.width * bitmap.height)
      bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
      val width = bitmap.width
      val height = bitmap.height
      bitmap.recycle()
      return GateCardLocator.findTapY(pixels, width, height)
    } finally {
      buffer.close()
    }
  }

  private fun tap(y: Float, reason: String) {
    Log.i(TAG, "Portail : appui en (${GateSequence.TAP_X}, $y) — $reason")
    val path = Path().apply { moveTo(GateSequence.TAP_X, y) }
    val gesture =
      GestureDescription.Builder()
        .addStroke(GestureDescription.StrokeDescription(path, 0, GateSequence.TAP_DURATION_MS))
        .build()
    val callback =
      object : GestureResultCallback() {
        override fun onCompleted(gestureDescription: GestureDescription?) {
          Log.i(TAG, "Portail : appui effectué en (${GateSequence.TAP_X}, $y)")
          scheduleHome()
        }

        override fun onCancelled(gestureDescription: GestureDescription?) {
          Log.w(TAG, "Portail : appui annulé en (${GateSequence.TAP_X}, $y)")
          scheduleHome()
        }
      }
    if (!dispatchGesture(gesture, callback, handler)) {
      Log.w(TAG, "Portail : appui refusé par le système")
      scheduleHome()
    }
  }

  private fun scheduleHome() {
    handler.postDelayed(
      {
        performGlobalAction(GLOBAL_ACTION_HOME)
        Log.i(TAG, "Portail : retour à l'accueil, My Intratone en arrière-plan")
      },
      GateSequence.HOME_DELAY_MS,
    )
  }

  companion object {
    private const val TAG = "SmsAutoReply"
    @Volatile var instance: GateAccessibilityService? = null
      private set

    /** Lance My Intratone au premier plan ; `false` si elle n'est pas installée. */
    fun launchIntratone(context: Context): Boolean {
      val intent = context.packageManager.getLaunchIntentForPackage(GateSequence.INTRATONE_PACKAGE)
      if (intent == null) {
        Log.e(TAG, "Portail : My Intratone (${GateSequence.INTRATONE_PACKAGE}) introuvable")
        return false
      }
      intent.addFlags(
        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_CLEAR_TOP
      )
      context.startActivity(intent)
      return true
    }
  }
}
