# 安全風險評估（紅隊視角）

> 情境：台灣民眾於斷網/災難/戰時，以本 App 透過 Bluetooth/Wi-Fi mesh 廣播傳播消息。
> 本文以攻擊方角度盤點可行攻擊，依**戰時對人的實際傷害**排序，並標明程式碼成因與防護狀態。
> 威脅模型前提（已確認）：敵方可加入 mesh 當節點、具備 RF 偵測設備、可扣押檢查裝置。

狀態圖例：🔴 未防護 ｜ 🟡 部分防護 ｜ 🟢 已防護 ｜ ⬛ 平台先天限制

---

## 第一級：實體定位與點名（致命，無法事後挽回）

### R1. RF 測向 + 固定 App 指紋 ⬛🟡
- Nearby Connections 必然發射 BLE/Wi-Fi 訊號，敵方測向設備可定位活躍裝置（平台先天限制）。
- `NearbyMeshManager.SERVICE_ID = "com.broadcast.app"` 為固定值。敵方**被動掃描即可辨識**「此處有跑本 App 的裝置」，無需連線或解密。戰時持有即目標。
- 現況：endpoint name 已隨機化（🟢），但固定 service ID 抵銷大半（🔴）。
- 緩解方向：service ID 隨機化/輪換（破壞跨版本互通，需設計）；手動「靜默模式」只收不發。

### R2. 公鑰作為永久追蹤標籤 🟡（手動輪換已實作）
- 每則訊息攜帶 `senderPublicKey`；單一固定公鑰是敵方節點可用的穩定追蹤標籤。
- ✅ 已實作手動金鑰輪換：設定頁「重設我的身分」→ `KeyManager.rotateIdentity()` 產生全新 Ed25519 keypair，並清除本機 TOFU 名單與聊天歷史（避免舊公鑰殘留把新舊身分連結）。附確認對話框說明會中斷 TOFU 信任鏈、建議同時改暱稱。
- 殘餘風險：仍是**手動**觸發；NEXT_STEPS #2 的自動/週期輪換、以及輪換期間的可連結性（同一 session 內公鑰不變）未處理。敵方在單次 session 內仍可短期追蹤。
- 緩解方向：週期性自動輪換、低功耗/靜默模式搭配。

### R3. 流量分析估算人數 🔴⬛
- 無 cover traffic/padding。被動觀察區域訊息量即可估算活躍人數與活動強度，判斷集結地點。
- 緩解與省電目標衝突，目前接受此風險。

### R4. 裝置扣押 → 社交網路情報金礦 🟢（主要防護完成）
- 風險：扣押一台即可取得全部訊息歷史（7 天/500 則）與 `trusted_identities` 表（暱稱 + 指紋 + 首見時間 = **整張本地社交圖**）。
- ✅ 備份外洩：`allowBackup="false"` + `dataExtractionRules`（雲端備份與裝置轉移全部排除）。
- ✅ DB 加密：Room 改用 **SQLCipher**（`AppDatabase` + `SupportOpenHelperFactory`）。passphrase 為隨機 32-byte，由 `DatabaseKeyProvider` 以 Tink AEAD + Android Keystore 主金鑰包裹後存放——明文 passphrase 不落地，扣押者拉走 prefs 也無法解（Keystore 金鑰不可匯出，支援硬體則由 TEE/SE 保護）。
- ✅ Panic wipe：設定頁「緊急清除」→ `SecureWipe.panicWipe()` 呼叫 `clearApplicationUserData()`，刪除整個 app 資料目錄（加密 DB、passphrase、頻道金鑰、簽章 keyset、所有 prefs）並結束行程。附確認對話框。
- 殘餘風險：App 名稱與常駐通知仍可辨識（持有即可疑）。偽裝/隱藏 app 成本高、易碎，未納入；panic wipe 需使用者**有機會主動觸發**（突襲扣押來不及則無效）。

---

## 第二級：假消息與誘導（可把人帶進陷阱）

### R5. 冒充官方權威（目前完全敞開）🔴
- `OfficialKeys.BUNDLED = OfficialKeys(emptyList())` **為空**，官方公鑰防線形同未啟用。
- 敵方可發「政府公告：撤離至○○（伏擊點）」，無官方 key 可比對，UI 不阻擋。
- 緩解：部署前必須填入真實官方公鑰（NEXT_STEPS #4 已實作機制，僅缺資料）。

### R6. 信任名稱搶註（TOFU 結構弱點）🟡
- TOFU 為「首見暱稱→公鑰即信任」。敵方比真權威**早**用「里長」「國軍」發訊即佔住信任記錄；真人後到反被標記冒充。
- `trustWarning` 僅一行提示，恐慌中易被忽略。
- 緩解：官方/重要來源走預置公鑰（R5）；UI 強化警示。

