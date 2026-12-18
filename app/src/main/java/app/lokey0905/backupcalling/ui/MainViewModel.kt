package app.lokey0905.backupcalling.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.lokey0905.backupcalling.data.AppliedRecord
import app.lokey0905.backupcalling.data.BackupCallingTool
import app.lokey0905.backupcalling.data.DeviceInfo
import app.lokey0905.backupcalling.data.ParsedConfig
import app.lokey0905.backupcalling.data.Prefs
import app.lokey0905.backupcalling.data.Overall
import app.lokey0905.backupcalling.data.ProfileKey
import app.lokey0905.backupcalling.data.SideloadConfig
import app.lokey0905.backupcalling.data.StepLine
import app.lokey0905.backupcalling.data.Verification
import app.lokey0905.backupcalling.shizuku.ShellResult
import app.lokey0905.backupcalling.shizuku.ShizukuManager
import app.lokey0905.backupcalling.shizuku.ShizukuStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiState(
    val shizuku: ShizukuStatus = ShizukuStatus.Checking,
    val shizukuUid: Int? = null,
    val busy: String? = null,

    val device: DeviceInfo? = null,
    val deviceError: String? = null,
    val backupSteps: List<StepLine> = emptyList(),

    val profileKey: ProfileKey = ProfileKey.Cht,
    val customMno: String = "CHT_TW",
    val crossSimOn: Boolean = true,
    val importedJson: String? = null,
    val importedName: String? = null,
    val mnoNames: List<String> = emptyList(),

    val applySteps: List<StepLine> = emptyList(),
    /** 免重開機套用（觸發 sideloading、重啟 ePDG）的結果。 */
    val activateSteps: List<StepLine> = emptyList(),
    val applied: AppliedRecord? = null,

    val verification: Verification? = null,
    val exportStep: StepLine? = null,
    val carrierConfig: List<String>? = null,
    val rollbackSteps: List<StepLine> = emptyList(),

    val logs: List<ShellResult> = emptyList(),
    val message: String? = null
) {
    val ready: Boolean get() = shizuku == ShizukuStatus.Ready

    val currentJson: String?
        get() = when (profileKey) {
            // 中華電信沿用作者實測的原始內容（逐字相同）。
            ProfileKey.Cht -> if (crossSimOn) SideloadConfig.CHT_ON_JSON else SideloadConfig.CHT_OFF_JSON
            ProfileKey.Twm, ProfileKey.Fet -> SideloadConfig.buildCustom(profileKey.carrier!!.mno, crossSimOn)
            ProfileKey.Custom ->
                if (SideloadConfig.isValidMnoName(customMno)) SideloadConfig.buildCustom(customMno, crossSimOn) else null
            ProfileKey.Imported -> importedJson
        }

    val currentParsed: Result<ParsedConfig>?
        get() = currentJson?.let { SideloadConfig.parse(it) }

    /** 設定檔中的電信商在手機上沒有對應的 SIM（ePDG 不會套用）。 */
    val selectedMnoMissing: Boolean
        get() {
            val d = device ?: return false
            val entries = currentParsed?.getOrNull()?.entries ?: return false
            if (d.sims.isEmpty()) return false
            return entries.none { d.simFor(it.mnoName) != null }
        }

    /** 手機上已有設定（不論是否經過本 App 套用）。 */
    val configuredOnDevice: Boolean get() = device?.configuredOnDevice == true

    /** 手機上的設定檔與目前選擇的設定檔逐字相同。 */
    val deviceConfigMatchesSelection: Boolean
        get() {
            val existing = device?.takeIf { it.configuredOnDevice }?.jsonContent ?: return false
            val selected = currentJson ?: return false
            return SideloadConfig.normalize(existing) == SideloadConfig.normalize(selected)
        }

    /** 驗證時要比對的設定檔：手機上現有的 > 本 App 套用的 > 目前選擇的。 */
    val verifySourceJson: String?
        get() = device?.takeIf { it.configuredOnDevice }?.jsonContent
            ?: applied?.json
            ?: currentJson

    val verifyParsed: ParsedConfig?
        get() = verifySourceJson?.let { SideloadConfig.parse(it).getOrNull() }

    val expectCrossSimOn: Boolean get() = verifyParsed?.primaryCrossSimOn ?: true

    /** 依 cross_sim_menu_enable 判斷設定檔中的電信商是否已開啟 Cross-SIM（讀不到時為 null）。 */
    val crossSimActive: Boolean?
        get() = device?.crossSimActiveFor(verifyParsed?.primaryMno)

    /** 套用後系統已更新：ePDG 資料庫會依新韌體的 epdg_apns_conf.xml 重建，需要重新套用。 */
    val otaSinceApply: Boolean
        get() {
            val before = applied?.build ?: return false
            val now = device?.build?.takeIf { it.isNotBlank() } ?: return false
            return !before.equals(now, true)
        }
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = Prefs(app)
    private val tool = BackupCallingTool { log -> addLog(log) }

    private val _ui = MutableStateFlow(
        UiState(
            profileKey = prefs.profileKey,
            customMno = prefs.customMno,
            crossSimOn = prefs.crossSimOn,
            importedJson = prefs.importedJson,
            importedName = prefs.importedName,
            applied = prefs.applied
        )
    )
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private var autoRanForReady = false

    /** 第一次開啟 App 時自動顯示使用說明。 */
    val showGuideOnStart: Boolean get() = !prefs.guideSeen

    fun markGuideSeen() {
        prefs.guideSeen = true
    }

    init {
        viewModelScope.launch {
            ShizukuManager.status.collect { status ->
                _ui.update {
                    it.copy(
                        shizuku = status,
                        shizukuUid = if (status == ShizukuStatus.Ready) ShizukuManager.serverUid() else null
                    )
                }
                if (status == ShizukuStatus.Ready && !autoRanForReady) {
                    autoRanForReady = true
                    onFirstReady()
                }
            }
        }
    }

    private fun onFirstReady() {
        launchOp("讀取裝置資訊…") {
            loadDevice()
            val s = _ui.value
            // 已經設定過（不論是否經過本 App）：自動檢查目前狀態。只讀取，不會改變任何設定。
            if ((s.applied != null || s.configuredOnDevice) && s.verification == null) {
                runVerify()
            }
        }
    }

    // ------------------------------------------------------------ 共用

    private fun addLog(r: ShellResult) {
        _ui.update { it.copy(logs = (it.logs + r).takeLast(80)) }
    }

    fun clearLogs() = _ui.update { it.copy(logs = emptyList()) }

    fun consumeMessage() = _ui.update { it.copy(message = null) }

    private fun toast(msg: String) = _ui.update { it.copy(message = msg) }

    private fun launchOp(label: String, block: suspend () -> Unit) {
        if (_ui.value.busy != null) return
        viewModelScope.launch {
            _ui.update { it.copy(busy = label) }
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                toast("${label.trimEnd('…')}失敗：${t.message ?: t.javaClass.simpleName}")
            } finally {
                _ui.update { it.copy(busy = null) }
            }
        }
    }

    // ------------------------------------------------------------ Shizuku

    fun refreshShizuku() = ShizukuManager.refresh()

    fun requestShizukuPermission() = ShizukuManager.requestPermission()

    // ------------------------------------------------------------ 步驟 2：裝置

    private suspend fun loadDevice() {
        try {
            val info = tool.readDeviceInfo()
            _ui.update { it.copy(device = info, deviceError = null) }
            // 使用者沒有手動選過的話：手機上已有設定就沿用，否則依插入的 SIM 自動選擇電信商。
            if (!prefs.profileChosenByUser) {
                val existing = info.takeIf { it.configuredOnDevice }?.jsonContent?.let(SideloadConfig::presetFor)
                if (existing != null) {
                    val (key, on) = existing
                    prefs.profileKey = key
                    prefs.crossSimOn = on
                    _ui.update { it.copy(profileKey = key, crossSimOn = on) }
                } else {
                    info.suggestedCarrier?.let(ProfileKey::forCarrier)?.let { key ->
                        prefs.profileKey = key
                        _ui.update { it.copy(profileKey = key) }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            _ui.update { it.copy(deviceError = t.message ?: t.toString()) }
        }
    }

    fun refreshDevice() = launchOp("讀取裝置資訊…") { loadDevice() }

    fun backup() = launchOp("備份原始設定…") {
        val steps = tool.backup()
        _ui.update { it.copy(backupSteps = steps) }
        toast(if (steps.all { it.ok != false }) "已備份到 下載/BackupCalling" else "部分備份失敗，請查看細節")
    }

    // ------------------------------------------------------------ 步驟 3：設定檔

    fun selectProfile(key: ProfileKey) {
        prefs.profileKey = key
        prefs.profileChosenByUser = true
        _ui.update { it.copy(profileKey = key) }
    }

    fun setCustomMno(value: String) {
        prefs.customMno = value
        _ui.update { it.copy(customMno = value) }
    }

    fun setCrossSim(on: Boolean) {
        prefs.crossSimOn = on
        _ui.update { it.copy(crossSimOn = on) }
    }

    fun loadMnoNames() = launchOp("讀取電信商清單…") {
        val names = tool.listMnoNames()
        _ui.update { it.copy(mnoNames = names) }
        toast(if (names.isEmpty()) "讀不到 epdg_apns_conf.xml 的電信商清單" else "找到 ${names.size} 個電信商代號")
    }

    fun importFromUri(uri: Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            try {
                val (name, text) = withContext(Dispatchers.IO) {
                    val displayName = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                    val bytes = ctx.contentResolver.openInputStream(uri)?.use { input ->
                        val buf = ByteArray(SideloadConfig.MAX_SIZE_BYTES + 1)
                        var total = 0
                        while (total < buf.size) {
                            val n = input.read(buf, total, buf.size - total)
                            if (n < 0) break
                            total += n
                        }
                        require(total <= SideloadConfig.MAX_SIZE_BYTES) { "檔案太大（上限 64 KB）" }
                        buf.copyOf(total)
                    } ?: error("無法開啟檔案")
                    (displayName ?: "imported.json") to SideloadConfig.normalize(String(bytes, Charsets.UTF_8))
                }
                prefs.importedJson = text
                prefs.importedName = name
                prefs.profileKey = ProfileKey.Imported
                _ui.update { it.copy(importedJson = text, importedName = name, profileKey = ProfileKey.Imported) }
                val parsed = SideloadConfig.parse(text)
                toast(if (parsed.isSuccess) "已載入 $name" else "已載入 $name，但格式有問題")
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                toast("載入檔案失敗：${t.message}")
            }
        }
    }

    // ------------------------------------------------------------ 步驟 4：套用

    fun apply() {
        val json = _ui.value.currentJson ?: return toast("請先選擇有效的設定檔")
        val parsed = SideloadConfig.parse(json)
        if (parsed.isFailure) return toast("設定檔格式錯誤：${parsed.exceptionOrNull()?.message}")
        val expectOn = parsed.getOrNull()?.primaryCrossSimOn ?: true
        launchOp("載入設定檔…") {
            _ui.update { it.copy(applySteps = emptyList(), activateSteps = emptyList(), verification = null) }
            val steps = tool.apply(json)
            if (steps.any { it.ok == false }) {
                _ui.update { it.copy(applySteps = steps) }
                loadDevice()
                toast("套用失敗，請查看細節")
                return@launchOp
            }
            val record = AppliedRecord(
                SideloadConfig.normalize(json), System.currentTimeMillis(), _ui.value.device?.build?.takeIf { it.isNotBlank() }
            )
            prefs.applied = record
            _ui.update { it.copy(applySteps = steps, applied = record) }
            runActivate(expectOn)
        }
    }

    /** 不重寫設定檔，只重新觸發 sideloading 並重啟 ePDG（例如系統更新後、或 Cross-SIM 沒有開啟時）。 */
    fun activate() {
        val expectOn = _ui.value.expectCrossSimOn
        launchOp("重新觸發 sideloading…") { runActivate(expectOn) }
    }

    private suspend fun runActivate(expectOn: Boolean) {
        _ui.update { it.copy(busy = "重啟 ePDG 服務…", activateSteps = emptyList(), verification = null) }
        val steps = tool.activate()
        _ui.update { it.copy(activateSteps = steps, busy = "等待 ePDG 回報 Cross-SIM 狀態…") }
        // 第二張卡沒有就緒時 ePDG 不會開啟 Cross-SIM，不用等。
        if (expectOn && _ui.value.device?.dualSimReady == false) delay(2_000) else tool.waitCrossSimMenu(expectOn)
        loadDevice()
        _ui.update { it.copy(busy = "分析 log…") }
        runVerify()
        val s = _ui.value
        toast(
            when {
                steps.any { it.ok == false } -> "部分指令失敗，請查看細節；也可以改用重新開機"
                s.crossSimActive == expectOn -> if (expectOn) "Cross-SIM 已開啟" else "Cross-SIM 已關閉"
                s.verification?.overall == Overall.Waiting -> "設定已載入，第二張卡啟用後會自動開啟 Cross-SIM"
                else -> "ePDG 還沒有回報新的狀態，請查看步驟 5"
            }
        )
    }

    fun reboot() = launchOp("重新開機中…") {
        tool.reboot()
        // 成功的話程序會在這之前被系統結束；還活著代表重開機指令沒有生效。
        delay(5_000)
        toast("沒有自動重新開機的話，請手動重新開機")
    }

    // ------------------------------------------------------------ 步驟 5：驗證

    private suspend fun runVerify() {
        val s = _ui.value
        val parsed = s.verifyParsed
        val mno = parsed?.primaryMno
        val result = tool.verify(
            expectedMno = mno,
            expectCrossSimOn = parsed?.primaryCrossSimOn ?: true,
            expectedSlot = s.device?.simFor(mno)?.slot,
            simNotReady = s.device?.simNotReadyLabel
        )
        _ui.update { it.copy(verification = result) }
    }

    fun verify() = launchOp("分析開機 log…") { runVerify() }

    fun exportLog() = launchOp("匯出 log…") {
        val step = tool.exportFullLog()
        _ui.update { it.copy(exportStep = step) }
    }

    // ------------------------------------------------------------ 選用：Carrier Config

    fun readCarrierConfig() = launchOp("讀取 Carrier Config…") {
        val lines = tool.readCarrierConfig()
        _ui.update { it.copy(carrierConfig = lines) }
    }

    // ------------------------------------------------------------ 還原

    fun rollback() = launchOp("還原中…") {
        val steps = tool.rollback().toMutableList()
        // 前三項是開關與設定檔；後面重啟 ePDG 的指令失敗時，重新開機也能還原。
        val removed = steps.take(3).all { it.ok != false }
        _ui.update { it.copy(busy = "等待 ePDG 回報 Cross-SIM 狀態…") }
        val mask = tool.waitCrossSimMenu(expectOn = false)
        val cleared = mask == null || mask == 0
        steps += StepLine(
            cleared,
            "Cross-SIM 狀態：cross_sim_menu_enable = ${mask ?: "null"}",
            if (cleared) null else "沒有回到 0。原廠設定本來就開啟 Cross-SIM 的電信商會維持開啟；否則請重新開機。"
        )
        if (removed) prefs.applied = null
        _ui.update {
            it.copy(
                rollbackSteps = steps,
                applied = if (removed) null else it.applied,
                applySteps = emptyList(),
                activateSteps = emptyList(),
                verification = null
            )
        }
        loadDevice()
        toast(if (removed && cleared) "已還原" else if (removed) "已移除設定，Cross-SIM 狀態沒有回到 0" else "還原失敗，請查看細節")
    }
}
