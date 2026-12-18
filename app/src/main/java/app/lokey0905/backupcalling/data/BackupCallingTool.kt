package app.lokey0905.backupcalling.data

import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.delay
import app.lokey0905.backupcalling.shizuku.ShellResult
import app.lokey0905.backupcalling.shizuku.ShizukuManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 一個執行步驟的結果，ok = null 表示僅為資訊。 */
data class StepLine(val ok: Boolean?, val text: String, val detail: String? = null)

/**
 * 將教學中的 adb 指令改由 Shizuku（shell 身分）執行。
 *
 * 免重開機套用、同時寫入 system / secure、cross_sim_menu_enable 判斷與 RESET_SIDELOADING 還原，
 * 參考 pccr10001/samsung-cross-sim-enabler 的研究。
 */
class BackupCallingTool(private val onLog: (ShellResult) -> Unit) {

    companion object {
        const val SIDELOAD_KEY = "ims_settings_sideloading_enabled"
        const val CROSS_SIM_MENU_KEY = "cross_sim_menu_enable"
        const val EPDG_XML = "/system/etc/epdg_apns_conf.xml"
        const val OUTPUT_DIR = "/sdcard/Download/BackupCalling"

        const val ACTION_START_SIDELOADING = "com.android.ims.START_SIDELOADING"
        const val ACTION_RESET_SIDELOADING = "com.android.ims.RESET_SIDELOADING"
        const val ACTION_EPDG_RETRY = "com.sec.epdg.EPDG_RETRY_INITIALIZATION"
        const val EPDG_PACKAGE = "com.sec.epdg"
        const val EPDG_SERVICE = "com.sec.epdg/.EpdgService"

        /**
         * 立即生效時在背景擷取的 ePDG log。重啟 ePDG 會產生大量 log，
         * 緩衝區小（例如 64 KB）時幾秒內就會被覆蓋，所以邊執行邊存下相關的行。
         */
        const val CAPTURE_LOG = "/data/local/tmp/backupcalling_epdg.log"
        // logcat -e 使用區分大小寫的 ECMAScript regex，[Ss]ide[Ll]oading 涵蓋 sideloadingEnabled、Sideloading case、SideLoading Update。
        private const val CAPTURE_REGEX =
            "[Ss]ide[Ll]oading|updateEpdgsettings|setCrossSimSupport|isCrossSimEnable|updateCrossSimMenu|isCrossSimRequirementsMet|CROSS SIM"

        /** 立即套用時依序執行的指令（顯示在畫面上）。 */
        val ACTIVATE_COMMANDS = listOf(
            "am broadcast -a $ACTION_START_SIDELOADING",
            "am force-stop $EPDG_PACKAGE",
            "am startservice -n $EPDG_SERVICE",
            "am broadcast -a $ACTION_EPDG_RETRY"
        )

        private val AM_ERROR = Regex("Error|Exception|Permission Denial|not allowed|Unable to", RegexOption.IGNORE_CASE)

        private val CARRIER_CONFIG_KEYS = listOf(
            "carrier_volte_available_bool",
            "carrier_wfc_ims_available_bool",
            "carrier_cross_sim_ims_available_bool",
            "enable_cross_sim_calling_on_opportunistic_data_bool"
        )
    }

    private suspend fun sh(command: String, timeoutMs: Long = 30_000): ShellResult =
        ShizukuManager.exec(command, timeoutMs).also(onLog)

    private fun timestamp(): String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    // ---------------------------------------------------------------- 裝置檢查

