package app.lokey0905.backupcalling.data

enum class CheckState { Pass, Fail, Unknown }

data class MarkerResult(
    val title: String,
    val description: String,
    val state: CheckState,
    val evidence: String? = null,
    val hint: String? = null
)

enum class Overall {
    Success,
    /** 設定已載入，但 ePDG 要等兩個卡槽都啟用才會開啟 Cross-SIM。 */
    Waiting,
    Partial,
    Failed,
    NoLogs
}

data class Verification(
    val markers: List<MarkerResult>,
    val overall: Overall,
    val matchedLines: List<String>,
    val expectedMno: String?,
    val expectCrossSimOn: Boolean,
    val uptimeMinutes: Long,
    /** cross_sim_menu_enable 的值（讀不到時為 null）。 */
    val crossSimMask: Int?,
    /** 等待中的原因，例如「SIM 2 未啟用或未就緒（UNKNOWN）」。 */
    val waitingFor: String? = null,
    val time: Long = System.currentTimeMillis()
)

object VerificationParser {

    /**
     * 用來過濾 log 的關鍵字：lokey0905 教學中的標記，加上 pccr10001 列出的
     * 「[AutoUpdate] SideLoading Update」、「isCrossSimEnable」、「updateCrossSimMenu」。
     * grep 使用 -i，所以 SideLoading 也會涵蓋 sideloadingEnabled 與 Sideloading case。
     */
    const val GREP_PATTERN =
        "SideLoading|updateEpdgsettings|setCrossSimSupport|isCrossSimEnable|updateCrossSimMenu|isCrossSimRequirementsMet|CROSS SIM"

    private val SIDELOAD_ON = Regex("sideloadingEnabled\\s*[=:]\\s*1", RegexOption.IGNORE_CASE)
    private val SIDELOAD_OFF = Regex("sideloadingEnabled\\s*[=:]\\s*0", RegexOption.IGNORE_CASE)
    private val SIDELOAD_READ = Regex("Sideloading case|SideLoading Update", RegexOption.IGNORE_CASE)
    // 同時涵蓋「crossSimEnable=true」與 EpdgSettings{... isCrossSimEnable=true ...}
    private val CROSS_TRUE = Regex("crossSimEnable\\s*[=:]\\s*true", RegexOption.IGNORE_CASE)
    private val CROSS_FALSE = Regex("crossSimEnable\\s*[=:]\\s*false", RegexOption.IGNORE_CASE)

    private fun String.clip(max: Int = 400) = if (length > max) take(max) + "…" else this

    /** waitsForSim：只是等第二張卡，原因與做法由步驟 4 說明，所以沒有 hint。 */
    private class BlockReason(val key: String, val label: String, val waitsForSim: Boolean, val hint: String? = null)

    /** CrossSimCallingManager.setCrossSimSupport 不開啟 Cross-SIM 時的原因。 */
    private val BLOCK_REASONS = listOf(
        BlockReason(
            "DUAL SIM IS NOT ACTIVATED", "手機不是雙卡模式", true
        ),
        BlockReason(
            "SIM NOT READY", "有卡槽的 SIM 沒有就緒", true
        ),
        BlockReason(
            "OPERATOR POLICY NOT MET", "電信商條件不符", false,
            "確認台灣門號已開啟 Wi-Fi 通話、VoLTE，第二張卡有行動數據；也可以開關一次飛航模式。"
        ),
        BlockReason(
            "OPERATOR ePDG SUPPORT NOT PRESENT", "設定檔沒有套用到這個電信商", false,
            "確認設定檔的 mnoname 與 SIM 相同，再到步驟 4 重新載入。"
        )
    )