### R7. 陳舊訊息重放 🟡
- 簽章涵蓋 id，無法竄改；同 id 會 dedup。但**從未見過該 id 的裝置（剛開機/剛進入該區）會接受**。
- 敵方囤積真實舊簽章訊息，在 7 天窗內對新裝置重放，製造「已解除警報」假象。
- 現況：時間窗（±）已限制重放範圍（🟡），但窗內仍可重放。

---

## 第三級：阻斷協調（讓大家失聯）

### R8. 一般訊息轉發端零限流（最現成的洞）🟢 已實作
- 過去 `PerKeyRateLimiter` 僅套用於 emergency；一般優先級訊息在轉發端無任何速率限制。
- ✅ 已實作 `FloodGuard`（驗章後執行）：一般優先級 = per-key 限流（預設 30/分）+ **全域 token bucket**（`TokenBucketRateLimiter`，預設 300 容量/5 每秒）。emergency 維持 per-key；官方 key 全豁免。
- 設計取捨（已寫入程式碼註解）：全域上限只套用於一般優先級，**避免一般訊息洪水餓死 emergency**；emergency 不設全域上限以防被敵方填滿餓死真實緊急訊息。
- 預設參數為保守起點，部署前需依實機 mesh 密度調校。

### R9. Sybil 繞過 emergency 限流 🟡（一般優先級已堵，emergency 仍開）
- 一般優先級的 Sybil 洪水已被 `FloodGuard` 的全域 token bucket 擋下（無限新 key 各自過 per-key，但聚合 bucket 會耗盡）。
- emergency 仍只有 per-key，敵方產生大量新 key 仍可超出單 key 配額；**刻意不設全域 emergency 上限**（否則敵方填滿即餓死真實緊急訊息）。真實權威應走官方 key（R5）豁免限流。
- 殘餘風險：Sybil emergency 洪水在無官方 key 時仍可干擾；長期需 sender 信譽或 PoW。

### R10. 電池耗竭攻擊 🔴
- 持續發最大長度訊息，強迫附近節點不斷接力，耗乾災難中最寶貴的電量。
- 緩解：R8 限流可大幅削弱；低功耗模式（NEXT_STEPS #2）。

### R11. 連線槽耗竭 / 網路分割 / RF 干擾 🔴⬛
- Sybil 假節點佔滿 P2P_CLUSTER 連線數，或卡關鍵拓樸點分割網路。
- RF 干擾 2.4GHz 直接癱瘓整個 mesh（平台無法解決）。

---

## 第四級：加密頻道與供應鏈

### R12. 私密頻道弱密碼離線爆破 + 無前向保密 🟡
- `ChannelKeyDerivation` salt = `domain + channelName`，channelName 半公開、低熵 → 可針對常見頻道名預建表。
- 民眾壓力下多選弱密碼；PBKDF2 十萬次擋不住 GPU 爆破弱密碼。
- **無前向保密**：敵方節點蒐集所有密文；一旦爆破密碼或扣到頻道金鑰，**該頻道全部歷史與未來訊息一次全解**。
- 緩解：密碼強度提示；長期需棘輪式金鑰更換。

### R13. 供應鏈 / APK 散布信任（戰時最弱環節）🔴
- 戰時民眾若靠側載轉傳 APK，敵方散布植入後門的假「Broadcast_v2.apk」即從源頭瓦解。
- 目前無可重現建置、簽章公告或雜湊核對機制供民眾驗證。
- 緩解：公告簽章指紋與 APK 雜湊；reproducible build。

---

## 修補優先序（投報比）

| 風險 | 嚴重度 | 成本 | 狀態 |
|------|--------|------|------|
| R8 一般訊息轉發端限流 | 高 | 低 | ✅ 已實作（FloodGuard） |
| R4 備份外洩（allowBackup） | 高 | 極低 | ✅ 已實作（backup 全排除） |
| R5 官方公鑰為空 | 高 | 低（需資料） | 部署前必填 |
| R4 DB 加密 + panic wipe | 致命 | 中 | ✅ 已實作（SQLCipher + 緊急清除） |
| R9 全域 emergency 配額 | 中 | 低 | 部分（一般已堵，emergency 開） |
| R2 公鑰可追蹤（金鑰輪換） | 致命 | 中 | ✅ 手動輪換已實作（自動待辦） |
| R1 固定 service ID | 致命 | 中-高 | 難解，需設計 |
| R12 弱密碼 + 無前向保密 | 高 | 高 | 待辦 |
| R13 APK 散布信任 | 高 | 中 | 流程面，待規劃 |

**核心判斷**：假消息可事後澄清，但**被定位、被扣到社交圖無法挽回**——物理層風險（R1/R2/R4）才是戰時真正致命的。當下立即能做且投報比最高者為 **R8 + `allowBackup=false`**，本次優先實作。