    suspend fun readDeviceInfo(): DeviceInfo {
        val queries = listOf(
            "model" to "getprop ro.product.model",
            "csc" to "getprop ro.csc.sales_code",
            "csc_boot" to "getprop ro.boot.sales_code",
            "build" to "getprop ro.build.version.incremental",
            "android" to "getprop ro.build.version.release",
            "oneui" to "getprop ro.build.version.oneui",
            "sim_numeric" to "getprop gsm.sim.operator.numeric",
            "sim_alpha" to "getprop gsm.sim.operator.alpha",
            "sim_state" to "getprop gsm.sim.state",
            "multisim" to "getprop persist.radio.multisim.config",
            "smf0" to "getprop sys.smf.mnoname0",
            "smf1" to "getprop sys.smf.mnoname1",
            "epdg_mno" to "getprop ril.epdg.currenMno",
            "sideload" to "settings get system $SIDELOAD_KEY",
            "sideload_secure" to "settings get secure $SIDELOAD_KEY",
            "cross_menu" to "settings get system $CROSS_SIM_MENU_KEY",
            "ims_pkg" to "pm path com.sec.imsservice",
            "epdg_pkg" to "pm path com.sec.epdg",
            "json_exists" to "[ -f ${SideloadConfig.TARGET_PATH} ] && echo 1 || echo 0",
            "logd_size" to "getprop persist.logd.size",
            "logd_main" to "logcat -g -b main"
        )
        val command = queries.joinToString("; ") { (key, cmd) ->
            "echo \"$key=\$($cmd 2>/dev/null | head -n 1)\""
        }
        val result = sh(command)
        if (result.stdout.isBlank()) {
            error("無法讀取裝置資訊：${result.stderr.ifBlank { "exit ${result.code}" }}")
        }
        val map = result.stdout.lines()
            .mapNotNull { line -> line.indexOf('=').takeIf { it > 0 }?.let { line.substring(0, it) to line.substring(it + 1).trim() } }
            .toMap()

        val jsonExists = map["json_exists"] == "1"
        val jsonContent = if (jsonExists) {
            sh("head -c ${SideloadConfig.MAX_SIZE_BYTES} ${SideloadConfig.TARGET_PATH}").stdout
        } else null

        val numerics = map["sim_numeric"].orEmpty().split(',')
        val alphas = map["sim_alpha"].orEmpty().split(',')
        val sims = numerics.indices.mapNotNull { i ->
            val numeric = numerics[i].trim()
            val alpha = alphas.getOrNull(i)?.trim().orEmpty()
            if (numeric.isEmpty() && alpha.isEmpty()) return@mapNotNull null
            // 三星系統指定的 mnoname；讀不到時依 MCCMNC 推得。
            val mno = SimInfo.parseSmf(map["smf$i"]) ?: TaiwanCarriers.byMccMnc(numeric)?.mno
            SimInfo(i + 1, numeric, alpha, mno)
        }

        return DeviceInfo(
            manufacturer = Build.MANUFACTURER,
            model = map["model"].orEmpty().ifBlank { Build.MODEL },
            csc = map["csc"].orEmpty().ifBlank { map["csc_boot"].orEmpty() },
            build = map["build"].orEmpty(),
            androidVersion = map["android"].orEmpty().ifBlank { Build.VERSION.RELEASE },
            oneUi = map["oneui"]?.let { DeviceInfo.formatOneUi(it) },
            oneUiCode = map["oneui"]?.trim()?.toIntOrNull()?.takeIf { it > 0 },
            sims = sims,
            epdgCurrentMno = map["epdg_mno"]?.takeIf { it.isNotBlank() },
            sideloadSystem = map["sideload"].orEmpty().ifBlank { "null" },
            sideloadSecure = map["sideload_secure"].orEmpty().ifBlank { "null" },
            crossSimMenu = map["cross_menu"].orEmpty().ifBlank { "null" },
            imsPresent = map["ims_pkg"].orEmpty().startsWith("package:"),
            epdgPresent = map["epdg_pkg"].orEmpty().startsWith("package:"),
            jsonExists = jsonExists,
            jsonContent = jsonContent,
            logBufferBytes = DeviceInfo.parseLogSize(map["logd_size"]) ?: DeviceInfo.parseLogSize(map["logd_main"]),
            simStates = map["sim_state"].orEmpty().takeIf { it.isNotBlank() }?.split(',')?.map { it.trim() }.orEmpty(),
            multiSimConfig = map["multisim"]?.takeIf { it.isNotBlank() }
        )
    }