    /** 依 cross_sim_menu_enable 判斷（不需要 log，重新開機後也會保留）。 */
    fun menuMarker(mask: Int?, slot: Int?, expectCrossSimOn: Boolean, waitingFor: String? = null): MarkerResult {
        val title = "Cross-SIM 狀態"
        if (mask == null) {
            return MarkerResult(
                title, "cross_sim_menu_enable 尚未設定", CheckState.Unknown,
                hint = "ePDG 還沒有回報 Cross-SIM 狀態。"
            )
        }
        val slots = (1..2).filter { mask and (1 shl (it - 1)) != 0 }
        val label = if (slots.isEmpty()) "$mask（未開啟）" else "$mask（SIM ${slots.joinToString("、")} 已開啟）"
        val active = if (slot != null) slot in slots else slots.isNotEmpty()
        val target = slot?.let { "SIM $it" } ?: "任一張卡"
        return when {
            expectCrossSimOn && active -> MarkerResult(title, "cross_sim_menu_enable = $label", CheckState.Pass)
            expectCrossSimOn && waitingFor != null -> MarkerResult(
                title, "cross_sim_menu_enable = $label", CheckState.Unknown
            )
            expectCrossSimOn -> MarkerResult(
                title, "cross_sim_menu_enable = $label", CheckState.Fail,
                hint = "ePDG 目前沒有替 $target 開啟 Cross-SIM。可以在步驟 4 按「立即生效」重新觸發，或開關一次飛航模式、重新開機。" +
                    "第二張卡沒有啟用或沒有行動數據時也可能是 0。"
            )
            !active -> MarkerResult(title, "cross_sim_menu_enable = $label", CheckState.Pass)
            else -> MarkerResult(
                title, "cross_sim_menu_enable = $label", CheckState.Fail,
                hint = "$target 仍開啟 Cross-SIM。可以到「還原」重新整理 ePDG，或重新開機。"
            )
        }
    }

