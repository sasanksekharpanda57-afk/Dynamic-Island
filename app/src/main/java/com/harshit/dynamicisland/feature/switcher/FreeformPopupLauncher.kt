package com.harshit.dynamicisland.feature.switcher

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import kotlin.math.roundToInt

/**
 * Modular freeform / pop-up window launcher for the experimental App Arc "Drag to Pop-up View"
 * gesture. Compiles cleanly against compileSdk 34 with zero hidden-API stubs by invoking
 * `ActivityOptions.setLaunchWindowingMode(5)` via guarded reflection and falling back safely to
 * normal launch + toast if the device rejects freeform mode.
 */
object FreeformPopupLauncher {
    private const val TAG = "FreeformPopupLauncher"
    const val WINDOWING_MODE_FREEFORM = 5
    const val DRAG_POPUP_THRESHOLD_DP = 96f
    const val DRAG_PREVIEW_START_DP = 20f
    const val TOAST_FREEFORM_UNAVAILABLE =
        "Pop-up view unavailable — enable Freeform Windows in Developer Options"

    data class PopupWindowBounds(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int
    ) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
    }

    /**
     * Pure JVM-testable floating window bounds: ~80% screen width, ~55% screen height,
     * centered horizontally and kept safely below the display cutout.
     */
    fun computePopupBounds(
        screenWidthPx: Int,
        screenHeightPx: Int,
        cutoutBottomPx: Int
    ): PopupWindowBounds {
        val safeW = screenWidthPx.coerceAtLeast(1)
        val safeH = screenHeightPx.coerceAtLeast(1)
        val winW = (safeW * 0.80f).roundToInt().coerceIn(1, safeW)
        val winH = (safeH * 0.55f).roundToInt().coerceIn(1, safeH)
        val left = ((safeW - winW) / 2).coerceAtLeast(0)
        val minTop = cutoutBottomPx.coerceAtLeast(0) + (safeH * 0.03f).roundToInt()
        val centeredTop = (safeH - winH) / 2
        val maxTop = (safeH - winH).coerceAtLeast(0)
        val top = maxOf(minTop, centeredTop).coerceIn(0, maxTop)
        return PopupWindowBounds(
            left = left,
            top = top,
            right = left + winW,
            bottom = top + winH
        )
    }

    fun shouldTriggerPopupOnRelease(
        dragDeltaYDp: Float,
        thresholdDp: Float = DRAG_POPUP_THRESHOLD_DP
    ): Boolean = dragDeltaYDp >= thresholdDp

    fun launchInPopupView(
        context: Context,
        packageName: String,
        cutoutBottomDp: Float = 36f
    ): Boolean {
        val appCtx = context.applicationContext ?: context
        val launchIntent = try {
            appCtx.packageManager.getLaunchIntentForPackage(packageName)
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to resolve launch intent for $packageName: ${t.message}")
            null
        } ?: return false

        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK
        )

        val (screenW, screenH, density) = resolveScreenMetrics(appCtx)
        val cutoutBottomPx = (cutoutBottomDp.coerceAtLeast(0f) * density).roundToInt()
        val bounds = computePopupBounds(screenW, screenH, cutoutBottomPx)
        val launchRect = Rect(bounds.left, bounds.top, bounds.right, bounds.bottom)

        val freeformStarted = try {
            val options = ActivityOptions.makeBasic()
            options.setLaunchBounds(launchRect)
            val setWindowingMode = options.javaClass.getMethod(
                "setLaunchWindowingMode",
                Int::class.javaPrimitiveType
            )
            setWindowingMode.invoke(options, WINDOWING_MODE_FREEFORM)
            appCtx.startActivity(launchIntent, options.toBundle())
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Freeform pop-up launch failed for $packageName: ${t.message}")
            false
        }

        if (freeformStarted) return true

        showFallbackToast(appCtx)
        return AppSwitcherHelper.launchApp(appCtx, packageName)
    }

    private fun resolveScreenMetrics(context: Context): Triple<Int, Int, Float> {
        val dm = context.resources.displayMetrics
        val density = dm.density.takeIf { it.isFinite() && it > 0f } ?: 1f
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                val b = wm?.maximumWindowMetrics?.bounds
                if (b != null && b.width() > 0 && b.height() > 0) {
                    return Triple(b.width(), b.height(), density)
                }
            } catch (_: Throwable) {
            }
        }
        return Triple(dm.widthPixels.coerceAtLeast(1), dm.heightPixels.coerceAtLeast(1), density)
    }

    private fun showFallbackToast(context: Context) {
        val runToast = Runnable {
            try {
                Toast.makeText(context, TOAST_FREEFORM_UNAVAILABLE, Toast.LENGTH_SHORT).show()
            } catch (_: Throwable) {
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runToast.run()
        } else {
            Handler(Looper.getMainLooper()).post(runToast)
        }
    }
}
