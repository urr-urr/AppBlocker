package io.github.urrurr.appblocker.enforce

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.res.Configuration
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.asAndroidBitmap
import io.github.urrurr.appblocker.graph

/**
 * Short banner at the top of the screen (like Mindful's usage reminder), drawn as an
 * accessibility overlay: no "display over other apps" permission needed, never takes touches
 * or focus, fades out after a few seconds.
 */
class UsageBanner(private val service: AccessibilityService) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var current: View? = null
    private val hide = Runnable { dismiss(animated = true) }

    fun show(pkg: String, title: String, subtitle: String) {
        dismiss(animated = false)
        val view = runCatching { build(pkg, title, subtitle) }.getOrNull() ?: return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP
            y = statusBarHeight() + dp(8)
            if (Build.VERSION.SDK_INT >= 30) fitInsetsTypes = 0
            windowAnimations = 0
        }
        if (runCatching { wm.addView(view, params) }.isFailure) return
        current = view
        view.alpha = 0f
        view.translationY = -dp(24).toFloat()
        view.animate().alpha(1f).translationY(0f).setDuration(250).start()
        main.postDelayed(hide, VISIBLE_MS)
    }

    fun dismiss(animated: Boolean) {
        main.removeCallbacks(hide)
        val view = current ?: return
        current = null
        if (animated) {
            view.animate().alpha(0f).translationY(-dp(24).toFloat()).setDuration(250)
                .withEndAction { runCatching { wm.removeView(view) } }.start()
        } else {
            runCatching { wm.removeView(view) }
        }
    }

    private fun build(pkg: String, title: String, subtitle: String): View {
        val ctx: Context = service
        val dark = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val (bg, fg, fgVariant) = colors(ctx, dark)

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(20), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(bg)
            }
            elevation = dp(6).toFloat()
        }
        service.graph.apps.icon(pkg)?.let { icon ->
            card.addView(
                ImageView(ctx).apply { setImageBitmap(icon.asAndroidBitmap()) },
                LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(14) },
            )
        }
        val texts = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(ctx).apply {
            text = title
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            maxLines = 1
        })
        texts.addView(TextView(ctx).apply {
            text = subtitle
            setTextColor(fgVariant)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 1
        })
        card.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        // Wrapper gives the card side margins and room for its shadow.
        return FrameLayout(ctx).apply {
            setPadding(dp(12), dp(4), dp(12), dp(12))
            clipToPadding = false
            addView(card, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    /** Background, text and secondary text color; Material You colors where available. */
    private fun colors(ctx: Context, dark: Boolean): Triple<Int, Int, Int> {
        if (Build.VERSION.SDK_INT >= 31) {
            fun c(id: Int) = ctx.getColor(id)
            return if (dark) Triple(
                c(android.R.color.system_neutral1_800), c(android.R.color.system_neutral1_50), c(android.R.color.system_accent1_200),
            ) else Triple(
                c(android.R.color.system_neutral1_50), c(android.R.color.system_neutral1_900), c(android.R.color.system_accent1_600),
            )
        }
        return if (dark) Triple(0xFF2B312A.toInt(), 0xFFE1E4DB.toInt(), 0xFFA1D39A.toInt())
        else Triple(0xFFEFF3E8.toInt(), 0xFF191D17.toInt(), 0xFF3B6939.toInt())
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
        const val VISIBLE_MS = 4_500L
    }
}
