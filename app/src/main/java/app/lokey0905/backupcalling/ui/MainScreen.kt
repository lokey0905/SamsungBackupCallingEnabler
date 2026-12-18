package app.lokey0905.backupcalling.ui

import android.content.ClipData
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lokey0905.backupcalling.BuildConfig
import app.lokey0905.backupcalling.data.CheckState
import app.lokey0905.backupcalling.data.DeviceInfo
import app.lokey0905.backupcalling.data.Overall
import app.lokey0905.backupcalling.data.ProfileKey
import app.lokey0905.backupcalling.data.SideloadConfig
import app.lokey0905.backupcalling.data.Support
import app.lokey0905.backupcalling.data.TaiwanCarriers
import app.lokey0905.backupcalling.shizuku.ShizukuManager
import app.lokey0905.backupcalling.shizuku.ShizukuStatus
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val PIXEL_IMS_PACKAGE = "dev.bluehouse.enablevolte"

private enum class PendingDialog { Apply, Reboot, Rollback, ExportLog }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var dialog by remember { mutableStateOf<PendingDialog?>(null) }
    // 目前開啟的說明頁（null 表示沒有開啟）
    var guidePage by rememberSaveable { mutableStateOf(if (vm.showGuideOnStart) 0 else null) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFromUri(uri)
    }
    // 操作進行中離開 App 會取消正在執行的步驟（例如等待 ePDG 回報），先擋下返回。
    val context = LocalContext.current
    BackHandler(enabled = ui.busy != null) {
        Toast.makeText(context, "請等「${ui.busy?.trimEnd('…')}」完成", Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(ui.message) {
        ui.message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Backup Calling 啟用器", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "三星 Cross-SIM 設定檔載入工具 · 免 Root",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { guidePage = 0 }) {
                        Icon(Icons.Outlined.Info, contentDescription = "使用說明")
                    }
                    IconButton(onClick = {
                        vm.refreshShizuku()
                        if (ui.ready) vm.refreshDevice()
                    }) { Icon(Icons.Filled.Refresh, contentDescription = "重新整理") }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            if (ui.busy != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(
                    ui.busy!!,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { ShizukuStep(ui, vm, onPairingGuide = { guidePage = GUIDE_PAGE_SHIZUKU }) }
                item { DeviceStep(ui, vm) }
                item { ProfileStep(ui, vm, onImport = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }) }
                item { ApplyStep(ui, onApply = { dialog = PendingDialog.Apply }, onActivate = vm::activate, onReboot = { dialog = PendingDialog.Reboot }) }
                item { VerifyStep(ui, vm, onExport = { dialog = PendingDialog.ExportLog }) }
                item { CarrierConfigStep(ui, vm) }
                item { RollbackStep(ui, onRollback = { dialog = PendingDialog.Rollback }, onReboot = { dialog = PendingDialog.Reboot }) }
                item { LogCard(ui, vm) }
                item { Footer() }
            }
        }
    }

    guidePage?.let { page ->
        GuideDialog(initialPage = page, onDismiss = {
            guidePage = null
            vm.markGuideSeen()
        })
    }

    when (dialog) {
        PendingDialog.Apply -> ApplyDialog(ui, onConfirm = { dialog = null; vm.apply() }, onDismiss = { dialog = null })
        PendingDialog.Reboot -> ConfirmDialog(
            title = "立即重新開機？",
            text = "免重開機的方式沒有生效時才需要重新開機。開機後請重新啟動 Shizuku，再回到本 App 檢查。",
            confirm = "重新開機",
            onConfirm = { dialog = null; vm.reboot() },
            onDismiss = { dialog = null }
        )
        PendingDialog.Rollback -> ConfirmDialog(
            title = "還原設定？",
            text = "會關閉 sideloading（system 與 secure）、刪除設定檔，並讓 ePDG 回到原廠設定。重啟 ePDG 時 Wi-Fi 通話會中斷幾秒。",
            confirm = "還原",
            destructive = true,
            onConfirm = { dialog = null; vm.rollback() },
            onDismiss = { dialog = null }
        )
        PendingDialog.ExportLog -> ConfirmDialog(
            title = "匯出完整 log？",
            text = "完整 log 含有 IMSI、ICCID、電話號碼等個人資料，分享前請先遮蔽。檔案會存到 下載/BackupCalling/。",
            confirm = "匯出",
            onConfirm = { dialog = null; vm.exportLog() },
            onDismiss = { dialog = null }
        )
        null -> Unit
    }
}

