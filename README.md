# Backup Calling 啟用器

讓台灣門號在國外，透過第二張卡的行動數據打電話、收簡訊（三星的 Cross-SIM／Backup Calling）。
App 用 **Shizuku** 把設定檔載入三星手機，**免 Root、免電腦、免重新開機**。

> ⚠️ **實驗性功能，請自行承擔風險。** 設定後可能暫時影響通話或簡訊；如果這是你唯一的緊急聯絡手機，請先測試，不要直接依賴。
> 要還原請用 App 的「還原」，**請勿為了還原而恢復原廠設定或清除 `com.sec.imsservice` 的資料**。

## 和 Wi-Fi 通話（VoWiFi）有什麼不同

在國外要用台灣門號打電話、收簡訊，有三種方式：

| | Wi-Fi 通話（VoWiFi） | 備份通話（Cross-SIM，本 App） | 國際漫遊 |
| --- | --- | --- | --- |
| 怎麼連回台灣電信商 | 透過 Wi-Fi | 透過第二張卡的行動數據 | 台灣門號直接連上國外電信的網路 |
| 需要什麼 | 連上 Wi-Fi | 第二張有行動數據的卡 | 向電信商開通漫遊 |
| 離開 Wi-Fi 後 | 不能用 | 可以用 | 可以用 |
| 費用 | 依電信商的 Wi-Fi 通話規定 | 應與 Wi-Fi 通話相同，另外用掉第二張卡的數據流量 | 通常費用較高 |
| 三星手機上 | 內建，在「設定 > 連接 > Wi-Fi 通話」開啟 | 內建，但台灣門號預設沒有開放，要用本 App 打開 | 內建，向電信商申請 |

Wi-Fi 通話與備份通話的關係：

- 備份通話是建立在 Wi-Fi 通話的技術上。兩者都是把通話服務（IMS）透過加密通道連到台灣電信商的 ePDG，差別只在通道走 Wi-Fi 還是第二張卡的行動數據。
- 有連 Wi-Fi 時，手機會用一般的 Wi-Fi 通話。沒有 Wi-Fi、台灣門號又沒有訊號或訊號很差時，才改走第二張卡。
- 所以台灣門號要支援並開啟 Wi-Fi 通話；不支援 Wi-Fi 通話的門號（例如台灣之星）就無法使用備份通話。

## 需要什麼

- **三星手機，One UI 8.0 以上**（在「設定 > 關於手機 > 軟體資訊」查看）。One UI 7 以前的系統沒有這個設定檔機制，載入也不會生效。
- **兩張 SIM 卡都要啟用**：台灣門號，加上一張在當地有行動數據的卡（例如出國用的數據卡）。
- **Shizuku**：App 使用說明裡的「配對並啟動 Shizuku」有一步步的配對教學。
- 台灣門號已開通 VoLTE，並開啟 Wi-Fi 通話（「設定 > 連接 > Wi-Fi 通話」）。

實測紀錄：

- 開發者（lokey0905）在台版 S23+（SM-S9160）／S23 Ultra（SM-S9180）、CSC BRI、中華電信上，於日本實測成功。
- pccr10001 以韌體解包確認 S22～S26 支援，Fold8 實機驗證通過。

## 使用方式

1. 安裝 [Shizuku](https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api)，用「無線偵錯」配對並啟動。
   App 使用說明裡的「配對並啟動 Shizuku」有完整步驟；App 步驟 1 的「配對教學」也會直接開到這一頁。
2. 開啟本 App。第一次會跳出可左右滑動的使用說明，之後可從右上角的 ⓘ 再次開啟。按「授權 Shizuku」並選「允許」。
3. 確認「檢查裝置」的結果，建議先按「備份原始設定」（存到 `下載/BackupCalling`）。
4. 選擇設定檔。大多數人用預設的「中華電信 CHT_TW」並開啟 Cross-SIM。
5. 按「載入設定檔並啟用」。App 會寫入設定、重啟 ePDG 服務，並自動檢查結果。重啟時 Wi-Fi 通話會中斷幾秒，請不要在通話中執行。
6. 看到「Cross-SIM 已開啟」後，到「設定 > 連接 > SIM 卡管理員」開啟「數據切換與備份通話」。
   如果顯示「設定已載入，等第二張卡啟用」，到「SIM 卡管理員」把第二張卡打開即可，會自動開啟，不用再按任何按鈕。
7. 到國外後關閉 Wi-Fi，讓第二張卡上網，打電話或收簡訊確認。

