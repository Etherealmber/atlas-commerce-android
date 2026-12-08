package ma.etherealmber.atlascommerce.ui.components

import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import ma.etherealmber.atlascommerce.core.session.SessionUser
import ma.etherealmber.atlascommerce.ui.icons.AtlasIcons as Icons
import ma.etherealmber.atlascommerce.ui.i18n.atlasText
import ma.etherealmber.atlascommerce.ui.theme.LocalAtlasDarkTheme

private fun remainingClock(millis: Long): String {
    val seconds = (millis.coerceAtLeast(0L) + 999L) / 1_000L
    return "%02d:%02d".format(seconds / 60L, seconds % 60L)
}

private fun remainingMinutes(millis: Long): String =
    "${(millis.coerceAtLeast(0L) + 59_999L) / 60_000L}m"

internal fun shouldShowDemoStartPrompt(
    demoState: String?,
    introSeen: Boolean,
    reopened: Boolean = false,
): Boolean = demoState == "new" && !introSeen && !reopened

@Composable
fun rememberDemoRemaining(user: SessionUser): Long {
    val expiry = user.demoExpiresAtMillis ?: return 0L
    var remaining by remember(user.scopeIdentity, expiry) {
        mutableLongStateOf((expiry - System.currentTimeMillis()).coerceAtLeast(0L))
    }
    LaunchedEffect(expiry) {
        while (true) {
            remaining = (expiry - System.currentTimeMillis()).coerceAtLeast(0L)
            if (remaining == 0L) break
            delay(1_000L)
        }
    }
    return remaining
}

@Composable
fun DemoSessionPresentation(
    user: SessionUser,
    remaining: Long,
    infoRequest: Int,
    onInfoHandled: () -> Unit,
    onMarkIntroSeen: () -> Unit,
    onLeave: () -> Unit,
) {
    if (user.demoExpiresAtMillis == null) return
    var introOpen by rememberSaveable(user.scopeIdentity) {
        mutableStateOf(shouldShowDemoStartPrompt(user.demoState, introSeen = false))
    }
    var introSeen by rememberSaveable(user.scopeIdentity) { mutableStateOf(user.demoState != "new") }
    var reopened by remember { mutableStateOf(false) }
    LaunchedEffect(user.demoState, introSeen) {
        if (shouldShowDemoStartPrompt(user.demoState, introSeen)) introOpen = true
    }
    LaunchedEffect(infoRequest) {
        if (infoRequest > 0) {
            if (!introOpen) reopened = true
            introOpen = true
            onInfoHandled()
        }
    }
    if (introOpen) {
        val firstIntro = shouldShowDemoStartPrompt(user.demoState, introSeen, reopened)
        val closeIntro = {
            introOpen = false
            reopened = false
            if (firstIntro) {
                introSeen = true
                onMarkIntroSeen()
            }
        }
        if (LocalConfiguration.current.screenWidthDp >= 600) {
            Dialog(onDismissRequest = closeIntro, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                DemoIntroContent(
                    minutes = user.demoMinutes ?: 20,
                    remaining = remaining,
                    alreadyStarted = !firstIntro,
                    onStart = closeIntro,
                    onLeave = onLeave,
                    modifier = Modifier.widthIn(max = 440.dp).padding(horizontal = 24.dp),
                )
            }
        } else {
            ModalBottomSheet(
                onDismissRequest = closeIntro,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                DemoIntroContent(
                    minutes = user.demoMinutes ?: 20,
                    remaining = remaining,
                    alreadyStarted = !firstIntro,
                    onStart = closeIntro,
                    onLeave = onLeave,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp),
                )
            }
        }
    }
}

