# Backup Calling 啟用器

透過 **Shizuku（免 Root）** 把 Cross-SIM（Backup Calling）設定檔載入三星手機的 IMS / ePDG。
內容依據 lokey0905 的實測紀錄：[台版 Samsung Galaxy S23 在日本恢復中華電信 Backup Calling](https://hackmd.io/@lokey0905/SJXyUjYTzl)，
免重開機套用、`system` / `secure` 雙寫入、`cross_sim_menu_enable` 判斷與還原方式參考 [pccr10001/samsung-cross-sim-enabler](https://github.com/pccr10001/samsung-cross-sim-enabler)。

> ⚠️ **實驗性功能。** 需要 **One UI 8.0 以上**（One UI 8.0 基於 Android 16；One UI 7 以前的 `EpdgService`／`imsservice` 沒有 sideloading 機制）。作者在台版 S23+（SM-S9160）／S23 Ultra（SM-S9180）、CSC BRI、中華電信上實測；
> pccr10001 以韌體解包確認 S22～S26 支援，Fold8 實機驗證通過。設定後可能暫時影響通話或簡訊。
> 要還原請用 App 的「還原」，**請勿為了還原而恢復原廠設定或清除 `com.sec.imsservice` 資料**。

## App 會做什麼

App 會用 Shizuku 執行 lokey0905 手動設定教學中的 adb 指令，不需要電腦，也不用重新開機：

| adb 指令 | App 中的位置 |
| --- | --- |
| `getprop gsm.sim.state`、`settings get … ims_settings_sideloading_enabled`… | 步驟 2：檢查裝置（SIM、雙卡狀態、開關、設定檔、Cross-SIM 狀態；不限制機型） |
| `dumpsys carrier_config`、`adb pull /system/etc/epdg_apns_conf.xml` | 步驟 2：備份原始設定（存到 `下載/BackupCalling`） |
| `adb push imsupdate_sideloading.json /sdcard/` | 步驟 4：寫入（UTF-8 無 BOM） |
| `settings put system ims_settings_sideloading_enabled 1`<br>`settings put secure ims_settings_sideloading_enabled 1` | 步驟 4：兩邊都寫入（早期 One UI 8.0 讀 system，8.5／9.0 與 2026-08 之後的 8.0 修補讀 secure） |
| `am broadcast -a com.android.ims.START_SIDELOADING`<br>`am force-stop com.sec.epdg`<br>`am startservice -n com.sec.epdg/.EpdgService`<br>`am broadcast -a com.sec.epdg.EPDG_RETRY_INITIALIZATION` | 步驟 4：立即套用（也有「立即生效」按鈕可單獨重新觸發） |
| `settings get system cross_sim_menu_enable` ＋ `adb logcat` 關鍵字過濾 | 步驟 5：確認 Cross-SIM 是否開啟 |
| `settings put … 0`、`rm …`、`am broadcast -a com.android.ims.RESET_SIDELOADING`、重啟 ePDG | 還原：ePDG 資料庫回到原廠 `epdg_apns_conf.xml` |
| `adb reboot` | 免重開機沒有生效時的備案 |

預設設定檔（作者實測）：

```json
{"epdgsettings":[{"mnoname":"CHT_TW","cross_sim_enable":"on"}],"note":"CHT_TW cross-sim test"}
```

另外也可以選擇台灣大／遠傳、關閉 Cross-SIM（`"off"`，未完整驗證）、自訂 `mnoname`（可從手機的 `epdg_apns_conf.xml` 讀取清單），或從檔案載入別人分享的 JSON。
App 會讀取 `sys.smf.mnoname0/1` 判斷每張 SIM 的 mnoname，並自動選擇對應的電信商。

## 台灣各電信支援狀況

比對台版 BRI 韌體（SM-A326BR `A326BRZHSECYB1`、SM-A5260、SM-A426B）中的 `epdg_apns_conf.xml` 與 `imsservice.apk`（`mnomap.json`、`imsswitch.json`、`imsprofile.json`）：

| 電信 | MCCMNC → mnoname | ePDG 設定 | 三星 IMS VoWiFi | Wi-Fi 通話預設 | 結論 |
| --- | --- | --- | --- | --- | --- |
| 中華電信 | 46692 → `CHT_TW` | ✅ `epdg.epc.mnc092…` | ✅ nr,lte,wifi | 開 | ✅ 作者實測 |
| 台灣大哥大 | 46697 → `TWM_TW` | ✅ `epdg.epc.mnc097…` | ✅ nr,lte,wifi | 關 | ⚠️ 手機端相同，未實測 |
| 遠傳電信 | 46601 → `FET_TW` | ✅ `epdg.epc.mnc001…` | ✅ nr,lte,wifi | 關 | ⚠️ 手機端相同，未實測 |
| 亞太電信 | 46605 → `APT_TW` | ✅ `epdg.epc.aptg.com.tw` | ✅ lte,wifi | 開 | ⚠️ 已併入遠傳，請換遠傳卡 |
| 台灣之星 | 46689 → `TSTAR_TW` | ❌ 無 | ❌ 只有 VoLTE | — | ❌ 無法使用 |

- 四家都**沒有** `cross_sim_enable` 屬性（和中華電信一樣），所以 sideload JSON 在 ePDG 層都能開啟。
- 台灣大、遠傳的 Wi-Fi 通話預設是關的，要先到「設定 > 連接 > Wi-Fi 通話」開啟，門號也要已開通 VoLTE。
- 真正未知的是**電信商端**：ePDG 是否接受從國外行動網路連線。遠傳表示 Wi-Fi 通話可在國外使用；台灣大只有媒體說法。
- 台灣之星併入台灣大後 SIM 不用換，但手機仍辨識為 `TSTAR_TW`，三星 IMS 沒有對它開啟 VoWiFi，因此無法使用。

## 使用方式（一般使用者）

1. 安裝 [Shizuku](https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api)，在 Shizuku 裡用「無線偵錯」配對並啟動服務。
   App 的使用說明第 3 頁「配對並啟動 Shizuku」有完整步驟（步驟 1 的「配對教學」也會直接開到這一頁）。
2. 開啟本 App，第一次會跳出可左右滑動的使用說明（之後可從右上角的 ⓘ 再次開啟），再按「授權 Shizuku」。
3. 確認「檢查裝置」的結果，建議按「備份原始設定」。
4. 選擇設定檔（大多數人用預設的「中華電信 CHT_TW · 開啟 Cross-SIM」）。
5. 按「載入設定檔並啟用」。App 會寫入設定、重啟 ePDG 服務，等 ePDG 回報後自動檢查結果（重啟時 Wi-Fi 通話會中斷幾秒）。
6. 步驟 5 顯示「Cross-SIM 已開啟」後，到「設定 > 連接 > SIM 卡管理員」開啟「數據切換與備份通話」，並確認台灣門號已開啟 Wi-Fi 通話。

判斷是否生效：

- `cross_sim_menu_enable` 是 ePDG 確認支援後寫入的位元遮罩：`0`／`null` 未生效、`1` SIM 1、`2` SIM 2、`3` 兩張都開啟。
- 生效後「SIM 卡管理員」裡的「數據切換」會變成「數據切換與備份通話」。
- **兩張卡都要啟用。** ePDG（`CrossSimCallingManager.setCrossSimSupport`）要求雙卡模式、而且兩個卡槽都是 SIM READY，
  否則 log 會出現 `setCrossSimSupport, SIM NOT READY`，`cross_sim_menu_enable` 維持 0。
  設定檔已經載入的話，第二張卡啟用時 ePDG 會自動重新檢查並開啟，不用重新套用；App 會顯示「設定已載入，等第二張卡啟用」。
  （S23+ 實測：在「SIM 卡管理員」打開沒有訊號的 SoftBank 卡後，`cross_sim_menu_enable` 由 0 自動變成 1。）
- 實際走另一張卡打電話，ePDG 還要求：沒有連 Wi-Fi、另一張卡有行動數據，而且門號那張卡的訊號差到門檻以下、另一張卡訊號夠好，
  所以在國內通常測不到實際通話，要到國外測。
- 兩張卡都啟用但仍沒有生效時，可以按「立即生效」再試一次、開關一次飛航模式，或重新開機。

其他情況：

- **已經用 adb 設定過的手機**：App 會偵測到現有的設定檔與開關，步驟 4 直接顯示「已經設定過了」；只開了 system 的話，建議按「重新載入設定檔」兩邊都寫入。
- **系統更新（OTA）後**：ePDG 會依新韌體的 `epdg_apns_conf.xml` 重建資料庫，App 會提示重新套用。
- **重新開機後想看開機 log**：先到「開發人員選項 > 記錄器緩衝區大小」改成 16M，否則 log 會在 Shizuku 啟動前被覆蓋（Cross-SIM 狀態不受影響）。

作者建議的環境：中華電信 SIM 在卡槽 1、日本數據卡在卡槽 2、開啟「數據切換」、測試時關閉 Wi-Fi。

> Cross-SIM 開啟代表 ePDG 允許透過第二張卡註冊，但實際效果請在國外關閉 Wi-Fi 後撥打電話或收簡訊確認。

## 建置

需要 JDK 17+ 與 Android SDK（compileSdk 36）。

```powershell
.\gradlew.bat assembleDebug
```

APK 位置：`app/build/outputs/apk/debug/app-debug.apk`

## 技術說明

- 使用 Shizuku **UserService**（`ShellService`）在 shell／root 身分的獨立程序中執行指令，透過 AIDL（`IShellService`）溝通。
- 設定檔以原始位元組直接寫入，保證 UTF-8 無 BOM，並讀回比對。
- 驗證邏輯在 `VerificationParser`：以 `cross_sim_menu_enable` 為準，另外比對 log 中的
  `sideloadingEnabled = 1`、`Sideloading case`／`[AutoUpdate] SideLoading Update`、`updateEpdgsettings … CHT_TW`、
  `setCrossSimSupport … crossSimEnable=true`／`EpdgSettings{… isCrossSimEnable=true …}`。
- `am` 指令的輸出含 `Error`、`Exception`、`Permission Denial` 時視為失敗，App 會建議改用重新開機。
- 重啟 ePDG 會產生大量 log，緩衝區小（例如 64 KB）時幾秒內就會被覆蓋。「立即生效」執行時會在背景用
  `logcat -T 1 -e …` 擷取相關的行到 `/data/local/tmp/backupcalling_epdg.log`（最多 60 秒），檢查時與目前緩衝區合併。
- 也會解析 `setCrossSimSupport` 的阻擋原因：`SIM NOT READY`、`DUAL SIM IS NOT ACTIVATED`、`OPERATOR POLICY NOT MET`、
  `OPERATOR ePDG SUPPORT NOT PRESENT`。