## 常見問題

**怎麼知道有沒有生效？**
App 步驟 5「確認是否生效」會顯示結果。生效後，「SIM 卡管理員」裡的「數據切換」會變成「數據切換與備份通話」。

**在國內可以測試嗎？**
可以確認 Cross-SIM 有沒有開啟，但通常測不到實際走第二張卡打電話。
開發者用 S23+ 實測：在「SIM 卡管理員」打開沒有訊號的 SoftBank 卡後，Cross-SIM 就自動開啟了，第二張卡不需要訊號或漫遊。
實際通話則要符合下面這些條件，國內很難同時做到，要到國外測：

- 沒有連 Wi-Fi；
- 第二張卡有行動數據；
- 門號那張卡訊號差，而且第二張卡訊號夠好。

**兩張卡都開了，還是沒有生效？**
在 App 步驟 4 按「立即生效」再試一次，或開關一次飛航模式；還是不行再重新開機（App 有重新開機按鈕）。

**之前已經用電腦 adb 設定過了？**
App 會偵測到手機上的設定檔與開關，步驟 4 會顯示「手機上已有設定」，並自動檢查目前狀態，不會改動任何設定。
如果只開了 `system` 開關，建議按「重新載入設定檔」，兩邊都寫入。

**系統更新（OTA）後失效了？**
系統更新後 ePDG 會依原廠設定重建，App 會提示「系統已更新，請重新套用」，按「重新載入設定檔」即可。

**要怎麼還原？**
展開 App 的「還原」卡片按「還原」。App 會：

- 關閉 sideloading 開關（`system` 與 `secure`）；
- 刪除設定檔；
- 讓 ePDG 回到原廠設定。

Cross-SIM 狀態沒有回到 0 的話，重新開機即可。

**匯出 log 要注意什麼？**
「匯出完整 log」的檔案含有 IMSI、ICCID、電話號碼等個人資料，分享給別人之前請先遮蔽。

**想看重新開機時的 log？**
先到「開發人員選項 > 記錄器緩衝區大小」改成 16M，否則 log 會在 Shizuku 啟動前被覆蓋。Cross-SIM 狀態本身不受影響。

開發者建議的環境：

- 中華電信 SIM 在卡槽 1，日本數據卡在卡槽 2；
- 開啟「數據切換與備份通話」；
- 測試時關閉 Wi-Fi。

## 台灣各電信支援狀況

比對台版 BRI 韌體（SM-A326BR `A326BRZHSECYB1`、SM-A5260、SM-A426B）中的 `epdg_apns_conf.xml` 與 `imsservice.apk`（`mnomap.json`、`imsswitch.json`、`imsprofile.json`）：

| 電信 | MCCMNC → mnoname | ePDG 設定 | 三星 IMS VoWiFi | Wi-Fi 通話預設 | 結論 |
| --- | --- | --- | --- | --- | --- |
| 中華電信 | 46692 → `CHT_TW` | ✅ `epdg.epc.mnc092…` | ✅ nr,lte,wifi | 開 | ✅ 開發者實測 |
| 台灣大哥大 | 46697 → `TWM_TW` | ✅ `epdg.epc.mnc097…` | ✅ nr,lte,wifi | 關 | ⚠️ 手機端相同，未實測 |
| 遠傳電信 | 46601 → `FET_TW` | ✅ `epdg.epc.mnc001…` | ✅ nr,lte,wifi | 關 | ⚠️ 手機端相同，未實測 |
| 亞太電信 | 46605 → `APT_TW` | ✅ `epdg.epc.aptg.com.tw` | ✅ lte,wifi | 開 | ⚠️ 已併入遠傳，請換遠傳卡 |
| 台灣之星 | 46689 → `TSTAR_TW` | ❌ 無 | ❌ 只有 VoLTE | — | ❌ 無法使用 |

- 四家都**沒有** `cross_sim_enable` 屬性（和中華電信一樣），所以 sideload JSON 在 ePDG 層都能開啟。
- 台灣大、遠傳的 Wi-Fi 通話預設是關的，要先到「設定 > 連接 > Wi-Fi 通話」開啟，門號也要已開通 VoLTE。
- 真正未知的是**電信商端**：ePDG 是否接受從國外行動網路連線。遠傳表示 Wi-Fi 通話可在國外使用；台灣大只有媒體說法。
- 台灣之星併入台灣大後 SIM 不用換，但手機仍辨識為 `TSTAR_TW`，三星 IMS 沒有對它開啟 VoWiFi，因此無法使用。

