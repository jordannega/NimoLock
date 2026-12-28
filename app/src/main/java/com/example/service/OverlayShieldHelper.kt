package com.example.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.IronlockApplication
import com.example.R
import com.example.data.model.ActiveLockSnapshot
import com.example.util.MotivationQuotes
import com.example.util.TimeFormatters

/**
 * Persistent fullscreen WindowManager overlay drawn directly over a blocked app.
 *
 * Stays solidly on screen with a live-ticking countdown timer and rotating motivation quote
 * until the user taps "Close App & Go Home", presses Back, opens an allowed app, or the
 * strict countdown hits 00:00:00.
 */
object OverlayShieldHelper {
    private const val TAG = "NimoLockOverlay"
    private val mainHandler = Handler(Looper.getMainLooper())

    private var appContextRef: Context? = null
    private var rootView: View? = null
    private var timerTextView: TextView? = null
    private var unlockAtTextView: TextView? = null
    private var progressBar: ProgressBar? = null
    private var attemptsBadgeView: TextView? = null
    private var appNameView: TextView? = null
    private var appSubtitleView: TextView? = null
    private var statusBadgeView: TextView? = null
    private var appIconView: ImageView? = null
    private var quoteTagView: TextView? = null
    private var quoteTextView: TextView? = null
    private var cachedBgBitmap: Bitmap? = null

    @Volatile
    var isShowing: Boolean = false
        private set

    @Volatile
    var currentBlockedPackage: String = ""
        private set

