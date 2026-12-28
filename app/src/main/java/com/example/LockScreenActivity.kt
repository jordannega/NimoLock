package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.ActiveLockSnapshot
import com.example.ui.components.AppIconThumbnail
import com.example.ui.components.CountdownGauge
import com.example.ui.components.StatusPill
import com.example.ui.theme.IronlockTheme
import com.example.util.MotivationQuote
import com.example.util.MotivationQuotes
import com.example.util.TimeFormatters
import kotlinx.coroutines.delay

class LockScreenActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val blockedPackage = intent?.getStringExtra(EXTRA_BLOCKED_PACKAGE).orEmpty()
        val reason = intent?.getStringExtra(EXTRA_REASON).orEmpty()
        val isTamper = intent?.getBooleanExtra(EXTRA_IS_TAMPER, false) ?: false

        val app = application as IronlockApplication
        val cache = app.container.stateCache
        val initialAppLabel = when {
            reason == "TAMPER_CLOCK" -> "System Clock Guard"
            reason == "TAMPER_UNINSTALL" -> "Uninstall Shield"
            reason == "TAMPER_SETTINGS" -> "Settings Guard"
            blockedPackage.isNotBlank() -> runCatching {
                val info = packageManager.getApplicationInfo(blockedPackage, 0)
                packageManager.getApplicationLabel(info).toString()
            }.getOrDefault(blockedPackage)
            else -> "Protected App"
        }

        val initialQuote = MotivationQuotes.byIndex(
            cache.nextShuffledQuoteIndex(MotivationQuotes.all.size)
        )

        setContent {
            IronlockTheme(darkTheme = true) {
                var snapshot by remember { mutableStateOf<ActiveLockSnapshot?>(cache.getSnapshot()) }
                var currentQuote by remember { mutableStateOf(initialQuote) }

                LaunchedEffect(Unit) {
                    while (true) {
                        val current = cache.getSnapshot()
                        snapshot = current
                        if (current == null || current.remainingMs <= 0L) {
                            finish()
                            break
                        }
                        delay(500L)
                    }
                }

                // Back button never drops user back into the blocked app
                BackHandler {
                    navigateToHome()
                }

                BlockerShieldScreen(
                    blockedPackage = blockedPackage,
                    blockedAppLabel = initialAppLabel,
                    isTamper = isTamper,
                    snapshot = snapshot,
                    quote = currentQuote,
                    onNextQuote = {
                        currentQuote = MotivationQuotes.byIndex(
                            cache.nextShuffledQuoteIndex(MotivationQuotes.all.size)
                        )
                    },
                    onReturnHome = ::navigateToHome,
                )
            }
        }
    }

    private fun navigateToHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { startActivity(homeIntent) }
        finish()
    }

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "extra_blocked_package"
        const val EXTRA_REASON = "extra_reason"
        const val EXTRA_IS_TAMPER = "extra_is_tamper"
    }
}

@Composable
private fun BlockerShieldScreen(
    blockedPackage: String,
    blockedAppLabel: String,
    isTamper: Boolean,
    snapshot: ActiveLockSnapshot?,
    quote: MotivationQuote,
    onNextQuote: () -> Unit,
    onReturnHome: () -> Unit,
) {
    val bgPreview = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_sealed_bg)
    } else {
        null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-screen armored obsidian vault background conveying permanent lockdown
        AsyncImage(
            model = R.drawable.img_sealed_bg,
            contentDescription = "Sealed vault background",
            placeholder = bgPreview,
            error = bgPreview,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        // Deep obsidian atmospheric scrim for crisp foreground legibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0xDC070A0F),
                        0.45f to Color(0xA6070A0F),
                        0.75f to Color(0xCC070A0F),
                        1.0f to Color(0xF2070A0F),
                    )
                ),
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.widthIn(max = 460.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color(0xFFE6ECF5),
                        )
                    }
                    StatusPill(
                        text = if (isTamper) "TAMPER BLOCKED" else "PERMANENTLY SEALED",
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        dotColor = MaterialTheme.colorScheme.error,
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Real blocked app icon with glowing lock badge (or warning shield for tamper)
                Box(contentAlignment = Alignment.BottomEnd) {
                    Surface(
                        color = Color(0xCC111620),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
                        modifier = Modifier.size(78.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(12.dp)) {
                            if (!isTamper && blockedPackage.isNotBlank()) {
                                AppIconThumbnail(
                                    packageName = blockedPackage,
                                    appName = blockedAppLabel,
                                    size = 52.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = "Tamper shield",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(38.dp),
                                )
                            }
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.error,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(2.dp, Color(0xFF0B0E14)),
                        modifier = Modifier.size(26.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Locked",
                            tint = Color(0xFF0B0E14),
                            modifier = Modifier.padding(5.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = blockedAppLabel,
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color(0xFFF5F7FB),
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        if (isTamper) R.string.blocker_tamper_warning else R.string.blocker_no_bypass
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB3BECF),
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(22.dp))

                // Precision live countdown vault gauge
                Surface(
                    color = Color(0xB80E131D),
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vertical = 18.dp, horizontal = 16.dp),
                    ) {
                        CountdownGauge(
                            progress = snapshot?.progress ?: 0f,
                            countdownText = TimeFormatters.formatCountdown(snapshot?.remainingMs ?: 0L),
                            subtitleText = if (snapshot != null) {
                                "Unlocks ${TimeFormatters.formatUnlockTimestamp(snapshot.endEpochMs)}"
                            } else {
                                "Strictly sealed"
                            },
                            accentColor = MaterialTheme.colorScheme.primary,
                            size = 216.dp,
                        )
                        if (snapshot != null && snapshot.blockedAttempts > 0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            StatusPill(
                                text = "${snapshot.blockedAttempts} TEMPTATION${if (snapshot.blockedAttempts == 1) "" else "S"} DEFLECTED",
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                dotColor = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Non-repeating motivational quote card
                Surface(
                    color = Color(0xCC121824),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, Color(0x40F5A623)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("blocker_quote_card"),
                ) {
                    Column(modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.FormatQuote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = quote.tag,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            IconButton(
                                onClick = onNextQuote,
                                modifier = Modifier.testTag("blocker_next_quote_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "Show another motivational quote",
                                    tint = Color(0xFF9FB0C7),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        AnimatedContent(
                            targetState = quote.text,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "blocker_quote_anim",
                        ) { text ->
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontStyle = FontStyle.Italic,
                                ),
                                color = Color(0xFFEDF2FA),
                                modifier = Modifier.padding(end = 10.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = onReturnHome,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("blocker_return_home_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Home,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.blocker_return_home),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