// ============================================================ 步驟 1：Shizuku

@Composable
private fun ShizukuStep(ui: UiState, vm: MainViewModel, onPairingGuide: () -> Unit) {
    val context = LocalContext.current
    val state = if (ui.ready) StepState.Done else StepState.Active
    val subtitle = when (ui.shizuku) {
        ShizukuStatus.Checking -> "檢查中…"
        ShizukuStatus.NotInstalled -> "尚未安裝 Shizuku"
        ShizukuStatus.NotRunning -> "Shizuku 尚未啟動"
        ShizukuStatus.NoPermission -> "等待授權"
        ShizukuStatus.PermissionDenied -> "授權被拒絕"
        ShizukuStatus.Unsupported -> "Shizuku 版本過舊"
        ShizukuStatus.Ready -> when (ui.shizukuUid) {
            0 -> "已連線（root）"
            2000 -> "已連線（shell）"
            else -> "已連線"
        }
    }
    StepCard(number = 1, title = "連接 Shizuku", state = state, subtitle = subtitle, initiallyExpanded = !ui.ready) {
        when (ui.shizuku) {
            ShizukuStatus.Checking -> Text("正在檢查 Shizuku 狀態…")
            ShizukuStatus.NotInstalled -> {
                Text("本 App 需要 Shizuku（免 Root、免電腦）。請先安裝，再照「配對教學」設定。")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { context.openUrl(Links.SHIZUKU_PLAY) }) { Text("Google Play 安裝") }
                    OutlinedButton(onClick = onPairingGuide) { Text("配對教學") }
                }
            }
            ShizukuStatus.NotRunning -> {
                Text("Shizuku 已安裝，但還沒啟動。第一次使用請先配對；之後每次重新開機都要再按一次「啟動」。")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        if (!context.launchApp(ShizukuManager.SHIZUKU_PACKAGE)) context.openUrl(Links.SHIZUKU_DOWNLOAD)
                    }) { Text("開啟 Shizuku") }
                    OutlinedButton(onClick = onPairingGuide) { Text("配對教學") }
                }
                TextButton(onClick = vm::refreshShizuku) { Text("我已啟動，重新檢查") }
            }
            ShizukuStatus.NoPermission -> {
                Text("Shizuku 正在執行，請允許本 App 使用。")
                Button(onClick = vm::requestShizukuPermission) { Text("授權 Shizuku") }
            }
            ShizukuStatus.PermissionDenied -> {
                Text("你先前拒絕了授權。請開啟 Shizuku →「已授權的應用程式」，手動允許「Backup Calling 啟用器」。")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { context.launchApp(ShizukuManager.SHIZUKU_PACKAGE) }) { Text("開啟 Shizuku") }
                    OutlinedButton(onClick = vm::refreshShizuku) { Text("重新檢查") }
                }
            }
            ShizukuStatus.Unsupported -> {
                Text("Shizuku 版本過舊（需要 v11 以上），請更新。")
                Button(onClick = { context.openUrl(Links.SHIZUKU_PLAY) }) { Text("更新 Shizuku") }
            }
            ShizukuStatus.Ready -> StatusRow("Shizuku", subtitle, Level.Ok)
        }
    }
}

// ============================================================ 步驟 2：裝置檢查