    @Volatile
    private var shownAtElapsedMs: Long = 0L

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!isShowing) return
            val ctx = appContextRef ?: return
            val app = ctx.applicationContext as? IronlockApplication ?: return
            val snapshot = app.container.stateCache.getSnapshot()

            if (snapshot == null || snapshot.remainingMs <= 0L) {
                removeShieldInternal()
                return
            }

            bindSnapshotValues(snapshot)
            mainHandler.postDelayed(this, 500L)
        }
    }

    private val dismissAfterHomeRunnable = Runnable { removeShieldInternal() }

    fun showPersistentShield(
        context: Context,
        blockedPackage: String,
        appLabel: String,
        isTamper: Boolean,
        onFailedFallback: (() -> Unit)? = null,
    ) {
        val appCtx = context.applicationContext
        if (!Settings.canDrawOverlays(appCtx)) {
            onFailedFallback?.invoke()
            return
        }
        appContextRef = appCtx

        mainHandler.post {
            try {
                mainHandler.removeCallbacks(dismissAfterHomeRunnable)
                val app = appCtx as? IronlockApplication ?: run {
                    onFailedFallback?.invoke()
                    return@post
                }
                val snapshot = app.container.stateCache.getSnapshot() ?: run {
                    removeShieldInternal()
                    return@post
                }
                if (snapshot.remainingMs <= 0L) {
                    removeShieldInternal()
                    return@post
                }

                // Already showing solidly for an active block — update without flashing
                if (isShowing && rootView != null) {
                    currentBlockedPackage = blockedPackage
                    shownAtElapsedMs = SystemClock.elapsedRealtime()
                    bindTargetInfo(appCtx, blockedPackage, appLabel, isTamper)
                    bindSnapshotValues(snapshot)
                    return@post
                }

                val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                if (wm == null) {
                    Log.e(TAG, "WindowManager is null — using activity fallback")
                    onFailedFallback?.invoke()
                    return@post
                }

                removeShieldInternal()

                // Wrap application context with our app theme so ProgressBar/ScrollView never fail
                val themedCtx = ContextThemeWrapper(appCtx, R.style.Theme_MyApplication)
                val view = buildShieldView(
                    context = themedCtx,
                    appCtx = appCtx,
                    blockedPackage = blockedPackage,
                    appLabel = appLabel,
                    isTamper = isTamper,
                    initialSnapshot = snapshot,
                )

                val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                // Focusable so Back key and all touches stay trapped on the shield
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    windowType,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.CENTER
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }

                wm.addView(view, params)
                rootView = view
                isShowing = true
                currentBlockedPackage = blockedPackage
                shownAtElapsedMs = SystemClock.elapsedRealtime()

                mainHandler.removeCallbacks(tickRunnable)
                mainHandler.postDelayed(tickRunnable, 500L)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to display persistent overlay — falling back to activity", t)
                removeShieldInternal()
                onFailedFallback?.invoke()
            }
        }
    }

    /**
     * Dismisses the overlay ONLY when the user genuinely navigates away to Home,
     * NimoLock's MainActivity, or a non-blocked app.
     */
    fun dismissIfUserLeftBlockedApp(foregroundPkg: String, force: Boolean = false) {
        if (!isShowing) return
        if (!force) {
            val elapsed = SystemClock.elapsedRealtime() - shownAtElapsedMs
            if (elapsed < 1_200L) return
            if (foregroundPkg == currentBlockedPackage) return
            // Never dismiss because our own package's overlay window emitted an event
            val myPkg = appContextRef?.packageName
            if (myPkg != null && foregroundPkg == myPkg) return
        }
        mainHandler.post { removeShieldInternal() }
    }

    fun dismissNow() {
        mainHandler.post { removeShieldInternal() }
    }

    private fun bindSnapshotValues(snapshot: ActiveLockSnapshot) {
        timerTextView?.text = TimeFormatters.formatCountdown(snapshot.remainingMs)
        unlockAtTextView?.text = "Unlocks ${TimeFormatters.formatUnlockTimestamp(snapshot.endEpochMs)}"
        val remainingProgress = ((1f - snapshot.progress) * 1000f).toInt().coerceIn(0, 1000)
        progressBar?.progress = remainingProgress

        val attempts = snapshot.blockedAttempts
        attemptsBadgeView?.apply {
            visibility = if (attempts > 0) View.VISIBLE else View.GONE
            text = "$attempts TEMPTATION${if (attempts == 1) "" else "S"} DEFLECTED"
        }
    }

    private fun closeAppAndGoHome(context: Context) {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        }
        runCatching { context.startActivity(homeIntent) }
        mainHandler.removeCallbacks(dismissAfterHomeRunnable)
        // Slight delay so Home finishes drawing underneath with zero flash of the blocked app
        mainHandler.postDelayed(dismissAfterHomeRunnable, 260L)
    }

    private fun removeShieldInternal() {
        mainHandler.removeCallbacks(tickRunnable)
        mainHandler.removeCallbacks(dismissAfterHomeRunnable)
        val view = rootView
        rootView = null
        isShowing = false
        currentBlockedPackage = ""
        timerTextView = null
        unlockAtTextView = null
        progressBar = null
        attemptsBadgeView = null
        appNameView = null
        appSubtitleView = null
        statusBadgeView = null
        appIconView = null
        quoteTagView = null
        quoteTextView = null

        if (view != null) {
            val ctx = appContextRef
            if (ctx != null) {
                runCatching {
                    val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                    wm?.removeViewImmediate(view)
                }
            }
        }
    }

    private fun loadSealedBackground(context: Context): Bitmap? {
        cachedBgBitmap?.let { if (!it.isRecycled) return it }
        return runCatching {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = 2
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeResource(context.resources, R.drawable.img_sealed_bg, opts)
                ?.also { cachedBgBitmap = it }
        }.getOrNull()
    }

    private fun bindTargetInfo(
        context: Context,
        blockedPackage: String,
        appLabel: String,
        isTamper: Boolean,
    ) {
        statusBadgeView?.text = if (isTamper) "TAMPER BLOCKED" else "PERMANENTLY SEALED"
        appNameView?.text = appLabel
        appSubtitleView?.text = if (isTamper) {
            "Tamper attempt blocked while strict lockdown is active."
        } else {
            "This app is permanently locked until the countdown hits zero."
        }
        if (!isTamper && blockedPackage.isNotBlank()) {
            val iconDrawable = runCatching {
                context.packageManager.getApplicationIcon(blockedPackage)
            }.getOrNull()
            if (iconDrawable != null) {
                appIconView?.setImageDrawable(iconDrawable)
            } else {
                appIconView?.setImageResource(R.mipmap.ic_launcher)
            }
        } else {
            appIconView?.setImageResource(android.R.drawable.ic_dialog_alert)
        }
    }

    private fun buildShieldView(
        context: Context,
        appCtx: Context,
        blockedPackage: String,
        appLabel: String,
        isTamper: Boolean,
        initialSnapshot: ActiveLockSnapshot,
    ): View {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density + 0.5f).toInt()
        fun dpF(v: Float): Float = v * density

        val displayFont = runCatching { ResourcesCompat.getFont(context, R.font.space_grotesk) }.getOrNull()
        val monoFont = runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull()
        val bodyFont = runCatching { ResourcesCompat.getFont(context, R.font.inter) }.getOrNull()

        val amber = Color.parseColor("#FFF5A623")
        val crimsonBg = Color.parseColor("#E63A1219")
        val crimsonText = Color.parseColor("#FFFFB8BE")
        val obsidian = Color.parseColor("#FF0B0E14")
        val textPrimary = Color.parseColor("#FFF5F7FB")
        val textMuted = Color.parseColor("#FFB3BECF")

        // Root traps hardware/gesture Back so pressing Back closes to Home cleanly
        val root = object : FrameLayout(context) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    closeAppAndGoHome(appCtx)
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            isFocusableInTouchMode = true
            requestFocus()
            setBackgroundColor(obsidian)
        }

        // Low-memory downsampled riveted steel vault door background
        val bgBitmap = loadSealedBackground(appCtx)
        if (bgBitmap != null) {
            val bgImage = ImageView(context).apply {
                setImageBitmap(bgBitmap)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            root.addView(
                bgImage,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ),
            )
        }

        // Deep obsidian atmospheric scrim for crisp contrast
        val scrim = View(context).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#E0070A0F"),
                    Color.parseColor("#AD070A0F"),
                    Color.parseColor("#D6070A0F"),
                    Color.parseColor("#F5070A0F"),
                ),
            )
        }
        root.addView(
            scrim,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        val scrollView = ScrollView(context).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
        }

        val contentWrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(48), dp(22), dp(36))
        }

        runCatching {
            ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
                val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                contentWrapper.setPadding(
                    dp(22) + bars.left,
                    dp(20) + bars.top,
                    dp(22) + bars.right,
                    dp(20) + bars.bottom,
                )
                insets
            }
        }

        // Top header row: NimoLock + Permanently Sealed badge
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
        val brandText = TextView(context).apply {
            text = context.getString(R.string.app_name)
            typeface = displayFont
            setTextColor(Color.parseColor("#FFE6ECF5"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val statusPill = TextView(context).apply {
            text = if (isTamper) "TAMPER BLOCKED" else "PERMANENTLY SEALED"
            typeface = monoFont
            setTextColor(crimsonText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            letterSpacing = 0.08f
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(50f)
                setColor(crimsonBg)
                setStroke(dp(1), Color.parseColor("#80FF4D5A"))
            }
        }
        statusBadgeView = statusPill
        topRow.addView(brandText)
        topRow.addView(statusPill)
        contentWrapper.addView(topRow)

        contentWrapper.addView(View(context), LinearLayout.LayoutParams(1, dp(28)))

        // Real blocked app icon inside rounded dark frame
        val iconFrame = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(22f)
                setColor(Color.parseColor("#CC111620"))
                setStroke(dp(2), Color.parseColor("#AAFF4D5A"))
            }
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(dp(82), dp(82))
        }
        val iconImg = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        }
        appIconView = iconImg
        iconFrame.addView(iconImg)
        contentWrapper.addView(iconFrame)

        contentWrapper.addView(View(context), LinearLayout.LayoutParams(1, dp(16)))

        // Blocked App Name
        val nameTv = TextView(context).apply {
            typeface = displayFont
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        appNameView = nameTv
        contentWrapper.addView(nameTv)

        val subtitleTv = TextView(context).apply {
            typeface = bodyFont
            setTextColor(textMuted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(6), dp(8), 0)
        }
        appSubtitleView = subtitleTv
        contentWrapper.addView(subtitleTv)

        bindTargetInfo(appCtx, blockedPackage, appLabel, isTamper)

        contentWrapper.addView(View(context), LinearLayout.LayoutParams(1, dp(26)))

        // Hero live countdown card
        val timerCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(26), dp(22), dp(24))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(26f)
                setColor(Color.parseColor("#D10E131D"))
                setStroke(dp(1), Color.parseColor("#73F5A623"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        val unlocksLabel = TextView(context).apply {
            text = "UNLOCKS IN"
            typeface = monoFont
            setTextColor(textMuted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            letterSpacing = 0.14f
        }
        timerCard.addView(unlocksLabel)

        val timerTv = TextView(context).apply {
            typeface = monoFont
            setTextColor(amber)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 42f)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(10))
        }
        timerTextView = timerTv
        timerCard.addView(timerTv)

        // Smooth rounded horizontal progress bar
        val pBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            val trackBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(8f)
                setColor(Color.parseColor("#FF20293A"))
            }
            val fillBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(8f)
                setColor(amber)
            }
            progressDrawable = LayerDrawable(
                arrayOf(
                    trackBg,
                    ClipDrawable(fillBg, Gravity.START, ClipDrawable.HORIZONTAL),
                )
            ).apply {
                setId(0, android.R.id.background)
                setId(1, android.R.id.progress)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(8),
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(12)
            }
        }
        progressBar = pBar
        timerCard.addView(pBar)

        val unlockAtTv = TextView(context).apply {
            typeface = bodyFont
            setTextColor(Color.parseColor("#FFD2DAE6"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
        }
        unlockAtTextView = unlockAtTv
        timerCard.addView(unlockAtTv)

        val attemptsPill = TextView(context).apply {
            typeface = monoFont
            setTextColor(Color.parseColor("#FFFFDFA0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            letterSpacing = 0.08f
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(50f)
                setColor(Color.parseColor("#FF332306"))
                setStroke(dp(1), Color.parseColor("#66F5A623"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(14)
            }
        }
        attemptsBadgeView = attemptsPill
        timerCard.addView(attemptsPill)

        // Bind exact live values immediately on frame #1 (never flashes 00:00:00)
        bindSnapshotValues(initialSnapshot)

        contentWrapper.addView(timerCard)
        contentWrapper.addView(View(context), LinearLayout.LayoutParams(1, dp(16)))

        // Rotating 90-quote motivation card
        val quoteCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(16))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(20f)
                setColor(Color.parseColor("#CC121824"))
                setStroke(dp(1), Color.parseColor("#4DF5A623"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        val app = appCtx as? IronlockApplication
        val initialQuote = if (app != null) {
            MotivationQuotes.byIndex(app.container.stateCache.nextShuffledQuoteIndex(MotivationQuotes.all.size))
        } else {
            MotivationQuotes.all.first()
        }

        val quoteHeaderRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
        val qTag = TextView(context).apply {
            text = "“  ${initialQuote.tag}"
            typeface = monoFont
            setTextColor(amber)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            letterSpacing = 0.08f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val nextQuoteBtn = TextView(context).apply {
            text = "Next quote ↻"
            typeface = bodyFont
            setTextColor(Color.parseColor("#FFB3BECF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(48)
            setPadding(dp(12), dp(8), dp(4), dp(8))
            setOnClickListener {
                val idx = app?.container?.stateCache?.nextShuffledQuoteIndex(MotivationQuotes.all.size) ?: 0
                val next = MotivationQuotes.byIndex(idx)
                quoteTagView?.text = "“  ${next.tag}"
                quoteTextView?.text = next.text
            }
        }
        quoteHeaderRow.addView(qTag)
        quoteHeaderRow.addView(nextQuoteBtn)

        val qText = TextView(context).apply {
            text = initialQuote.text
            typeface = bodyFont
            setTextColor(Color.parseColor("#FFEDF2FA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setLineSpacing(dpF(3f), 1f)
            setPadding(0, dp(6), 0, 0)
        }
        quoteTagView = qTag
        quoteTextView = qText
        quoteCard.addView(quoteHeaderRow)
        quoteCard.addView(qText)
        contentWrapper.addView(quoteCard)

        // Minimum bottom spacer pushing Close button cleanly downward
        contentWrapper.addView(
            View(context),
            LinearLayout.LayoutParams(1, dp(24), 1f),
        )

        // Primary Close App & Go Home button
        val closeBtn = TextView(context).apply {
            text = "Close App & Go Home"
            typeface = displayFont
            setTextColor(Color.parseColor("#FF1E1300"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
            minHeight = dp(56)
            setPadding(dp(20), dp(14), dp(20), dp(14))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(16f)
                setColor(amber)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            setOnClickListener {
                closeAppAndGoHome(appCtx)
            }
        }
        contentWrapper.addView(closeBtn)

        scrollView.addView(
            contentWrapper,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        root.addView(
            scrollView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        return root
    }
}
