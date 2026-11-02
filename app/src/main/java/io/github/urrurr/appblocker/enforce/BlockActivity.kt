package io.github.urrurr.appblocker.enforce

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.ui.components.AppIcon
import io.github.urrurr.appblocker.ui.theme.AppTheme
import io.github.urrurr.appblocker.ui.theme.applyWindowStyle
import io.github.urrurr.appblocker.ui.theme.isAppDark

/** Full screen shown instead of a blocked app or website. */
class BlockActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyWindowStyle(isAppDark(this))
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goHome()
        })
        render()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        render()
    }

    private fun render() {
        val pkg = intent.getStringExtra(EXTRA_PKG) ?: ""
        val reason = runCatching { BlockReason.valueOf(intent.getStringExtra(EXTRA_REASON) ?: "") }
            .getOrDefault(BlockReason.APP_LIMIT)
        val detail = intent.getStringExtra(EXTRA_DETAIL)
        setContent {
            AppTheme {
                BlockScreen(pkg, reason, detail, onClose = ::goHome, onEmergency = { startEmergency(pkg, reason) })
            }
        }
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun startEmergency(pkg: String, reason: BlockReason) {
        val until = graph.emergency.start() ?: return
        graph.enforcer.reevaluate()
        if (reason != BlockReason.WEBSITE) {
            packageManager.getLaunchIntentForPackage(pkg)?.let {
                startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        if (until > 0) finish()
    }

    companion object {
        private const val EXTRA_PKG = "pkg"
        private const val EXTRA_REASON = "reason"
        private const val EXTRA_DETAIL = "detail"

        fun intent(context: Context, pkg: String, reason: BlockReason, detail: String?): Intent =
            Intent(context, BlockActivity::class.java)
                .putExtra(EXTRA_PKG, pkg)
                .putExtra(EXTRA_REASON, reason.name)
                .putExtra(EXTRA_DETAIL, detail)
    }
}

@Composable
private fun BlockScreen(
    pkg: String,
    reason: BlockReason,
    detail: String?,
    onClose: () -> Unit,
    onEmergency: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val g = context.graph
    val label = remember(pkg) { g.apps.label(pkg) }
    var pausesLeft by remember { mutableIntStateOf(g.emergency.remainingToday()) }
    val explanation = when (reason) {
        BlockReason.FOCUS -> "$label is blocked during your focus session. Stay on it!"
        BlockReason.BEDTIME -> "It's bedtime. $label is blocked until bedtime ends."
        BlockReason.APP_WINDOW -> "$label is not allowed at this time of day."
        BlockReason.GROUP_WINDOW -> "The group \"${detail ?: ""}\" is not allowed at this time of day."
        BlockReason.APP_LIMIT -> "You've used up your daily limit for $label. See you tomorrow."
        BlockReason.GROUP_LIMIT -> "The shared daily limit of the group \"${detail ?: ""}\" is used up."
        BlockReason.LAUNCH_LIMIT -> "You've already opened $label as often today as you wanted."
        BlockReason.WEBSITE -> "${detail ?: "This website"} is on your block list."
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AppIcon(pkg, size = 88.dp)
            Spacer(Modifier.height(24.dp))
            Text(reason.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Text(
                explanation,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(40.dp))
            Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Close") }
            Spacer(Modifier.height(12.dp))
            if (pausesLeft > 0) {
                val minutes = g.settings.value.emergencyPauseMinutes
                OutlinedButton(
                    onClick = { onEmergency(); pausesLeft = g.emergency.remainingToday() },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Emergency pause: $minutes min ($pausesLeft left today)") }
            } else {
                Text(
                    "No emergency pauses left today.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