@Composable
private fun DeviceStep(ui: UiState, vm: MainViewModel) {
    val d = ui.device
    val state = when {
        !ui.ready -> StepState.Locked
        d != null && d.hasSamsungIms -> StepState.Done
        else -> StepState.Active
    }
    val subtitle = when {
        !ui.ready -> "完成步驟 1 後自動檢查"
        d == null -> ui.deviceError ?: "讀取中…"
        !d.hasSamsungIms -> "找不到三星 IMS / ePDG 服務"
        else -> "${d.model} · " + (d.oneUi?.let { "One UI $it" } ?: "Android ${d.androidVersion}")
    }
    StepCard(number = 2, title = "檢查裝置", state = state, subtitle = subtitle, initiallyExpanded = true) {
        if (!ui.ready) {
            Text("需要先連接 Shizuku。", color = MaterialTheme.colorScheme.outline)
            return@StepCard
        }
        if (d == null) {
            if (ui.deviceError != null) {
                NoticeBox(Level.Error, "讀取失敗", ui.deviceError)
            }
            OutlinedButton(onClick = vm::refreshDevice, enabled = ui.busy == null) { Text("重新檢查") }
            return@StepCard
        }

        if (!d.hasSamsungIms) {
            NoticeBox(Level.Error, "找不到三星 IMS / ePDG 服務", "這台裝置沒有 com.sec.imsservice 或 com.sec.epdg，無法使用。")
        }
        if (d.sims.isEmpty()) {
            StatusRow("SIM 卡", "未偵測到 SIM 卡", Level.Warn)
        } else {
            d.sims.forEach { sim ->
                val unsupported = sim.carrier?.takeIf { it.support == Support.Unsupported }
                StatusRow(
                    "SIM ${sim.slot}", sim.displayName,
                    when {
                        unsupported != null -> Level.Error
                        sim.carrier != null -> Level.Ok
                        else -> Level.Info
                    },
                    unsupported?.summary
                )
            }
            if (d.taiwanSims.isEmpty()) StatusRow("台灣門號", "未偵測到", Level.Warn)
        }
        if (d.simStates.isNotEmpty()) {
            StatusRow(
                "雙卡狀態",
                (1..2).joinToString(" · ") { slot -> "SIM $slot ${DeviceInfo.simStateLabel(d.simStateOf(slot))}" },
                if (d.dualSimReady == true) Level.Ok else Level.Info
            )
        }
        StatusRow(
            "Sideloading 開關",
            "system = ${d.sideloadSystem} · secure = ${d.sideloadSecure}",
            when {
                d.sideloadBoth -> Level.Ok
                d.sideloadEnabled -> Level.Warn
                else -> Level.Info
            },
            if (d.sideloadEnabled && !d.sideloadBoth) "「重新載入設定檔」會兩邊都寫入" else null
        )
        val existing = d.existingConfig
        StatusRow(
            "設定檔",
            when {
                existing != null -> "${existing.primaryMno} · Cross-SIM ${existing.entries.first().crossSim ?: "未設定"}"
                d.jsonExists -> "格式錯誤"
                else -> "尚未建立"
            },
            when {
                existing != null -> Level.Ok
                d.jsonExists -> Level.Warn
                else -> Level.Info
            }
        )
        val waitingSim = d.configuredOnDevice && d.crossSimSlots.isEmpty() && d.dualSimReady == false
        val crossInactive = d.configuredOnDevice && d.crossSimSlots.isEmpty() && !waitingSim
        StatusRow(
            "Cross-SIM 狀態",
            when {
                d.crossSimMask == null -> "未設定"
                d.crossSimSlots.isEmpty() -> "未開啟"
                else -> "SIM ${d.crossSimSlots.joinToString("、")} 已開啟"
            },
            when {
                d.crossSimSlots.isNotEmpty() -> Level.Ok
                crossInactive -> Level.Warn
                else -> Level.Info
            },
            when {
                waitingSim -> "兩張卡都啟用後才會開啟"
                crossInactive -> "可以在步驟 4 按「立即生效」"
                else -> null
            }
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = vm::backup, enabled = ui.busy == null) { Text("備份原始設定") }
            OutlinedButton(onClick = vm::refreshDevice, enabled = ui.busy == null) { Text("重新檢查") }
        }
        if (ui.backupSteps.isNotEmpty()) StepLines(ui.backupSteps)
    }
}