    fun parse(
        rawLog: String,
        expectedMno: String?,
        expectCrossSimOn: Boolean,
        uptimeMinutes: Long,
        crossSimMask: Int? = null,
        expectedSlot: Int? = null,
        simNotReady: String? = null
    ): Verification {
        val lines = rawLog.lines().map { it.trimEnd() }.filter { it.isNotBlank() }

        // ePDG 最後一次 setCrossSimSupport 的結果（log 以 SIM0 / SIM1 標示卡槽）。
        val simTag = expectedSlot?.let { "SIM${it - 1} " }
        val supportLines = lines.filter { it.contains("setCrossSimSupport", true) && (simTag == null || it.contains(simTag)) }
        val lastSupport = supportLines.lastOrNull()
        val block = lastSupport?.let { line -> BLOCK_REASONS.firstOrNull { line.contains(it.key, true) } }

        val menuActive = crossSimMask?.let { m ->
            if (expectedSlot != null) m and (1 shl (expectedSlot - 1)) != 0 else m != 0
        } ?: false
        val waitingFor = when {
            !expectCrossSimOn || menuActive -> null
            simNotReady != null -> simNotReady
            block?.waitsForSim == true -> block.label
            else -> null
        }

        // 0. cross_sim_menu_enable（最可靠，不受 log 輪替影響）
        val m0 = menuMarker(crossSimMask, expectedSlot, expectCrossSimOn, waitingFor)

        // 1. sideloadingEnabled = 1
        val sideOn = lines.lastOrNull { SIDELOAD_ON.containsMatchIn(it) }
        val sideOff = lines.lastOrNull { SIDELOAD_OFF.containsMatchIn(it) }
        val m1 = when {
            sideOn != null -> MarkerResult(
                "Sideloading 已啟用", "ePDG 讀到 sideloadingEnabled = 1", CheckState.Pass, sideOn.clip()
            )
            sideOff != null -> MarkerResult(
                "Sideloading 已啟用", "ePDG 讀到 sideloadingEnabled = 0", CheckState.Fail, sideOff.clip(),
                "開關沒有生效。請回到步驟 4 重新載入（會同時寫入 system 與 secure）。"
            )
            else -> MarkerResult("Sideloading 已啟用", "找不到 sideloadingEnabled 的紀錄", CheckState.Unknown)
        }

        // 2. Sideloading case, update. / [AutoUpdate] SideLoading Update
        val case = lines.lastOrNull { SIDELOAD_READ.containsMatchIn(it) }
        val m2 = if (case != null) {
            MarkerResult("讀取到設定檔", "ePDG 讀取了 sideloading 設定檔", CheckState.Pass, case.clip())
        } else {
            MarkerResult(
                "讀取到設定檔", "找不到「Sideloading case」或「SideLoading Update」", CheckState.Unknown,
                hint = "確認 /sdcard/imsupdate_sideloading.json 存在且為 UTF-8 無 BOM。"
            )
        }

        // 3. updateEpdgsettings（兩種格式：selection = mnoname="CHT_TW" 或 mnoname = CHT_TW）
        val updates = lines.filter { it.contains("updateEpdgsettings", true) }
        val mnoLabel = expectedMno ?: "設定檔中的電信商"
        val updMatch = expectedMno?.let { mno -> updates.lastOrNull { it.contains(mno, true) } }
        val m3 = when {
            updMatch != null -> MarkerResult(
                "套用電信商設定", "updateEpdgsettings 選中 $mnoLabel", CheckState.Pass, updMatch.clip()
            )
            updates.isNotEmpty() && expectedMno != null -> MarkerResult(
                "套用電信商設定", "updateEpdgsettings 選中的不是 $mnoLabel", CheckState.Fail,
                updates.last().clip(),
                "目前使用的 SIM 可能不是此電信商，或 mnoname 不正確。"
            )
            updates.isNotEmpty() -> MarkerResult(
                "套用電信商設定", "有 updateEpdgsettings 紀錄", CheckState.Pass, updates.last().clip()
            )
            else -> MarkerResult("套用電信商設定", "找不到 updateEpdgsettings", CheckState.Unknown)
        }

        // 4. setCrossSimSupport, crossSimEnable=true 或 EpdgSettings{... isCrossSimEnable=true ...}
        //    EpdgSettings 會列出多家電信，只看提到目標電信商（或沒有標示 mnoname）的那幾行。
        val crossLines = lines.filter { it.contains("crossSimEnable", true) || it.contains("setCrossSimSupport", true) }
            .filter { line ->
                expectedMno == null || !line.contains("mnoname", true) || line.contains(expectedMno, true)
            }
        val crossTrue = crossLines.lastOrNull { CROSS_TRUE.containsMatchIn(it) }
        val crossFalse = crossLines.lastOrNull { CROSS_FALSE.containsMatchIn(it) }
        val expectLabel = if (expectCrossSimOn) "crossSimEnable=true" else "crossSimEnable=false"
        val m4 = if (expectCrossSimOn) {
            when {
                crossTrue != null -> MarkerResult("ePDG 紀錄", "出現 $expectLabel（電信商設定已開啟 Cross-SIM）", CheckState.Pass, crossTrue.clip())
                crossFalse != null -> MarkerResult(
                    "ePDG 紀錄", "只看到 crossSimEnable=false", CheckState.Fail, crossFalse.clip(),
                    "設定檔可能沒有被套用到目前的電信商。"
                )
                else -> MarkerResult("ePDG 紀錄", "找不到 crossSimEnable 的紀錄", CheckState.Unknown)
            }
        } else {
            when {
                crossTrue != null -> MarkerResult(
                    "ePDG 紀錄", "仍出現 crossSimEnable=true", CheckState.Fail, crossTrue.clip(),
                    "ePDG 資料庫可能保留了先前的設定。"
                )
                crossFalse != null -> MarkerResult("ePDG 紀錄", "出現 $expectLabel", CheckState.Pass, crossFalse.clip())
                else -> MarkerResult("ePDG 紀錄", "找不到 crossSimEnable 的紀錄", CheckState.Unknown)
            }
        }

        // 5. setCrossSimSupport 的檢查結果（只在有紀錄、而且預期開啟時顯示）
        val m5 = when {
            !expectCrossSimOn || lastSupport == null -> null
            block == null -> MarkerResult("Cross-SIM 條件", "ePDG 的雙卡與電信商檢查通過", CheckState.Pass, lastSupport.clip())
            block.waitsForSim -> MarkerResult(
                "Cross-SIM 條件", "${block.label}，等第二張卡", CheckState.Unknown, lastSupport.clip()
            )
            else -> MarkerResult("Cross-SIM 條件", block.label, CheckState.Fail, lastSupport.clip(), block.hint)
        }

        val markers = listOfNotNull(m0, m1, m2, m3, m4, m5)
        val logMarkers = listOfNotNull(m1, m2, m3, m4, m5)
        val overall = when {
            // cross_sim_menu_enable 是 ePDG 實際的狀態，以它為準；log 中的 crossSimEnable 次之。
            m0.state == CheckState.Pass -> Overall.Success
            waitingFor != null && listOf(m1, m2, m3, m4).none { it.state == CheckState.Fail } -> Overall.Waiting
            m0.state == CheckState.Unknown && m4.state == CheckState.Pass && block == null -> Overall.Success
            markers.any { it.state == CheckState.Fail } -> Overall.Failed
            logMarkers.all { it.state == CheckState.Unknown } -> Overall.NoLogs
            else -> Overall.Partial
        }
        return Verification(
            markers = markers,
            overall = overall,
            matchedLines = lines.takeLast(200).map { it.clip(600) },
            expectedMno = expectedMno,
            expectCrossSimOn = expectCrossSimOn,
            uptimeMinutes = uptimeMinutes,
            crossSimMask = crossSimMask,
            waitingFor = waitingFor
        )
    }
}
