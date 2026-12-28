package com.example.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.example.util.TimeFormatters

/**
 * Draws an immediate zero-flash fullscreen obsidian overlay via SYSTEM_ALERT_WINDOW
 * while LockScreenActivity finishes coming to the front, then removes itself automatically.
 */
object OverlayShieldHelper {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeOverlay: View? = null
    private val autoRemoveRunnable = Runnable { removeOverlayInternal() }
    private var appContextRef: Context? = null

    fun flashShield(context: Context, remainingMs: Long, isTamper: Boolean) {
        val appCtx = context.applicationContext
        if (!Settings.canDrawOverlays(appCtx)) return
        appContextRef = appCtx

        mainHandler.post {
            runCatching {
                val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
                removeOverlayInternal()

                val container = LinearLayout(appCtx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setBackgroundColor(Color.parseColor("#FF0B0E14"))
                }

                val badge = TextView(appCtx).apply {
                    text = if (isTamper) "TAMPER BLOCKED · NIMOLOCK" else "PERMANENTLY SEALED · NIMOLOCK"
                    setTextColor(Color.parseColor("#FFFF4D5A"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    gravity = Gravity.CENTER
                    letterSpacing = 0.14f
                }

                val timer = TextView(appCtx).apply {
                    text = TimeFormatters.formatCountdown(remainingMs)
                    setTextColor(Color.parseColor("#FFF5A623"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 38f)
                    gravity = Gravity.CENTER
                    setPadding(0, 24, 0, 0)
                }

                container.addView(badge)
                container.addView(timer)

                val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    windowType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.OPAQUE,
                )

                wm.addView(container, params)
                activeOverlay = container
                mainHandler.removeCallbacks(autoRemoveRunnable)
                mainHandler.postDelayed(autoRemoveRunnable, 750L)
            }
        }
    }

    private fun removeOverlayInternal() {
        val view = activeOverlay ?: return
        activeOverlay = null
        val ctx = appContextRef ?: return
        runCatching {
            val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            wm?.removeViewImmediate(view)
        }
    }
}