## 技術說明

### App 執行的指令

App 會用 Shizuku 執行[手動設定教學](https://hackmd.io/@lokey0905/SJXyUjYTzl)中的 adb 指令：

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

### 設定檔

預設設定檔（開發者實測）：

```json
{"epdgsettings":[{"mnoname":"CHT_TW","cross_sim_enable":"on"}],"note":"CHT_TW cross-sim test"}
```

也可以選擇：

- 台灣大或遠傳；
- 關閉 Cross-SIM（`"off"`，未完整驗證）；
- 自訂 `mnoname`（可從手機的 `epdg_apns_conf.xml` 讀取清單）；
- 從檔案載入別人分享的 JSON。

App 會讀取 `sys.smf.mnoname0/1` 判斷每張 SIM 的 mnoname，並自動選擇對應的電信商。

### Cross-SIM 開啟的條件

- `cross_sim_menu_enable` 是 ePDG 確認支援後寫入的位元遮罩：`0`／`null` 未生效、`1` SIM 1、`2` SIM 2、`3` 兩張都開啟。
- ePDG（`CrossSimCallingManager.setCrossSimSupport`）依序檢查以下條件，任一不符就不開啟：
  - 電信商支援 ePDG（設定檔已套用）；
  - 雙卡模式；
  - 兩個卡槽都是 SIM READY；
  - 電信商條件：門號的 IMS 要支援跨卡服務，部分電信商另外要求 VoLTE 與 VoWiFi 都已開通（`hasCrossSimImsService`）。
- 第二張卡沒有啟用時，log 會出現 `setCrossSimSupport, SIM NOT READY`，`cross_sim_menu_enable` 維持 0。
  第二張卡啟用時，ePDG 會自動重新檢查並開啟，App 會顯示「設定已載入，等第二張卡啟用」。
- 實際改走另一張卡的條件在 `isCrossSimRequirementsMet` 與訊號評估。以下依 `EpdgService` 反編譯推論：
  - Cross-SIM 已開啟、沒有連 Wi-Fi；
  - 另一張卡的行動數據可用；
  - 門號那張卡的訊號評估為差、另一張卡為佳。

### 實作細節

- 使用 Shizuku **UserService**（`ShellService`）在 shell／root 身分的獨立程序中執行指令，透過 AIDL（`IShellService`）溝通。
- 設定檔以原始位元組直接寫入，保證 UTF-8 無 BOM，並讀回比對。
- 驗證邏輯在 `VerificationParser`，以 `cross_sim_menu_enable` 為準，另外比對 log 中的這些標記：
  - `sideloadingEnabled = 1`
  - `Sideloading case`／`[AutoUpdate] SideLoading Update`
  - `updateEpdgsettings … CHT_TW`
  - `setCrossSimSupport … crossSimEnable=true`／`EpdgSettings{… isCrossSimEnable=true …}`
- `am` 指令的輸出含 `Error`、`Exception`、`Permission Denial`、`not allowed`、`Unable to` 時，該步驟視為失敗。
  免重開機沒有生效時，App 會提供重新開機按鈕。
- 重啟 ePDG 會產生大量 log，緩衝區小（例如 64 KB）時幾秒內就會被覆蓋。
  所以「載入設定檔並啟用」或「立即生效」執行時，App 會在背景用 `logcat -T 1 -e …` 擷取相關的行，最多 60 秒。
  擷取的行存在 `/data/local/tmp/backupcalling_epdg.log`，檢查時與目前緩衝區合併。
- 也會解析 `setCrossSimSupport` 的阻擋原因：`SIM NOT READY`、`DUAL SIM IS NOT ACTIVATED`、`OPERATOR POLICY NOT MET`、
  `OPERATOR ePDG SUPPORT NOT PRESENT`。

## 建置

需要 JDK 17+ 與 Android SDK（compileSdk 36）。

```powershell
.\gradlew.bat assembleDebug
```

APK 位置：`app/build/outputs/apk/debug/app-debug.apk`

## 參考資料

- [手動設定教學：台版 Samsung Galaxy S23 在日本恢復中華電信 Backup Calling](https://hackmd.io/@lokey0905/SJXyUjYTzl)（lokey0905）
- [運作原理與支援版本：samsung-cross-sim-enabler](https://github.com/pccr10001/samsung-cross-sim-enabler)（pccr10001）
  - 免重開機套用、`system`／`secure` 雙寫入、`cross_sim_menu_enable` 判斷與還原方式都參考這份研究。