// ============================================================ 步驟 3：設定檔

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileStep(ui: UiState, vm: MainViewModel, onImport: () -> Unit) {
    val parsed = ui.currentParsed
    val valid = parsed?.isSuccess == true
    val state = when {
        !ui.ready -> StepState.Locked
        valid && !ui.selectedMnoMissing -> StepState.Done
        else -> StepState.Active
    }
    val subtitle = parsed?.getOrNull()?.let { p ->
        "${p.primaryMno} · Cross-SIM ${p.entries.first().crossSim ?: "未設定"}"
    } ?: "請選擇設定檔"

    val d = ui.device
    StepCard(number = 3, title = "選擇設定檔", state = state, subtitle = subtitle, initiallyExpanded = true) {
        // 插入的台灣門號不支援時（例如台灣之星），先說明原因。
        if (d != null && d.suggestedCarrier == null) {
            d.taiwanSims.mapNotNull { it.carrier }.distinct().forEach { c ->
                NoticeBox(if (c.support == Support.Unsupported) Level.Error else Level.Warn, "你的 ${c.name} 門號：${c.summary}")
            }
        }

        Text("電信商（台灣門號）", style = MaterialTheme.typography.labelMedium)
        ProfileKey.carrierPresets.forEach { key ->
            val c = key.carrier!!
            ProfileOption(
                selected = ui.profileKey == key,
                title = "${c.name} ${c.mno}",
                tag = if (c.support == Support.Verified) "開發者實測" else "未實測",
                tagLevel = if (c.support == Support.Verified) Level.Ok else Level.Warn,
                description = c.summary,
                simTag = d?.simFor(c.mno)?.let { "你的 SIM ${it.slot}" },
                onClick = { vm.selectProfile(key) }
            )
        }
        ProfileOption(
            selected = ui.profileKey == ProfileKey.Custom,
            title = "自訂 mnoname（進階）",
            tag = "未驗證",
            tagLevel = Level.Warn,
            description = "從手機的 epdg_apns_conf.xml 選擇其他電信商代號。",
            onClick = { vm.selectProfile(ProfileKey.Custom) }
        )
        if (ui.profileKey == ProfileKey.Custom) {
            Column(Modifier.padding(start = 48.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MnoField(ui, vm)
            }
        }
        ProfileOption(
            selected = ui.profileKey == ProfileKey.Imported,
            title = "從檔案載入 JSON",
            tag = null,
            tagLevel = Level.Info,
            description = ui.importedName?.let { "目前：$it" } ?: "選擇別人分享的 imsupdate_sideloading.json",
            onClick = { if (ui.importedJson == null) onImport() else vm.selectProfile(ProfileKey.Imported) }
        )
        if (ui.profileKey == ProfileKey.Imported) {
            OutlinedButton(onClick = onImport, modifier = Modifier.padding(start = 48.dp)) {
                Text(if (ui.importedJson == null) "選擇檔案…" else "換一個檔案…")
            }
        }

        if (ui.profileKey != ProfileKey.Imported) {
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Cross-SIM（Backup Calling）", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (ui.crossSimOn) "開啟：cross_sim_enable = on"
                        else "關閉：cross_sim_enable = off（尚未完整驗證）",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ui.crossSimOn) MaterialTheme.colorScheme.onSurfaceVariant else warningColor
                    )
                }
                Switch(checked = ui.crossSimOn, onCheckedChange = vm::setCrossSim)
            }
        }

        if (ui.selectedMnoMissing) {
            NoticeBox(
                Level.Error, "手機上沒有這家電信的 SIM",
                "ePDG 只會套用到目前 SIM 對應的電信商。請選擇和你插入的台灣門號相同的電信商。"
            )
        }

        HorizontalDivider()
        Text("設定檔內容", style = MaterialTheme.typography.labelMedium)
        val json = ui.currentJson
        if (json != null) CodeBlock(json)
        when {
            parsed == null && ui.profileKey == ProfileKey.Custom ->
                NoticeBox(Level.Error, "mnoname 格式不正確", "只能使用英文、數字、底線或連字號，例如 CHT_TW。")
            parsed == null -> Text("尚未選擇檔案。", color = MaterialTheme.colorScheme.outline)
            parsed.isFailure -> NoticeBox(Level.Error, "設定檔格式錯誤", parsed.exceptionOrNull()?.message)
            ui.profileKey == ProfileKey.Custom || ui.profileKey == ProfileKey.Imported -> {
                val p = parsed.getOrThrow()
                if (p.warnings.isNotEmpty()) {
                    NoticeBox(Level.Warn, "請注意") { p.warnings.forEach { Bullet(it) } }
                }
            }
        }
    }
}