@Composable
fun DemoTimerBarAction(
    remaining: Long,
    expanded: Boolean,
    tabletMode: Boolean,
    onInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalAtlasDarkTheme.current
    val background = if (dark) Color(0xFFFAFAFA) else Color(0xFF0F172A)
    val foreground = if (dark) Color(0xFF0A0A0A) else Color(0xFFF8FAFC)
    val urgent = remaining <= 180_000L
    val timeColor = if (urgent) Color(0xFFEF4444) else foreground
    Surface(
        modifier = modifier.height(34.dp),
        shape = CircleShape,
        color = background,
        shadowElevation = if (tabletMode) 0.dp else 3.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (tabletMode) 10.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                Icons.Outlined.HourglassBottom,
                contentDescription = null,
                tint = if (urgent) timeColor else Color(0xFFF97316),
                modifier = Modifier.size(16.dp),
            )
            if (tabletMode) {
                Text(atlasText("DÉMO", "DEMO", "تجريبي"), color = foreground, fontSize = 10.sp, letterSpacing = 0.4.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                remainingMinutes(remaining),
                color = timeColor,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
            if (expanded || tabletMode) {
                IconButton(onClick = onInfo, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = atlasText("À propos de la démo", "About the demo", "حول العرض التجريبي"),
                        tint = foreground,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DemoIntroContent(
    minutes: Int,
    remaining: Long,
    alreadyStarted: Boolean,
    onStart: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalAtlasDarkTheme.current
    val container = if (dark) Color(0xFFFAFAFA) else Color(0xFF0A0A0A)
    val label = if (dark) Color(0xFF0A0A0A) else Color(0xFFFAFAFA)
    Surface(
        modifier = modifier.padding(bottom = 24.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 12.dp,
    ) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(color = Color(0xFFF97316).copy(alpha = 0.13f), shape = CircleShape) {
                Text(atlasText("MODE DÉMO", "DEMO MODE", "الوضع التجريبي"), modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), color = Color(0xFFF97316), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            }
            Text(
                text = if (alreadyStarted) {
                    atlasText("Votre démo est déjà en cours", "Your demo is already running", "العرض التجريبي قيد التشغيل بالفعل")
                } else {
                    atlasText("${minutes} minutes pour tout essayer", "${minutes} minutes to try everything", "${minutes} دقيقة لتجربة كل شيء")
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            DemoBullet("${minutes} min d’essai", ", une fois toutes les 24 heures sur cet appareil.", "${minutes} min trial", ", once every 24 hours on this device.", "${minutes} دقيقة تجريبية", "، مرة كل 24 ساعة على هذا الجهاز.")
            DemoBullet("Données fictives", " : créez, modifiez ou supprimez librement produits, ventes, clients…", "Fictitious data", " : freely create, edit, or delete products, sales, customers…", "بيانات وهمية", " : أنشئ المنتجات والمبيعات والعملاء وعدّلها أو احذفها بحرية…")
            DemoBullet("Remise à zéro automatique", " : la base de démo est effacée à la fin des ${minutes} minutes.", "Automatic reset", " : the demo database is erased after ${minutes} minutes.", "إعادة ضبط تلقائية", " : تُمسح قاعدة البيانات التجريبية بعد ${minutes} دقيقة.")
            DemoBullet("Aucun accès à vos vraies données", " : la démo tourne sur sa propre petite base SQLite.", "No access to your real data", " : the demo runs on its own small SQLite database.", "لا وصول إلى بياناتك الحقيقية", " : يعمل العرض على قاعدة SQLite مستقلة.")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(atlasText("Temps restant :", "Time remaining:", "الوقت المتبقي:"), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.width(6.dp))
                Text(remainingClock(remaining), style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace), fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onStart,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = label),
            ) {
                Text(
                    text = if (alreadyStarted) {
                        atlasText("Continuer la démo", "Continue demo", "متابعة العرض التجريبي")
                    } else {
                        atlasText("Commencer la démo", "Start demo", "ابدأ العرض التجريبي")
                    },
                    fontWeight = FontWeight.SemiBold,
                )
            }
            TextButton(onClick = onLeave, modifier = Modifier.fillMaxWidth()) {
                Text(atlasText("Quitter la démo", "Leave demo", "إنهاء العرض التجريبي"))
            }
        }
    }
}

@Composable
private fun DemoBullet(frBold: String, frTail: String, enBold: String, enTail: String, arBold: String, arTail: String) {
    val boldText = atlasText(frBold, enBold, arBold)
    val tailText = atlasText(frTail, enTail, arTail)
    val text = buildAnnotatedString {
        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
        append(boldText)
        pop()
        append(tailText)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        Text("•", color = Color(0xFFF97316), fontWeight = FontWeight.Bold)
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}
