package io.github.urrurr.appblocker.enforce

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import io.github.urrurr.appblocker.ui.theme.isAppDark

/**
 * Small pill at the top of the screen with today's usage ("20 min"), drawn as an accessibility
 * overlay: no "display over other apps" permission needed, never takes touches or focus, fades
 * out after a few seconds.
 */
class UsageBanner(private val service: AccessibilityService) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var current: View? = null
    private val hide = Runnable { dismiss(animated = true) }

    fun show(text: String) {
        dismiss(animated = false)
        val view = runCatching { build(text) }.getOrNull() ?: return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = statusBarHeight() + dp(4)
            if (Build.VERSION.SDK_INT >= 30) fitInsetsTypes = 0
            windowAnimations = 0
        }
        if (runCatching { wm.addView(view, params) }.isFailure) return
        current = view
        view.alpha = 0f
        view.translationY = -dp(16).toFloat()
        view.animate().alpha(1f).translationY(0f).setDuration(200).start()
        main.postDelayed(hide, VISIBLE_MS)
    }

    fun dismiss(animated: Boolean) {
        main.removeCallbacks(hide)
        val view = current ?: return
        current = null
        if (animated) {
            view.animate().alpha(0f).translationY(-dp(16).toFloat()).setDuration(200)
                .withEndAction { runCatching { wm.removeView(view) } }.start()
        } else {
            runCatching { wm.removeView(view) }
        }
    }

    private fun build(text: String): View {
        val ctx: Context = service
        val (bg, fg) = colors(ctx, isAppDark(ctx))
        val pill = TextView(ctx).apply {
            this.text = text
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            maxLines = 1
            setPadding(dp(14), dp(6), dp(14), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(50).toFloat()
                setColor(bg)
            }
            elevation = dp(3).toFloat()
        }
        // Wrapper leaves room for the shadow.
        return FrameLayout(ctx).apply {
            setPadding(dp(6), dp(2), dp(6), dp(6))
            clipToPadding = false
            addView(pill, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    /** Background and text color; Material You colors where available. */
    private fun colors(ctx: Context, dark: Boolean): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= 31) {
            fun c(id: Int) = ctx.getColor(id)
            return if (dark) c(android.R.color.system_neutral1_800) to c(android.R.color.system_neutral1_50)
            else c(android.R.color.system_neutral1_50) to c(android.R.color.system_neutral1_900)
        }
        return if (dark) 0xFF2B312A.toInt() to 0xFFE1E4DB.toInt() else 0xFFEFF3E8.toInt() to 0xFF191D17.toInt()
    }

    private fun statusBarHeight(): Int {
        if (Build.VERSION.SDK_INT >= 30) {
            val insets = wm.currentWindowMetrics.windowInsets
            return insets.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.statusBars()).top
        }
        return dp(28)
    }

    private fun dp(v: Int): Int = (v * service.resources.displayMetrics.density).toInt()

    private companion object {
        const val VISIBLE_MS = 3_000L
    }
}