@Composable
private fun ProfileOption(
    selected: Boolean,
    title: String,
    tag: String?,
    tagLevel: Level,
    description: String,
    simTag: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f, fill = false))
                if (tag != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(tag, style = MaterialTheme.typography.labelSmall, color = levelColor(tagLevel))
                }
            }
            if (simTag != null) {
                Text(simTag, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MnoField(ui: UiState, vm: MainViewModel) {
    var expanded by remember { mutableStateOf(false) }
    val suggestions = remember(ui.mnoNames, ui.customMno) {
        val q = ui.customMno.trim()
        ui.mnoNames.filter { q.isEmpty() || it.contains(q, ignoreCase = true) }.take(60)
    }
    ExposedDropdownMenuBox(expanded = expanded && suggestions.isNotEmpty(), onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = ui.customMno,
            onValueChange = { vm.setCustomMno(it); expanded = true },
            label = { Text("mnoname") },
            singleLine = true,
            isError = !SideloadConfig.isValidMnoName(ui.customMno),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            trailingIcon = {
                if (ui.mnoNames.isNotEmpty()) ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded && suggestions.isNotEmpty(), onDismissRequest = { expanded = false }) {
            suggestions.forEach { name ->
                DropdownMenuItem(
                    text = { Text(name, fontFamily = FontFamily.Monospace) },
                    onClick = { vm.setCustomMno(name); expanded = false }
                )
            }
        }
    }
    if (ui.mnoNames.isEmpty()) {
        TextButton(onClick = vm::loadMnoNames, enabled = ui.ready && ui.busy == null) {
            Text("從手機的 epdg_apns_conf.xml 讀取電信商清單")
        }
    }
}

// ============================================================ 步驟 4：套用

@Composable
private fun ApplyStep(ui: UiState, onApply: () -> Unit, onActivate: () -> Unit, onReboot: () -> Unit) {
    val d = ui.device
    val parsedOk = ui.currentParsed?.isSuccess == true
    val canApply = ui.ready && d != null && d.hasSamsungIms && parsedOk && ui.busy == null
    // 手機上已經有設定（可能是先前用 adb 設定，或清除過 App 資料）。
    val existing = d?.existingConfig?.takeIf { d.configuredOnDevice }
    val configured = ui.applied != null || existing != null
    val state = when {
        !ui.ready || d == null -> StepState.Locked
        ui.otaSinceApply -> StepState.Active
        configured && d.sideloadEnabled -> StepState.Done
        else -> StepState.Active
    }
    val subtitle = when {
        ui.otaSinceApply -> "系統已更新，需要重新套用"
        ui.applied == null && existing != null ->
            "手機上已有設定：${existing.primaryMno} · Cross-SIM ${existing.entries.first().crossSim ?: "未設定"}"
        ui.applied != null -> "已套用（${formatTime(ui.applied.time)}）"
        else -> "不用重新開機"
    }
    StepCard(number = 4, title = "載入並啟用", state = state, subtitle = subtitle, initiallyExpanded = true) {
        if (ui.otaSinceApply) {
            NoticeBox(Level.Warn, "系統已更新，請重新套用", "系統更新後 ePDG 會依原廠設定重建，按「重新載入設定檔」即可恢復。")
        } else if (ui.applied == null && existing != null && !ui.deviceConfigMatchesSelection) {
            NoticeBox(
                Level.Warn, "手機上已有不同的設定檔",
                "目前是 ${existing.primaryMno}（Cross-SIM ${existing.entries.first().crossSim ?: "未設定"}），按下方按鈕會改成步驟 3 選擇的內容。"
            )
        }
        Button(onClick = onApply, enabled = canApply, modifier = Modifier.fillMaxWidth()) {
            Text(if (configured) "重新載入設定檔" else "載入設定檔並啟用")
        }
        if (configured) {
            OutlinedButton(
                onClick = onActivate,
                enabled = ui.ready && ui.busy == null && d?.hasSamsungIms == true,
                modifier = Modifier.fillMaxWidth()
            ) { Text("立即生效（不改設定檔）") }
        }
        if (ui.applySteps.isNotEmpty()) StepLines(ui.applySteps)
        if (ui.activateSteps.isNotEmpty()) StepLines(ui.activateSteps)

        // 套用結果：以 cross_sim_menu_enable 判斷。
        val expectOn = ui.expectCrossSimOn
        val active = ui.crossSimActive
        val word = if (expectOn) "開啟" else "關閉"
        when {
            !configured -> Unit
            active == expectOn -> NoticeBox(Level.Ok, "Cross-SIM 已$word") {
                if (expectOn) SimManagerHint()
            }
            expectOn && d?.dualSimReady == false -> NoticeBox(
                Level.Info, "設定已載入，等第二張卡啟用",
                "目前 ${d.simNotReadyLabel}。到「SIM 卡管理員」啟用第二張卡後會自動開啟，不用再按任何按鈕。"
            )
            ui.activateSteps.isNotEmpty() || active != null -> NoticeBox(
                Level.Warn, "ePDG 還沒有$word Cross-SIM",
                "按「立即生效」再試一次，或開關一次飛航模式；還是不行再重新開機。"
            ) {
                OutlinedButton(onClick = onReboot, enabled = ui.ready && ui.busy == null) { Text("重新開機") }
            }
        }
    }
}

@Composable
private fun SimManagerHint() {
    Text(
        "到「設定 > 連接 > SIM 卡管理員」開啟「數據切換與備份通話」。",
        style = MaterialTheme.typography.bodyMedium
    )
}

// ============================================================ 步驟 5：驗證

@Composable
private fun VerifyStep(ui: UiState, vm: MainViewModel, onExport: () -> Unit) {
    val v = ui.verification
    val canCheckNow = ui.applied != null || ui.configuredOnDevice
    val state = when {
        v?.overall == Overall.Success || v?.overall == Overall.Waiting -> StepState.Done
        canCheckNow -> StepState.Active
        else -> StepState.Locked
    }
    val subtitle = when {
        v != null -> when (v.overall) {
            Overall.Success -> "Cross-SIM 已${if (v.expectCrossSimOn) "開啟" else "關閉"}"
            Overall.Waiting -> "設定已載入，等第二張卡啟用"
            Overall.Partial -> "部分項目找不到"
            Overall.Failed -> "未生效"
            Overall.NoLogs -> "找不到相關紀錄"
        }
        canCheckNow -> "可以檢查目前狀態"
        else -> "套用後檢查 Cross-SIM 狀態"
    }
    StepCard(number = 5, title = "確認是否生效", state = state, subtitle = subtitle, initiallyExpanded = ui.applied != null || v != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = vm::verify, enabled = ui.ready && ui.busy == null) { Text("檢查結果") }
            OutlinedButton(onClick = onExport, enabled = ui.ready && ui.busy == null) { Text("匯出完整 log") }
        }
        ui.exportStep?.let { StepLines(listOf(it)) }

        if (v != null) {
            val word = if (v.expectCrossSimOn) "開啟" else "關閉"
            when (v.overall) {
                Overall.Success -> NoticeBox(Level.Ok, "成功！${v.expectedMno ?: "設定檔"} 的 Cross-SIM 已$word") {
                    if (v.expectCrossSimOn) SimManagerHint()
                }
                Overall.Waiting -> Unit // 標題已顯示；原因與做法在步驟 4
                Overall.Failed -> NoticeBox(Level.Error, "設定沒有生效", "請看下方標示 ✗ 的項目。")
                Overall.Partial -> NoticeBox(
                    Level.Warn, "部分項目找不到",
                    "log 可能已被覆蓋。在步驟 4 按「立即生效」後馬上檢查。"
                )
                Overall.NoLogs -> NoticeBox(
                    Level.Warn, "找不到相關紀錄",
                    "在步驟 4 按「立即生效」後馬上檢查，不用重新開機。"
                )
            }
            v.markers.forEach { m ->
                val level = when (m.state) {
                    CheckState.Pass -> Level.Ok
                    CheckState.Fail -> Level.Error
                    CheckState.Unknown -> Level.Info
                }
                StatusRow(m.title, m.description, level, m.hint)
                m.evidence?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 30.dp)
                    )
                }
            }
            if (v.matchedLines.isNotEmpty()) {
                var showAll by rememberSaveable { mutableStateOf(false) }
                TextButton(onClick = { showAll = !showAll }) {
                    Text(if (showAll) "隱藏相關 log" else "顯示相關 log（${v.matchedLines.size} 行）")
                }
                if (showAll) CodeBlock(v.matchedLines.joinToString("\n"))
            }
        }
    }
}

