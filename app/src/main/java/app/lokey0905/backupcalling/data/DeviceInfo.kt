package app.lokey0905.backupcalling.data

/**
 * @param mnoName 三星系統為這張卡指定的 mnoname（來自 sys.smf.mnonameN，或依 MCCMNC 推得）。
 */
data class SimInfo(val slot: Int, val numeric: String, val name: String, val mnoName: String?) {

    val carrier: CarrierSupport? get() = TaiwanCarriers.byMno(mnoName) ?: TaiwanCarriers.byMccMnc(numeric)

    val displayName: String
        get() {
            val known = carrier?.name ?: FOREIGN_OPERATORS[numeric]
            val label = when {
                name.isNotBlank() && known != null && !name.contains(known, true) -> "$name（$known）"
                name.isNotBlank() -> name
                known != null -> known
                else -> "未知電信商"
            }
            return listOfNotNull(label, numeric.ifBlank { null }, mnoName).joinToString(" · ")
        }

    companion object {
        private val FOREIGN_OPERATORS = mapOf(
            "44010" to "NTT docomo",
            "44020" to "SoftBank",
            "44050" to "au (KDDI)",
            "44051" to "au (KDDI)",
            "44052" to "au (KDDI)",
            "44053" to "au (KDDI)",
            "44054" to "au (KDDI)",
            "44011" to "Rakuten Mobile"
        )

        /** 解析 sys.smf.mnonameN，例如「TSTAR_TW|LOADED」。沒插卡的槽位會殘留舊值並標示 ABSENT。 */
        fun parseSmf(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.trim().split('|')
            val name = parts.getOrNull(0)?.trim().orEmpty()
            val state = parts.getOrNull(1)?.trim().orEmpty()
            if (name.isEmpty() || state.equals("ABSENT", true)) return null
            return name
        }
    }
}