    /** 從系統的 epdg_apns_conf.xml 取出所有 mnoname，供自訂設定檔選擇。 */
    suspend fun listMnoNames(): List<String> {
        val r = sh("grep -o 'mnoname=\"[^\"]*\"' $EPDG_XML | sort -u")
        return Regex("mnoname=\"([^\"]+)\"").findAll(r.stdout)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it })
            .toList()
    }

    // ---------------------------------------------------------------- 備份

    /** 對應教學的基準檢查：dumpsys carrier_config 與 epdg_apns_conf.xml。 */
    suspend fun backup(): List<StepLine> {
        val ts = timestamp()
        val dir = OUTPUT_DIR
        val carrier = "$dir/carrier_before_$ts.txt"
        val xml = "$dir/epdg_before_$ts.xml"
        val settings = "$dir/settings_before_$ts.txt"
        val steps = mutableListOf<StepLine>()

        val mk = sh("mkdir -p $dir")
        if (!mk.ok) {
            steps += StepLine(false, "無法建立資料夾 $dir", mk.stderr)
            return steps
        }
        val r1 = sh("dumpsys carrier_config > $carrier 2>&1; [ -s $carrier ] && echo OK", 60_000)
        steps += StepLine(r1.stdout.contains("OK"), "Carrier Config → ${carrier.removePrefix("/sdcard/")}", r1.stderr.ifBlank { null })
        val r2 = sh("cp $EPDG_XML $xml && echo OK")
        steps += StepLine(r2.stdout.contains("OK"), "epdg_apns_conf.xml → ${xml.removePrefix("/sdcard/")}", r2.stderr.ifBlank { null })
        val r3 = sh(
            "{ echo model=\$(getprop ro.product.model); echo csc=\$(getprop ro.csc.sales_code); " +
                "echo build=\$(getprop ro.build.version.incremental); " +
                "echo system.$SIDELOAD_KEY=\$(settings get system $SIDELOAD_KEY); " +
                "echo secure.$SIDELOAD_KEY=\$(settings get secure $SIDELOAD_KEY); " +
                "echo $CROSS_SIM_MENU_KEY=\$(settings get system $CROSS_SIM_MENU_KEY); } > $settings && echo OK"
        )
        steps += StepLine(r3.stdout.contains("OK"), "設定值 → ${settings.removePrefix("/sdcard/")}", r3.stderr.ifBlank { null })
        return steps
    }

    // ---------------------------------------------------------------- 套用

    suspend fun apply(json: String): List<StepLine> {
        val steps = mutableListOf<StepLine>()
        val content = SideloadConfig.normalize(json)
        val bytes = content.toByteArray(Charsets.UTF_8) // Kotlin 的 UTF-8 編碼不會加 BOM

        // 1. 寫入 /sdcard/imsupdate_sideloading.json（等同 adb push）
        val writeError = ShizukuManager.writeFile(SideloadConfig.TARGET_PATH, bytes)
        onLog(
            ShellResult(
                command = "write ${SideloadConfig.TARGET_PATH} (${bytes.size} bytes, UTF-8 無 BOM)",
                code = if (writeError == null) 0 else 1,
                stdout = content,
                stderr = writeError.orEmpty()
            )
        )
        if (writeError != null) {
            steps += StepLine(false, "寫入設定檔失敗", writeError)
            return steps
        }

        // 2. 讀回比對
        val readBack = sh("cat ${SideloadConfig.TARGET_PATH}")
        val same = readBack.ok && readBack.stdout == content
        steps += StepLine(
            same,
            if (same) "已寫入 ${SideloadConfig.TARGET_PATH}" else "設定檔讀回內容不一致",
            if (same) null else readBack.stderr.ifBlank { readBack.stdout }
        )
        if (!same) return steps

        // 3. 開啟 sideloading：早期 One UI 8.0 讀 system，8.5 / 9.0 與較新的 8.0 修補讀 secure，兩者都寫。
        for (namespace in listOf("system", "secure")) {
            val put = sh("settings put $namespace $SIDELOAD_KEY 1")
            val get = sh("settings get $namespace $SIDELOAD_KEY")
            val enabled = get.stdout.trim() == "1"
            steps += StepLine(
                enabled,
                if (enabled) "已設定 $namespace / $SIDELOAD_KEY = 1" else "設定 $namespace / $SIDELOAD_KEY 失敗",
                if (enabled) null else (put.stderr + "\n" + get.stderr + get.stdout).trim()
            )
        }
        return steps
    }

    // ---------------------------------------------------------------- 立即生效（免重開機）

    private suspend fun am(command: String, label: String): StepLine {
        val r = sh(command)
        val output = (r.stdout + "\n" + r.stderr).trim()
        val failed = !r.ok || AM_ERROR.containsMatchIn(output)
        return StepLine(!failed, label, if (failed) output.ifBlank { "exit ${r.code}" } else null)
    }

    /** 重新啟動 EpdgService，讓它從 epdg_apns_conf.xml 與 sideloading 設定重新初始化。 */
    private suspend fun restartEpdg(): List<StepLine> = listOf(
        am("am force-stop $EPDG_PACKAGE", "停止 ePDG 服務"),
        am("am startservice -n $EPDG_SERVICE", "啟動 ePDG 服務"),
        am("am broadcast -a $ACTION_EPDG_RETRY", "重新初始化 ePDG")
    )

    /** 在背景擷取相關 log（最多 [seconds] 秒），不會讓指令等待。 */
    private suspend fun startLogCapture(seconds: Int) {
        sh(
            "rm -f $CAPTURE_LOG; (timeout $seconds logcat -b all -v threadtime -T 1 -e '$CAPTURE_REGEX' " +
                "> $CAPTURE_LOG 2>/dev/null) </dev/null >/dev/null 2>&1 &"
        )
        delay(300)
    }

    /** 觸發 sideloading 並重啟 ePDG，不用重新開機。 */
    suspend fun activate(): List<StepLine> {
        startLogCapture(seconds = 60)
        val steps = mutableListOf<StepLine>()
        steps += am("am broadcast -a $ACTION_START_SIDELOADING", "觸發 sideloading（START_SIDELOADING）")
        steps += restartEpdg()
        // 雙卡有時不會立刻刷新：等 3 秒再送一次重新初始化。
        delay(3_000)
        sh("am broadcast -a $ACTION_EPDG_RETRY")
        return steps
    }

    /**
     * 等待 ePDG 更新 cross_sim_menu_enable，最多約 12 秒。
     * @param expectOn true 時等到不為 0，false 時等到為 0。
     */
    suspend fun waitCrossSimMenu(expectOn: Boolean): Int? {
        val done = if (expectOn) "[ \"\$v\" != 0 ] && [ \"\$v\" != null ]" else "[ \"\$v\" = 0 ] || [ \"\$v\" = null ]"
        val r = sh(
            "i=0; while [ \$i -lt 12 ]; do v=\$(settings get system $CROSS_SIM_MENU_KEY); " +
                "if $done; then break; fi; sleep 1; i=\$((i+1)); done; echo \$v",
            40_000
        )
        return r.stdout.trim().lines().lastOrNull()?.trim()?.toIntOrNull()
    }

    suspend fun readCrossSimMenu(): Int? =
        sh("settings get system $CROSS_SIM_MENU_KEY").stdout.trim().toIntOrNull()

    // ---------------------------------------------------------------- 驗證

    suspend fun verify(
        expectedMno: String?,
        expectCrossSimOn: Boolean,
        expectedSlot: Int?,
        simNotReady: String?
    ): Verification {
        val mask = readCrossSimMenu()
        // 目前緩衝區中的 log，加上立即生效時擷取的 log（只取這次開機之後的檔案）。
        val cmd = "(logcat -b all -d -v threadtime 2>/dev/null || logcat -d -v threadtime) " +
            "| grep -iE '${VerificationParser.GREP_PATTERN}' | tail -n 400; " +
            "if [ -f $CAPTURE_LOG ] && [ \$((\$(date +%s) - \$(stat -c %Y $CAPTURE_LOG))) -lt \$(cut -d. -f1 /proc/uptime) ]; " +
            "then tail -n 400 $CAPTURE_LOG; fi"
        val r = sh(cmd, 90_000)
        val uptimeMin = SystemClock.elapsedRealtime() / 60_000
        // 去除兩邊重複的行，再依時間戳（MM-DD HH:MM:SS.mmm）穩定排序：同一毫秒的行維持原本順序。
        val merged = r.stdout.lines().filter { it.isNotBlank() }.distinct().sortedBy { it.take(18) }
        return VerificationParser.parse(merged.joinToString("\n"), expectedMno, expectCrossSimOn, uptimeMin, mask, expectedSlot, simNotReady)
    }

    /** 匯出完整 log（含個資，分享前務必遮蔽 IMSI / ICCID / 電話號碼）。 */
    suspend fun exportFullLog(): StepLine {
        val file = "$OUTPUT_DIR/crosssim_log_${timestamp()}.log"
        val r = sh(
            "mkdir -p $OUTPUT_DIR; (logcat -b all -d -v threadtime > $file 2>/dev/null || " +
                "logcat -d -v threadtime > $file); [ -s $file ] && echo OK",
            120_000
        )
        val ok = r.stdout.contains("OK")
        return StepLine(ok, if (ok) "已匯出：${file.removePrefix("/sdcard/")}" else "匯出失敗", r.stderr.ifBlank { null })
    }

    suspend fun readCarrierConfig(): List<String> {
        val pattern = CARRIER_CONFIG_KEYS.joinToString("|")
        val r = sh("dumpsys carrier_config | grep -E '$pattern' | head -n 120", 60_000)
        return r.stdout.lines().map { it.trim() }.filter { it.isNotEmpty() }
    }

    // ---------------------------------------------------------------- 還原 / 重開機

    /**
     * 關閉 sideloading、刪除設定檔，並送出 RESET_SIDELOADING 讓 ePDG 清掉覆寫的資料列，
     * 再重啟 ePDG 從原廠 epdg_apns_conf.xml 重新初始化。
     * RESET_SIDELOADING 必須在 force-stop 之前送出（EpdgService 依記憶體中的狀態清除）。
     */
    suspend fun rollback(): List<StepLine> {
        val steps = mutableListOf<StepLine>()
        for (namespace in listOf("system", "secure")) {
            sh("settings put $namespace $SIDELOAD_KEY 0")
            val get = sh("settings get $namespace $SIDELOAD_KEY").stdout.trim()
            val off = get == "0" || get == "null" || get.isEmpty()
            steps += StepLine(off, if (off) "已關閉 $namespace / $SIDELOAD_KEY" else "關閉 $namespace / $SIDELOAD_KEY 失敗（目前值：$get）")
        }

        sh("rm -f ${SideloadConfig.TARGET_PATH} $CAPTURE_LOG")
        val exists = sh("[ -f ${SideloadConfig.TARGET_PATH} ] && echo 1 || echo 0").stdout.trim() == "1"
        steps += StepLine(!exists, if (!exists) "已刪除 ${SideloadConfig.TARGET_PATH}" else "刪除設定檔失敗")

        steps += am("am broadcast -a $ACTION_RESET_SIDELOADING", "清除覆寫設定（RESET_SIDELOADING）")
        steps += restartEpdg()
        return steps
    }

    suspend fun reboot() {
        onLog(ShellResult("svc power reboot || reboot", 0, "", ""))
        ShizukuManager.execFireAndForget("svc power reboot || reboot")
    }
}