// ============================================================ 選用：Carrier Config

@Composable
private fun CarrierConfigStep(ui: UiState, vm: MainViewModel) {
    val context = LocalContext.current
    val installed = remember { context.isAppInstalled(PIXEL_IMS_PACKAGE) }
    StepCard(
        number = null, title = "選用：Carrier Config（Pixel IMS）", state = StepState.Optional,
        subtitle = "非必要：開發者另外搭配的輔助設定", initiallyExpanded = false
    ) {
        Text(
            "開發者另外用 Pixel IMS 替中華電信 SIM 開啟 VoLTE、VoWiFi 等設定。只用 Pixel IMS 在三星上無效，關鍵還是上面的設定檔。",
            style = MaterialTheme.typography.bodyMedium
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (installed) {
                FilledTonalButton(onClick = { context.launchApp(PIXEL_IMS_PACKAGE) }) { Text("開啟 Pixel IMS") }
            } else {
                FilledTonalButton(onClick = { context.openUrl(Links.PIXEL_IMS) }) { Text("下載 Pixel IMS") }
            }
            OutlinedButton(onClick = vm::readCarrierConfig, enabled = ui.ready && ui.busy == null) { Text("檢查目前值") }
        }
        ui.carrierConfig?.let { lines ->
            if (lines.isEmpty()) Text("找不到相關的 Carrier Config 欄位。", color = MaterialTheme.colorScheme.outline)
            else CodeBlock(lines.joinToString("\n"))
        }
    }
}

