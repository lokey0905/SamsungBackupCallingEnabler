package app.lokey0905.backupcalling.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.lokey0905.backupcalling.data.BackupCallingTool
import app.lokey0905.backupcalling.data.SideloadConfig
import app.lokey0905.backupcalling.data.Support
import app.lokey0905.backupcalling.data.TaiwanCarriers
import app.lokey0905.backupcalling.shizuku.ShizukuManager
import kotlinx.coroutines.launch

internal object Links {
    const val HACKMD = "https://hackmd.io/@lokey0905/SJXyUjYTzl"
    const val PCCR = "https://github.com/pccr10001/samsung-cross-sim-enabler"
    const val SHIZUKU_PLAY = "https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api"
    const val SHIZUKU_DOWNLOAD = "https://shizuku.rikka.app/download/"
    const val SHIZUKU_GUIDE = "https://shizuku.rikka.app/guide/setup/"
    const val PIXEL_IMS = "https://github.com/kyujin-cho/pixel-volte-patch/releases"
}

private class GuidePage(val title: String, val content: @Composable ColumnScope.() -> Unit)

/** 「配對並啟動 Shizuku」在說明卡片中的頁碼（從 0 起算）。 */
const val GUIDE_PAGE_SHIZUKU = 3

/** 使用說明與注意事項：可左右滑動的卡片。 */
@Composable
fun GuideDialog(initialPage: Int = 0, onDismiss: () -> Unit) {
    val pages = guidePages()
    val pager = rememberPagerState(initialPage = initialPage.coerceIn(0, pages.lastIndex)) { pages.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == pages.lastIndex

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 640.dp),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Column(Modifier.padding(top = 20.dp, bottom = 12.dp)) {
                Row(Modifier.padding(start = 24.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "使用說明 ${pager.currentPage + 1} / ${pages.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            pages[pager.currentPage].title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "關閉") }
                }

                HorizontalPager(
                    state = pager,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    pageSpacing = 16.dp
                ) { index ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pages[index].content(this)
                    }
                }

                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                        enabled = pager.currentPage > 0
                    ) { Text("上一頁") }
                    Row(
                        Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                    ) {
                        repeat(pages.size) { i ->
                            Box(
                                Modifier
                                    .size(if (i == pager.currentPage) 8.dp else 6.dp)
                                    .background(
                                        if (i == pager.currentPage) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant,
                                        CircleShape
                                    )
                            )
                        }
                    }
                    if (last) {
                        Button(onClick = onDismiss) { Text("開始使用") }
                    } else {
                        TextButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) {
                            Text("下一頁")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NumberedStep(n: Int, text: String, action: (@Composable () -> Unit)? = null) {
    Row {
        Text(
            "$n",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(20.dp)
        )
        Column {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            // TextButton 自帶左側內距，往左移一點讓文字對齊
            if (action != null) Box(Modifier.offset(x = (-12).dp)) { action() }
        }
    }
}

/** 比較用的小區塊；有 tag 的是本 App 開啟的功能，用強調色。 */
@Composable
private fun CompareTile(title: String, vararg lines: String, tag: String? = null) {
    val highlight = tag != null
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (highlight) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurface
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (tag != null) {
                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primary) {
                        Text(
                            tag,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            lines.forEach { Bullet(it) }
        }
    }
}

/** 外部連結的小卡片按鈕：標題、一句說明、來源。 */
@Composable
private fun LinkCard(
    icon: ImageVector,
    title: String,
    description: String,
    source: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 6.dp)
            )
            Text(description, style = MaterialTheme.typography.bodySmall)
            Text(
                source,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun guidePages(): List<GuidePage> {
    val context = LocalContext.current
    return listOf(
        GuidePage("這個 App 做什麼") {
            Paragraph(
                "透過 Shizuku（免 Root、免電腦）把 Cross-SIM 設定檔載入三星的 ePDG，" +
                    "讓台灣門號在國外透過第二張卡的行動數據打電話、收簡訊（Backup Calling）。"
            )
            Paragraph("全程不用電腦、不用重新開機。")
            var showCommands by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick = { showCommands = !showCommands }) {
                Text(if (showCommands) "隱藏 adb 指令" else "顯示等同的 adb 指令")
            }
            if (showCommands) {
                CodeBlock(
                    "# 寫入 ${SideloadConfig.TARGET_PATH}\n" +
                        "settings put system ims_settings_sideloading_enabled 1\n" +
                        "settings put secure ims_settings_sideloading_enabled 1\n" +
                        BackupCallingTool.ACTIVATE_COMMANDS.joinToString("\n"),
                    wrap = false
                )
                Text(
                    "早期 One UI 8.0 讀 system，8.5 / 9.0 與 2026-08 之後的 8.0 修補改讀 secure，所以兩邊都寫。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                "參考資料",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LinkCard(
                    icon = Icons.Filled.Create, title = "手動設定教學", description = "用電腦 adb 設定",
                    source = "lokey0905 · HackMD", onClick = { context.openUrl(Links.HACKMD) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                LinkCard(
                    icon = Icons.Filled.Build, title = "運作原理", description = "支援版本與技術細節",
                    source = "pccr10001 · GitHub", onClick = { context.openUrl(Links.PCCR) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        },
        GuidePage("和 Wi-Fi 通話有什麼不同") {
            Paragraph("在國外要用台灣門號打電話、收簡訊，有三種方式：")
            CompareTile(
                "Wi-Fi 通話（VoWiFi）",
                "透過 Wi-Fi 連回台灣電信商。",
                "一定要連上 Wi-Fi，離開 Wi-Fi 就不能用。",
                "手機內建，不需要本 App。"
            )
            CompareTile(
                "備份通話（Cross-SIM）",
                "一樣連回台灣電信商，但改走第二張卡的行動數據。",
                "不用 Wi-Fi，台灣門號也不用開漫遊。",
                "三星內建，但台灣門號預設沒有開放，本 App 就是用來打開它。",
                "會用到第二張卡的數據流量。",
                tag = "本 App"
            )
            CompareTile(
                "國際漫遊",
                "台灣門號直接連上國外電信的網路。",
                "不需要第二張卡，但要另外開通，通常費用較高。"
            )
            NoticeBox(
                Level.Info, "和 Wi-Fi 通話的關係",
                "備份通話是建立在 Wi-Fi 通話的技術上。有 Wi-Fi 時手機會用 Wi-Fi 通話；沒有 Wi-Fi、台灣門號又沒有訊號或訊號很差時，" +
                    "才改走第二張卡。所以台灣門號要支援並開啟 Wi-Fi 通話，不支援的門號（例如台灣之星）就無法使用。"
            )
        },
        GuidePage("使用前注意") {
            NoticeBox(Level.Error, "實驗性功能，請自行承擔風險") {
                Bullet("可能暫時影響通話或簡訊。如果這是你唯一的緊急聯絡手機，請先測試，不要直接依賴。")
                Bullet("套用時會重啟 ePDG 服務，Wi-Fi 通話會中斷幾秒，請不要在通話中執行。")
            }
            Bullet("需要 One UI 8.0 以上（在「設定 > 關於手機 > 軟體資訊」查看）。One UI 7 以前沒有這個設定檔機制，載入也不會生效。")
            Bullet("系統更新（OTA）後 ePDG 會依原廠設定重建，需要回到本 App 重新套用。")
            Bullet("要還原請用本 App 的「還原」，不要恢復原廠設定或清除 com.sec.imsservice 的資料。")
            Bullet("第二張卡如果按流量計費（例如 HanaCell），主要數據卡異常時可能會被誤用；必要時請關閉「數據切換」。")
        },
        GuidePage("配對並啟動 Shizuku") {
            Paragraph("本 App 透過 Shizuku 取得和電腦 adb 相同的權限，不需要電腦。第一次使用要先配對，跟著下面做就好。")
            NumberedStep(1, "安裝 Shizuku。") {
                TextButton(onClick = { context.openUrl(Links.SHIZUKU_PLAY) }) { Text("到 Google Play 安裝") }
            }
            NumberedStep(2, "開啟開發人員選項：到「設定 > 關於手機 > 軟體資訊」，連續點「版本號碼」7 次。")
            NumberedStep(3, "連上 Wi-Fi，到「設定 > 開發人員選項」開啟「無線偵錯」。") {
                TextButton(onClick = { context.openDeveloperOptions() }) { Text("開啟開發人員選項") }
            }
            NumberedStep(4, "打開 Shizuku，在「透過無線偵錯啟動」按「配對」，並允許 Shizuku 顯示通知。") {
                TextButton(onClick = {
                    if (!context.launchApp(ShizukuManager.SHIZUKU_PACKAGE)) context.openUrl(Links.SHIZUKU_PLAY)
                }) { Text("打開 Shizuku") }
            }
            NumberedStep(5, "回到「無線偵錯」，點「使用配對碼配對裝置」，畫面會出現 6 位數配對碼。")
            NumberedStep(6, "畫面先不要關，從螢幕上方往下拉出通知，在 Shizuku 的通知裡輸入配對碼。")
            NumberedStep(7, "回到 Shizuku 按「啟動」，看到「Shizuku 正在執行」就完成了。")
            NumberedStep(8, "回到本 App，按「授權 Shizuku」並選「允許」。")
            NoticeBox(
                Level.Info, "重新開機後",
                "配對只要做一次。之後每次重新開機，確認「無線偵錯」是開啟的，再到 Shizuku 按「啟動」即可（Root 裝置除外）。"
            )
            Text(
                "「無線偵錯」是灰色不能開？在設定裡搜尋「自動封鎖程式」，暫時關閉後再試。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = { context.openUrl(Links.SHIZUKU_GUIDE) }) { Text("Shizuku 官方說明") }
        },
        GuidePage("台灣電信支援") {
            TaiwanCarriers.all.forEach { c ->
                val level = when (c.support) {
                    Support.Verified -> Level.Ok
                    Support.Likely -> Level.Warn
                    Support.Unlikely -> Level.Warn
                    Support.Unsupported -> Level.Error
                }
                StatusRow("${c.name} ${c.mno}", c.summary, level)
            }
            Text(
                "台灣大、遠傳的 Wi-Fi 通話預設是關的，請先到「設定 > 連接 > Wi-Fi 通話」開啟，門號也要開通 VoLTE。" +
                    "電信商是否允許從國外的行動網路連線，目前只有中華電信實測過。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        GuidePage("讓 Cross-SIM 生效") {
            NumberedStep(1, "兩張卡都要在「SIM 卡管理員」裡啟用，Cross-SIM 才會開啟。設定檔已經載入的話，第二張卡一啟用就會自動開啟，不用再按任何按鈕。")
            NumberedStep(2, "台灣門號要開啟 Wi-Fi 通話（設定 > 連接 > Wi-Fi 通話）。")
            NumberedStep(3, "生效後到「設定 > 連接 > SIM 卡管理員」開啟「數據切換與備份通話」（原本叫「數據切換」）。")
            NumberedStep(4, "在國外關閉 Wi-Fi，讓第二張卡上網，打電話或收簡訊確認。")
            NoticeBox(Level.Info, "開發者的測試環境") {
                Bullet("中華電信 SIM 在卡槽 1")
                Bullet("日本 au / IIJ 數據卡在卡槽 2")
            }
        },
        GuidePage("沒有生效怎麼辦") {
            NumberedStep(1, "先看步驟 5「確認是否生效」列出的原因。")
            NumberedStep(2, "按步驟 4 的「立即生效」重新觸發，或開關一次飛航模式。")
            NumberedStep(3, "還是不行再重新開機。開機後要重新啟動 Shizuku。")
            Text(
                "想看開機時的 log：到「開發人員選項 > 記錄器緩衝區大小」改成 16M，否則 log 會在 Shizuku 啟動前被覆蓋。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = { context.openDeveloperOptions() }) { Text("開啟開發人員選項") }
            NoticeBox(
                Level.Info, "還原",
                "「還原」會關閉開關、刪除設定檔，並讓 ePDG 回到原廠設定。Cross-SIM 狀態沒有回到 0 時，重新開機即可。"
            )
        }
    )
}