data class DeviceInfo(
    val manufacturer: String,
    val model: String,
    val csc: String,
    val build: String,
    val androidVersion: String,
    val oneUi: String?,
    /** ro.build.version.oneui 原始值，例如 80000 = One UI 8.0。 */
    val oneUiCode: Int?,
    val sims: List<SimInfo>,
    val epdgCurrentMno: String?,
    val sideloadSystem: String,
    val sideloadSecure: String,
    val crossSimMenu: String,
    val imsPresent: Boolean,
    val epdgPresent: Boolean,
    val jsonExists: Boolean,
    val jsonContent: String?,
    /** 開機後生效的 log 緩衝區大小（persist.logd.size，讀不到時用目前 main 緩衝區大小）。 */
    val logBufferBytes: Long? = null,
    /** gsm.sim.state 每個卡槽的狀態，例如 [LOADED, UNKNOWN]。 */
    val simStates: List<String> = emptyList(),
    /** persist.radio.multisim.config，例如 dsds。 */
    val multiSimConfig: String? = null
) {
    val isSamsung: Boolean get() = manufacturer.equals("samsung", true)
    val hasSamsungIms: Boolean get() = imsPresent && epdgPresent

    val sideloadSystemOn: Boolean get() = sideloadSystem.trim() == "1"
    val sideloadSecureOn: Boolean get() = sideloadSecure.trim() == "1"

    /**
     * 早期 One UI 8.0 讀 system；One UI 8.5、9.0 與 2026-08 之後的 8.0 修補改讀 secure。
     * 無法得知韌體讀哪一個，所以兩者任一為 1 就視為已啟用，套用時兩者都寫。
     */
    val sideloadEnabled: Boolean get() = sideloadSystemOn || sideloadSecureOn
    val sideloadBoth: Boolean get() = sideloadSystemOn && sideloadSecureOn

    /** cross_sim_menu_enable：ePDG 確認支援後寫入的位元遮罩（1 = SIM1、2 = SIM2、3 = 兩張）。 */
    val crossSimMask: Int? get() = crossSimMenu.trim().toIntOrNull()

    val crossSimSlots: List<Int>
        get() = crossSimMask?.let { m -> (1..2).filter { slot -> m and (1 shl (slot - 1)) != 0 } }.orEmpty()

    /**
     * 指定電信商的 SIM 是否已開啟 Cross-SIM。找不到對應 SIM 時，看遮罩是否不為 0。
     * cross_sim_menu_enable 讀不到時為 null。
     */
    fun crossSimActiveFor(mno: String?): Boolean? {
        val mask = crossSimMask ?: return null
        val slot = simFor(mno)?.slot ?: return mask != 0
        return mask and (1 shl (slot - 1)) != 0
    }
    fun simStateOf(slot: Int): String? = simStates.getOrNull(slot - 1)?.trim()?.takeIf { it.isNotEmpty() }

    /** TelephonyManager.getSimState() 會把 LOADED 回報成 READY，兩者都算就緒。 */
    fun isSimReady(slot: Int): Boolean = simStateOf(slot)?.uppercase() in READY_SIM_STATES

    /** 手機不在雙卡模式（ePDG：getActiveModemCount() <= 1）。讀不到時視為雙卡。 */
    val singleSimMode: Boolean
        get() = multiSimConfig?.trim()?.lowercase()?.let { it.isNotEmpty() && it !in MULTI_SIM_CONFIGS } ?: false

    /**
     * ePDG 只有在雙卡模式、而且兩個卡槽都是 SIM READY 時才會開啟 Cross-SIM
     * （CrossSimCallingManager.setCrossSimSupport：「DUAL SIM IS NOT ACTIVATED」「SIM NOT READY」）。
     * 讀不到 SIM 狀態時為 null。
     */
    val dualSimReady: Boolean?
        get() = when {
            simStates.isEmpty() -> null
            singleSimMode -> false
            else -> isSimReady(1) && isSimReady(2)
        }

    /** 沒有就緒的卡槽說明，例如「SIM 2 未啟用或未就緒（UNKNOWN）」；都就緒時為 null。 */
    val simNotReadyLabel: String?
        get() = when {
            dualSimReady != false -> null
            singleSimMode -> "手機目前是單卡模式（$multiSimConfig）"
            else -> (1..2).filterNot { isSimReady(it) }.joinToString("、") { slot ->
                val state = simStateOf(slot)
                "SIM $slot ${simStateLabel(state)}" + (state?.let { "（$it）" } ?: "")
            }
        }

    /** 插入的台灣 SIM（依卡槽順序）。 */
    val taiwanSims: List<SimInfo> get() = sims.filter { it.carrier != null }

    /** 依插入的 SIM 建議使用的電信商（只挑可能可用的）。 */
    val suggestedCarrier: CarrierSupport?
        get() = taiwanSims.map { it.carrier!! }.firstOrNull { it.support == Support.Verified || it.support == Support.Likely }

    fun simFor(mno: String?): SimInfo? =
        mno?.let { m -> sims.firstOrNull { it.mnoName.equals(m, true) || it.carrier?.mno.equals(m, true) } }

    /** 手機上現有的設定檔（存在且格式正確時）。 */
    val existingConfig: ParsedConfig? by lazy {
        if (jsonExists) jsonContent?.let { SideloadConfig.parse(it).getOrNull() } else null
    }

    /** 手機已經設定好（可能是先前用 adb 或其他方式設定，不一定經過本 App）。 */
    val configuredOnDevice: Boolean get() = sideloadEnabled && existingConfig != null

    /** log 緩衝區太小：開機時的驗證 log 在啟動 Shizuku 之前就會被覆蓋。 */
    val logBufferTooSmall: Boolean get() = logBufferBytes != null && logBufferBytes < MIN_LOG_BUFFER_BYTES

    companion object {
        val READY_SIM_STATES = setOf("READY", "LOADED")
        val MULTI_SIM_CONFIGS = setOf("dsds", "dsda", "tsts")

        fun simStateLabel(state: String?): String = when (state?.trim()?.uppercase()) {
            null, "" -> "沒有啟用"
            "READY", "LOADED" -> "已就緒"
            "ABSENT" -> "沒有插卡"
            "UNKNOWN" -> "未啟用或未就緒"
            "NOT_READY" -> "未就緒"
            "PIN_REQUIRED", "PUK_REQUIRED" -> "需要解鎖 PIN"
            "NETWORK_LOCKED" -> "網路鎖定"
            "PERM_DISABLED" -> "已停用"
            "CARD_IO_ERROR" -> "讀卡錯誤"
            "CARD_RESTRICTED" -> "受限"
            else -> state
        }

        const val MIN_LOG_BUFFER_BYTES = 4L * 1024 * 1024

        /**
         * 解析 log 緩衝區大小：persist.logd.size（如 65536、256K、16M）
         * 或 logcat -g 的輸出（如「main: ring buffer is 64 KiB (...)」）。
         */
        fun parseLogSize(raw: String?): Long? {
            val s = raw?.trim().orEmpty()
            if (s.isEmpty()) return null
            val m = Regex("""ring buffer is\s+([\d.]+)\s*([KMG]?)i?B""", RegexOption.IGNORE_CASE).find(s)
                ?: Regex("""^([\d.]+)\s*([KMG]?)$""", RegexOption.IGNORE_CASE).matchEntire(s)
                ?: return null
            val value = m.groupValues[1].toDoubleOrNull() ?: return null
            val unit = when (m.groupValues[2].uppercase()) {
                "K" -> 1024L
                "M" -> 1024L * 1024
                "G" -> 1024L * 1024 * 1024
                else -> 1L
            }
            return (value * unit).toLong().takeIf { it > 0 }
        }

        fun formatBytes(bytes: Long): String = when {
            bytes >= 1024L * 1024 && bytes % (1024L * 1024) == 0L -> "${bytes / (1024 * 1024)} MB"
            bytes >= 1024L * 1024 -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0)
            bytes >= 1024 -> "${bytes / 1024} KB"
            else -> "$bytes B"
        }

        /** One UI 版本屬性格式如 80000 → 8.0、60100 → 6.1。 */
        fun formatOneUi(raw: String): String? {
            val v = raw.trim().toIntOrNull() ?: return null
            if (v <= 0) return null
            return "${v / 10000}.${(v % 10000) / 100}"
        }
    }
}
