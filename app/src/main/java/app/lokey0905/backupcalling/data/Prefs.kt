package app.lokey0905.backupcalling.data

import android.content.Context
import androidx.core.content.edit

/** @param build 套用時的韌體版本；系統更新（OTA）後 ePDG 資料庫會重建，需要重新套用。 */
data class AppliedRecord(val json: String, val time: Long, val build: String? = null)

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("state", Context.MODE_PRIVATE)

    var profileKey: ProfileKey
        get() = runCatching { ProfileKey.valueOf(sp.getString("profile", null)!!) }.getOrDefault(ProfileKey.Cht)
        set(v) = sp.edit { putString("profile", v.name) }

    /** 使用者是否手動選過設定檔；沒有的話會依插入的 SIM 自動選擇。 */
    var profileChosenByUser: Boolean
        get() = sp.getBoolean("profile_chosen", false)
        set(v) = sp.edit { putBoolean("profile_chosen", v) }

    var customMno: String
        get() = sp.getString("custom_mno", "CHT_TW") ?: "CHT_TW"
        set(v) = sp.edit { putString("custom_mno", v) }

    /** 使用說明卡片是否看過；第一次開啟時自動顯示。 */
    var guideSeen: Boolean
        get() = sp.getBoolean("guide_seen", false)
        set(v) = sp.edit { putBoolean("guide_seen", v) }

    var crossSimOn: Boolean
        get() = sp.getBoolean("cross_sim_on", true)
        set(v) = sp.edit { putBoolean("cross_sim_on", v) }

    var importedJson: String?
        get() = sp.getString("imported_json", null)
        set(v) = sp.edit { putString("imported_json", v) }

    var importedName: String?
        get() = sp.getString("imported_name", null)
        set(v) = sp.edit { putString("imported_name", v) }

    var applied: AppliedRecord?
        get() {
            val json = sp.getString("applied_json", null) ?: return null
            return AppliedRecord(json, sp.getLong("applied_time", 0L), sp.getString("applied_build", null))
        }
        set(v) = sp.edit {
            if (v == null) {
                remove("applied_json"); remove("applied_time"); remove("applied_build")
            } else {
                putString("applied_json", v.json); putLong("applied_time", v.time); putString("applied_build", v.build)
            }
        }
}