// ============================================================ 還原

@Composable
private fun RollbackStep(ui: UiState, onRollback: () -> Unit, onReboot: () -> Unit) {
    StepCard(
        number = null, title = "還原", state = StepState.Optional,
        subtitle = "關閉 sideloading 並讓 ePDG 回到原廠設定", initiallyExpanded = false
    ) {
        Text("關閉 sideloading、刪除設定檔，並讓 ePDG 回到原廠設定。不用重新開機。", style = MaterialTheme.typography.bodyMedium)
        Button(
            onClick = onRollback,
            enabled = ui.ready && ui.busy == null,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError
            )
        ) { Text("還原") }
        if (ui.rollbackSteps.isNotEmpty()) {
            StepLines(ui.rollbackSteps)
            if (ui.rollbackSteps.any { it.ok == false }) {
                OutlinedButton(onClick = onReboot, enabled = ui.ready && ui.busy == null) { Text("重新開機") }
            }
        }
    }
}

// ============================================================ 執行紀錄

@Composable
private fun LogCard(ui: UiState, vm: MainViewModel) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    StepCard(
        number = null, title = "執行紀錄", state = StepState.Optional,
        subtitle = if (ui.logs.isEmpty()) "尚無紀錄" else "${ui.logs.size} 筆指令", initiallyExpanded = false
    ) {
        if (ui.logs.isEmpty()) {
            Text("執行過的指令與輸出會顯示在這裡。", color = MaterialTheme.colorScheme.outline)
            return@StepCard
        }
        Text("內容可能含有 SIM 卡資訊，分享前請先檢查。", style = MaterialTheme.typography.bodySmall, color = warningColor)
        val text = ui.logs.joinToString("\n\n") { r ->
            buildString {
                append("$ ").append(r.command).append("   [exit ").append(r.code).append(']')
                if (r.stdout.isNotBlank()) append('\n').append(r.stdout.trimEnd().take(3000))
                if (r.stderr.isNotBlank()) append("\n[stderr] ").append(r.stderr.trimEnd().take(1000))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Backup Calling log", text))) }
            }) { Text("複製") }
            TextButton(onClick = vm::clearLogs) { Text("清除") }
        }
        CodeBlock(text.takeLast(20_000))
    }
}

@Composable
private fun Footer() {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "依據 lokey0905 的實測紀錄與 pccr10001 的研究製作",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text("v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
    }
}

// ============================================================ 對話框

@Composable
private fun ApplyDialog(ui: UiState, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val d = ui.device
    val p = ui.currentParsed?.getOrNull()
    val mno = p?.primaryMno
    val carrier = TaiwanCarriers.byMno(mno)
    val sim = d?.simFor(mno)
    val issues = buildList {
        when {
            carrier == null -> add("$mno 不是已知的台灣電信商")
            carrier.support != Support.Verified -> add("${carrier.name}：${carrier.summary}")
        }
        if (d != null && d.sims.isNotEmpty() && sim == null) add("手機上沒有 $mno 的 SIM，ePDG 不會套用")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("確認載入設定檔") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("電信商：${p?.entries?.joinToString { e -> TaiwanCarriers.byMno(e.mnoName)?.let { "${it.name} ${e.mnoName}" } ?: e.mnoName } ?: "-"}")
                Text("Cross-SIM：${p?.entries?.firstOrNull()?.crossSim ?: "未設定"}")
                if (issues.isNotEmpty()) {
                    NoticeBox(Level.Warn, "請注意") {
                        issues.forEach { Bullet(it) }
                    }
                }
                Text(
                    "會重啟 ePDG 服務，Wi-Fi 通話會中斷幾秒。確定要繼續嗎？",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = { Button(onClick = onConfirm) { Text("載入") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (destructive) ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ) else ButtonDefaults.buttonColors()
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

private fun formatTime(ms: Long): String = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(ms))
