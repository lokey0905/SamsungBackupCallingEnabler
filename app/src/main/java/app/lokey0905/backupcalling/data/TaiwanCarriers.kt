package app.lokey0905.backupcalling.data

enum class Support { Verified, Likely, Unlikely, Unsupported }

data class CarrierSupport(
    val mno: String,
    val name: String,
    val mccmnc: String,
    val support: Support,
    val summary: String,
    val details: List<String>
)

/**
 * 台灣電信商支援狀況。
 *
 * 依據台版 BRI 韌體（SM-A326BR A326BRZHSECYB1、SM-A5260、SM-A426B）中
 * /system/etc/epdg_apns_conf.xml 與 imsservice.apk 的 imsswitch.json / imsprofile.json / mnomap.json 比對：
 * - CHT_TW / TWM_TW / FET_TW：ePDG 有完整設定、IMS 開啟 VoWiFi（nr,lte,wifi），且都沒有 cross_sim_enable 屬性。
 * - APT_TW：ePDG 與 IMS 都有 VoWiFi，但亞太已併入遠傳，舊卡須換成遠傳卡。
 * - TSTAR_TW：IMS 只有 VoLTE（lte），沒有 VoWiFi，也沒有 ePDG 設定。
 */
object TaiwanCarriers {

    val CHT = CarrierSupport(
        mno = "CHT_TW", name = "中華電信", mccmnc = "46692", support = Support.Verified,
        summary = "開發者在日本實測成功",
        details = listOf(
            "ePDG：epdg.epc.mnc092.mcc466.pub.3gppnetwork.org",
            "Wi-Fi 通話預設開啟",
            "開發者在日本實測：出現 Backup Calling，也收得到簡訊"
        )
    )

    val TWM = CarrierSupport(
        mno = "TWM_TW", name = "台灣大哥大", mccmnc = "46697", support = Support.Likely,
        summary = "手機端設定與中華電信相同，但沒有人實測過",
        details = listOf(
            "ePDG 設定完整（epdg.epc.mnc097.mcc466.pub.3gppnetwork.org），三星 IMS 已開啟 VoWiFi",
            "Wi-Fi 通話預設是關閉的：請先到 設定 > 連接 > Wi-Fi 通話 開啟",
            "門號需已開通 VoLTE / Wi-Fi 通話",
            "電信商是否允許從國外行動網路連線，目前沒有實測資料"
        )
    )

    val FET = CarrierSupport(
        mno = "FET_TW", name = "遠傳電信", mccmnc = "46601", support = Support.Likely,
        summary = "手機端設定與中華電信相同，但沒有人實測過",
        details = listOf(
            "ePDG 設定完整（epdg.epc.mnc001.mcc466.pub.3gppnetwork.org），三星 IMS 已開啟 VoWiFi",
            "Wi-Fi 通話預設是關閉的：請先到 設定 > 連接 > Wi-Fi 通話 開啟",
            "遠傳表示開通 VoLTE 即同步提供 VoWiFi，且可在國外使用",
            "Backup Calling（走第二張卡的行動數據）沒有實測資料"
        )
    )

    val APT = CarrierSupport(
        mno = "APT_TW", name = "亞太電信", mccmnc = "46605", support = Support.Unlikely,
        summary = "已併入遠傳，建議換成遠傳 SIM 後選擇遠傳",
        details = listOf(
            "亞太已於 2023 年併入遠傳，舊亞太 SIM 需要換成遠傳 SIM",
            "換卡後手機會辨識為 FET_TW，請改選「遠傳電信」",
            "舊的亞太 ePDG（epdg.epc.aptg.com.tw）可能已停止服務"
        )
    )

    val TSTAR = CarrierSupport(
        mno = "TSTAR_TW", name = "台灣之星", mccmnc = "46689", support = Support.Unsupported,
        summary = "無法使用：三星 IMS 對台灣之星沒有開啟 VoWiFi",
        details = listOf(
            "台灣之星已併入台灣大，但 SIM 卡不用換，手機仍辨識為 TSTAR_TW",
            "三星 IMS 對 TSTAR_TW 只開啟 VoLTE，沒有 VoWiFi，epdg_apns_conf.xml 也沒有它的設定",
            "Backup Calling 需要 VoWiFi（ePDG），所以這張卡無法使用"
        )
    )

    val all = listOf(CHT, TWM, FET, APT, TSTAR)

    fun byMno(mno: String?): CarrierSupport? =
        mno?.let { m -> all.firstOrNull { it.mno.equals(m.trim(), ignoreCase = true) } }

    fun byMccMnc(numeric: String?): CarrierSupport? =
        numeric?.let { n -> all.firstOrNull { it.mccmnc == n.trim() } }
}
