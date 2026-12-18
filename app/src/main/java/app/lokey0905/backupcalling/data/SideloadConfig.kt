package app.lokey0905.backupcalling.data

import org.json.JSONArray
import org.json.JSONObject

/** 設定檔來源。電信商預設值帶有對應的 mnoname。 */
enum class ProfileKey(val carrier: CarrierSupport?) {
    Cht(TaiwanCarriers.CHT),
    Twm(TaiwanCarriers.TWM),
    Fet(TaiwanCarriers.FET),
    Custom(null),
    Imported(null);

    companion object {
        val carrierPresets = listOf(Cht, Twm, Fet)
        fun forCarrier(c: CarrierSupport): ProfileKey? = carrierPresets.firstOrNull { it.carrier == c }
    }
}

data class ConfigEntry(val mnoName: String, val crossSim: String?)

data class ParsedConfig(
    val entries: List<ConfigEntry>,
    val note: String?,
    val warnings: List<String>
) {
    val primaryMno: String? get() = entries.firstOrNull()?.mnoName
    /** 第一筆設定的 cross_sim_enable 是否為 on（缺少時視為 null）。 */
    val primaryCrossSimOn: Boolean?
        get() = entries.firstOrNull()?.crossSim?.let { it.equals("on", true) || it.equals("true", true) || it == "1" }
}

object SideloadConfig {
    const val TARGET_PATH = "/sdcard/imsupdate_sideloading.json"
    const val MAX_SIZE_BYTES = 64 * 1024

    /** 作者實測內容，逐字保留。 */
    const val CHT_ON_JSON =
        """{"epdgsettings":[{"mnoname":"CHT_TW","cross_sim_enable":"on"}],"note":"CHT_TW cross-sim test"}"""

    /** 作者提到的關閉版本（未完整驗證）。 */
    const val CHT_OFF_JSON =
        """{"epdgsettings":[{"mnoname":"CHT_TW","cross_sim_enable":"off"}],"note":"CHT_TW cross-sim off"}"""

    private val MNO_REGEX = Regex("^[A-Za-z0-9_\\-]{2,64}$")

    fun isValidMnoName(name: String): Boolean = MNO_REGEX.matches(name.trim())

    /** 依使用者輸入產生單一電信商設定（保持與作者相同的欄位順序）。 */
    fun buildCustom(mnoName: String, crossSimOn: Boolean): String {
        val mno = mnoName.trim()
        val value = if (crossSimOn) "on" else "off"
        return "{\"epdgsettings\":[{\"mnoname\":${JSONObject.quote(mno)}," +
            "\"cross_sim_enable\":\"$value\"}],\"note\":${JSONObject.quote("$mno cross-sim $value")}}"
    }

    /** 若內容與某個電信商預設值逐字相同，回傳該預設值與 Cross-SIM 開關。 */
    fun presetFor(text: String): Pair<ProfileKey, Boolean>? {
        val n = normalize(text)
        for (on in listOf(true, false)) {
            if (n == (if (on) CHT_ON_JSON else CHT_OFF_JSON)) return ProfileKey.Cht to on
            for (key in listOf(ProfileKey.Twm, ProfileKey.Fet)) {
                if (n == buildCustom(key.carrier!!.mno, on)) return key to on
            }
        }
        return null
    }

    /** 去除 BOM 與前後空白。三星的讀取端要求 UTF-8 無 BOM。 */
    fun normalize(text: String): String = text.removePrefix("\uFEFF").trim()

    fun parse(text: String): Result<ParsedConfig> = runCatching {
        val normalized = normalize(text)
        require(normalized.isNotEmpty()) { "內容是空的" }
        require(normalized.toByteArray(Charsets.UTF_8).size <= MAX_SIZE_BYTES) { "檔案太大（上限 64 KB）" }
        val root = try {
            JSONObject(normalized)
        } catch (e: Exception) {
            throw IllegalArgumentException("不是有效的 JSON：${e.message}")
        }
        val array: JSONArray = root.optJSONArray("epdgsettings")
            ?: throw IllegalArgumentException("缺少 \"epdgsettings\" 陣列")
        require(array.length() > 0) { "\"epdgsettings\" 是空的" }

        val warnings = mutableListOf<String>()
        val entries = (0 until array.length()).map { i ->
            val obj = array.optJSONObject(i)
                ?: throw IllegalArgumentException("epdgsettings[$i] 不是物件")
            val mno = obj.optString("mnoname", "").trim()
            require(mno.isNotEmpty()) { "epdgsettings[$i] 缺少 \"mnoname\"" }
            val cross = if (obj.has("cross_sim_enable")) obj.optString("cross_sim_enable") else null
            if (cross == null) warnings += "$mno 沒有設定 cross_sim_enable"
            else if (!cross.equals("on", true) && !cross.equals("off", true)) {
                warnings += "$mno 的 cross_sim_enable 值為「$cross」，一般應為 on 或 off"
            }
            ConfigEntry(mno, cross)
        }
        entries.forEach { e ->
            val carrier = TaiwanCarriers.byMno(e.mnoName)
            when (carrier?.support) {
                Support.Verified -> Unit
                Support.Likely, Support.Unlikely, Support.Unsupported ->
                    warnings += "${carrier.name}（${e.mnoName}）：${carrier.summary}"
                null -> warnings += "${e.mnoName} 不是已知的台灣電信商，開發者只實測過 CHT_TW"
            }
        }
        ParsedConfig(entries, root.optString("note").takeIf { it.isNotBlank() }, warnings)
    }
}
