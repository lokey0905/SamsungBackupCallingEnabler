package app.lokey0905.backupcalling.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lokey0905.backupcalling.data.StepLine

enum class Level { Ok, Warn, Error, Info }

enum class StepState { Done, Active, Locked, Optional }

@Composable
fun levelColor(level: Level): Color = when (level) {
    Level.Ok -> successColor
    Level.Warn -> warningColor
    Level.Error -> MaterialTheme.colorScheme.error
    Level.Info -> MaterialTheme.colorScheme.outline
}

@Composable
fun LevelIcon(level: Level, modifier: Modifier = Modifier) {
    val icon = when (level) {
        Level.Ok -> Icons.Filled.CheckCircle
        Level.Warn -> Icons.Filled.Warning
        Level.Error -> Icons.Filled.Clear
        Level.Info -> Icons.Filled.Info
    }
    Icon(icon, contentDescription = null, tint = levelColor(level), modifier = modifier.size(20.dp))
}

@Composable
fun StepCard(
    number: Int?,
    title: String,
    state: StepState,
    subtitle: String? = null,
    initiallyExpanded: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val dimmed = state == StepState.Locked
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (state == StepState.Active) MaterialTheme.colorScheme.surfaceContainerHigh
            else MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val badgeColor = when (state) {
                StepState.Done -> successColor
                StepState.Active -> MaterialTheme.colorScheme.primary
                StepState.Locked -> MaterialTheme.colorScheme.outlineVariant
                StepState.Optional -> MaterialTheme.colorScheme.tertiary
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .background(badgeColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (state == StepState.Done) {
                    Icon(
                        Icons.Filled.CheckCircle, null,
                        tint = MaterialTheme.colorScheme.surface, modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        text = number?.toString() ?: "+",
                        color = MaterialTheme.colorScheme.surface,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (dimmed) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(
                if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = if (expanded) "收合" else "展開",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        }
    }
}

@Composable
fun StatusRow(label: String, value: String, level: Level, note: String? = null) {
    Row(verticalAlignment = Alignment.Top) {
        LevelIcon(level, Modifier.padding(top = 2.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium)
            if (note != null) {
                Text(note, style = MaterialTheme.typography.bodySmall, color = levelColor(level))
            }
        }
    }
}

@Composable
fun StepLines(lines: List<StepLine>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.forEach { line ->
            val level = when (line.ok) {
                true -> Level.Ok
                false -> Level.Error
                null -> Level.Info
            }
            Row(verticalAlignment = Alignment.Top) {
                LevelIcon(level, Modifier.padding(top = 1.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(line.text, style = MaterialTheme.typography.bodyMedium)
                    line.detail?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}

/** 程式碼左右捲到底時，不把剩下的滑動交給外層（例如說明卡片的翻頁）。 */
private val KeepHorizontalScroll = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        Offset(available.x, 0f)

    override suspend fun onPostFling(consumed: Velocity, available: Velocity) =
        Velocity(available.x, 0f)
}

@Composable
fun CodeBlock(text: String, modifier: Modifier = Modifier, wrap: Boolean = true) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp)
    ) {
        SelectionContainer {
            Text(
                text = text,
                modifier = if (wrap) Modifier.padding(12.dp)
                else Modifier
                    .nestedScroll(KeepHorizontalScroll)
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                softWrap = wrap,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun NoticeBox(
    level: Level,
    title: String,
    body: String? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    val container = when (level) {
        Level.Ok -> MaterialTheme.colorScheme.primaryContainer
        Level.Warn -> MaterialTheme.colorScheme.tertiaryContainer
        Level.Error -> MaterialTheme.colorScheme.errorContainer
        Level.Info -> MaterialTheme.colorScheme.secondaryContainer
    }
    val onContainer = when (level) {
        Level.Ok -> MaterialTheme.colorScheme.onPrimaryContainer
        Level.Warn -> MaterialTheme.colorScheme.onTertiaryContainer
        Level.Error -> MaterialTheme.colorScheme.onErrorContainer
        Level.Info -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(color = container, contentColor = onContainer, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium)
            content?.invoke(this)
        }
    }
}

@Composable
fun Bullet(text: String) {
    Row {
        Text("•  ", style = MaterialTheme.typography.bodyMedium)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

// ------------------------------------------------------------ Intent helpers

fun Context.openUrl(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, "找不到可開啟連結的 App", Toast.LENGTH_SHORT).show()
    }
}

/** 開啟指定 App，成功回傳 true。 */
fun Context.launchApp(packageName: String): Boolean {
    val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
    return try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

/** 開啟「開發人員選項」；沒有啟用時退回系統設定首頁。 */
fun Context.openDeveloperOptions() {
    val intents = listOf(
        Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
        Intent(Settings.ACTION_SETTINGS)
    )
    for (intent in intents) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: ActivityNotFoundException) {
        }
    }
    Toast.makeText(this, "無法開啟設定", Toast.LENGTH_SHORT).show()
}

fun Context.isAppInstalled(packageName: String): Boolean =
    runCatching { packageManager.getPackageInfo(packageName, 0) }.isSuccess
