package com.edgelighting.app

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager

/**
 * Shows the edge lighting effect in a see-through window above other apps, then takes the
 * window away again when the animation ends, so nothing stays on screen between notifications.
 *
 * The window can't be touched or focused, and its alpha stays at 0.8, the most Android 12+
 * allows for an overlay that touches can pass through to the app underneath.
 */
object EdgeOverlay {

    private const val TAG = "EdgeOverlay"
    private const val OVERLAY_ALPHA = 0.8f

    private val mainHandler = Handler(Looper.getMainLooper())
    private var view: EdgeLightingView? = null
    private val removeRunnable = Runnable { remove() }

    fun canDraw(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

    fun show(context: Context, color: Int, durationMs: Long = 2000L) {
        val app = context.applicationContext
        mainHandler.post { showOnMain(app, color, durationMs) }
    }

    private fun showOnMain(app: Context, color: Int, durationMs: Long) {
        if (!canDraw(app)) {
            Log.w(TAG, "Overlay permission not granted")
            return
        }
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        var v = view
        if (v == null) {
            v = EdgeLightingView(app)
            val params = WindowManager.LayoutParams().apply {
                width = WindowManager.LayoutParams.MATCH_PARENT
                height = WindowManager.LayoutParams.MATCH_PARENT
                type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }
                flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                format = PixelFormat.TRANSLUCENT
                gravity = Gravity.TOP or Gravity.START
                alpha = OVERLAY_ALPHA
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            try {
                wm.addView(v, params)
                view = v
            } catch (e: Exception) {
                Log.e(TAG, "Could not add the overlay", e)
                return
            }
        }
        v.startEdgeLighting(color, durationMs)
        mainHandler.removeCallbacks(removeRunnable)
        mainHandler.postDelayed(removeRunnable, durationMs + 300L)
    }

    private fun remove() {
        val v = view ?: return
        view = null
        try {
            val wm = v.context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            wm.removeView(v)
        } catch (e: Exception) {
            Log.w(TAG, "Could not remove the overlay", e)
        }
    }
}
