# Broadcast - Android Mesh 廣播聊天 App

## 本機建置(2026-06-12 驗證通過)

- `local.properties` 已指向 `~/Library/Android/sdk`(platform 35);gradle wrapper 8.14.5 已建立
- JDK 用 Android Studio JBR 21(系統 JDK 26 與 Gradle 8 不相容)
- 此網路有 Cato Networks TLS inspection,JVM 不信任其 CA;CLI 建置需帶 truststore(內容 = JDK 預設 CA + Cato root):

```sh
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew :app:assembleDebug :app:testDebugUnitTest \
  -Djavax.net.ssl.trustStore=/tmp/broadcast-core-verify/verify-truststore -Djavax.net.ssl.trustStorePassword=changeit
```

- truststore 在 /tmp,重開機後需重建(從 JDK cacerts 複製 + `keytool -importcert` 匯入 Cato root);或改用 Android Studio 內建置(IDE 自行處理)
- 最後一次建置結果:`assembleDebug` ✅(app-debug.apk, 12MB)、`testDebugUnitTest` ✅ 30/30

## 進度狀態(2026-06-12)

- **Phase 1 骨架**:✅ 完成
- **Phase 2 Nearby 單跳**:🟡 程式碼完成(`WireMessage` wire 格式+簽章、`NearbyMeshManager`、簡易權限對話框)— **待 2 台實機驗證**
- **Phase 3 Mesh flooding**:🟡 程式碼完成(`SeenMessageCache`、`MeshEngine` TTL/dedup/轉發)— JVM 單元測試 30/30 通過,**待 3+ 台實機驗證**
- **Phase 4 私密頻道/TOFU/緊急**:✅ 程式碼完成 — `ChannelKeyDerivation`(PBKDF2 100k + AES-256-GCM,channelId 綁定為 GCM AAD 防跨頻道重放)、`ChannelCrypto`(派生金鑰以 Keystore 包裹的 Tink AEAD 加密存放)、`ChannelsScreen` 建立/加入/切換/離開頻道;無金鑰裝置照常轉發密文。另含超出原計畫的官方公鑰、emergency per-key 限流、重放防護(見 NEXT_STEPS #3-#5)— **待 2-3 台實機驗證**
- **Phase 5 Foreground Service/權限引導**:✅ 程式碼完成 — `MeshForegroundService`+`MeshSessionState`+保留策略+防洪水+完整 `PermissionOnboardingScreen`(逐項說明權限用途,授權後自動啟動 mesh 服務)— **待不同 API 版本實機驗證**
- 單元測試:40/40 通過;`assembleDebug` 建置成功
- 與計畫的差異:`MeshPayload` 實作名為 `WireMessage`(多 `v` 版本欄位);接收驗證集中在 `IncomingMessageProcessor`(MeshEngine 委派給它);`isEncrypted` 納入簽章範圍(原計畫僅排除 signature/ttl,實作一致)

## Context

從零開始建立一個 Android app:利用手機內建的 Bluetooth/Wi-Fi(透過 Google Nearby Connections API)讓裝有此 app 的手機之間,在沒有網路/伺服器的情況下互相發現、連線並廣播文字訊息。透過 multi-hop mesh flooding,訊息可在裝置間接力傳遞,擴大實際可達範圍。目前目錄為空,將建立全新 Kotlin + Jetpack Compose 原生 Android 專案。

## 已確認需求(經 grill-me 訪談)

1. **平台**:Android only
2. **連線技術**:Google Nearby Connections API,`Strategy.P2P_CLUSTER`(自動在 BLE/Bluetooth Classic/Wi-Fi Direct 間切換)
3. **訊息傳播**:Multi-hop mesh flooding
   - 每則訊息有唯一 UUID
   - 裝置維護「已見過訊息 ID」cache,過期時間 10 分鐘
   - 訊息攜帶 TTL(預設 5,可在設定中調整 1-10);收到後 TTL-1,若 >0 則轉發給所有已連線鄰居(排除來源)
   - 超過 1 小時(以原始 timestamp 計算)的訊息不再轉發,但仍正常顯示
4. **訊息模型**:單一公開廣播頻道(類似群組聊天),純文字,顯示暱稱+內容+時間。無私訊、無多頻道。
5. **背景運作**:Foreground Service 持續維持 Nearby Connections 連線與轉發,通知列顯示常駐通知。需處理 Android 12+ 藍牙權限(BLUETOOTH_SCAN/ADVERTISE/CONNECT)+ ACCESS_FINE_LOCATION + Android 13+ 的 NEARBY_WIFI_DEVICES/POST_NOTIFICATIONS。
6. **技術棧**:Kotlin + Jetpack Compose(原生 Android,無跨平台框架)
7. **持久化**:Room 資料庫儲存訊息歷史,保留策略:最近 7 天 或 最近 500 則(以先達到者為準)
8. **Mesh 參數**:TTL 預設 5(可調 1-10)、seen-cache 過期 10 分鐘、訊息超過 1 小時不再轉發
9. **UI 畫面**(4 個):
   - 聊天室主畫面:訊息列表(暱稱+內容+時間)+ 輸入框 + 發送按鈕 + 頂部顯示已連線裝置數 + 頻道切換
   - 頻道管理畫面:顯示公開頻道 + 已加入的私密頻道清單,可建立/加入新私密頻道(輸入名稱+密碼)
   - 設定畫面:暱稱、TTL 調整、清除歷史、Foreground Service 開關、查看本機身份指紋
   - 權限引導畫面(首次啟動):逐步引導開啟藍牙/定位/Nearby Wi-Fi 等權限並說明原因
10. **防濫用機制**(2026-06-12 威脅模型修訂):訊息長度上限 280 字、發送頻率限制(每 3 秒最多 1 則,緊急訊息不受限),UI 層 + Repository 層雙重防護
    - **接收/轉發端 per-key 緊急訊息限流**:非官方 key 的 `priority == 1` 訊息,每個(已驗章的)公鑰每 10 分鐘最多 3 則,超過直接拒收不轉發(`PerKeyRateLimiter`,LRU 上限防新 key 灌爆記憶體;官方 key 豁免)。防止敵方節點以緊急訊息洪水攻擊整個 mesh — 此規則**覆蓋**舊版「轉發訊息不受限」的描述
11. **加密模型(雙模式)**:
    - **公開頻道**(`channelId = "public"`):訊息內容不加密,任何裝有此 app 的裝置皆可讀取,適合大眾緊急廣播(警示/求救)
    - **私密頻道**:使用者輸入頻道名稱+密碼,本機以密碼透過 KDF(PBKDF2/Argon2)派生 AES-256-GCM 對稱金鑰,訊息內容以此金鑰加密。沒有該密碼的裝置仍可轉發加密 payload(維持 mesh 中繼),但無法解密顯示內容
12. **身份驗證(裝置金鑰對 + TOFU + 官方公鑰)**(2026-06-12 威脅模型修訂):
    - 每台裝置首次啟動時在本機產生 Ed25519 金鑰對(使用 Tink,私鑰存於 Android Keystore 保護的 keyset)
    - 每則訊息以裝置私鑰簽署(canonical payload 見 `SigningPayload`,涵蓋除 signature/ttl 外所有欄位),訊息攜帶公鑰
    - **官方公鑰(預置)**:app 內建官方廣播來源公鑰(`OfficialKeys`)。官方身分以 key 判定、不走 TOFU;官方訊息顯示「✓ 官方」徽章。官方保留暱稱 + 非官方 key 的訊息 → **直接拒收,不顯示不轉發**(`OFFICIAL_IMPERSONATION`),本機也禁止選用保留暱稱發送 — 此規則對保留暱稱**覆蓋**下一條的「仍顯示與轉發」行為
    - 一般暱稱維持 TOFU:第一次看到「暱稱 → 公鑰指紋」即記錄(首 key 優先,不被覆寫);同一暱稱之後用不同金鑰 → UI 顯示「⚠️ 身份可能被冒充」警示,但訊息仍正常顯示與轉發
    - 簽名驗證失敗的訊息直接丟棄,不顯示也不轉發
    - **重放防護**:訊息 id 去重(DB PK + seen-cache)+ 時間窗 — timestamp 晚於現在 10 分鐘以上或早於 7 天(與保留期一致)→ 整則拒收
13. **緊急訊息優先級**:
    - 發送時可標記「🆘 緊急」,訊息攜帶 `priority` 欄位
    - UI 以醒目樣式(紅色 banner)顯示緊急訊息
    - 緊急訊息不受**本機發送**頻率限制(3 秒一則的限制不適用);但受接收端 per-key 限流約束(見 #10,防洪水攻擊,官方 key 豁免)
14. **其他戰時情境功能(列入 NEXT_STEPS.md,不在本次 MVP 範圍)**:匿名/可拋式身份重設、低功耗模式(詳見 `NEXT_STEPS.md`)

## 專案結構

Single-module app,package root: `com.broadcast.app`

```
broadcast/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle/libs.versions.toml
└── app/
    ├── build.gradle.kts
    └── src/main/
        ├── AndroidManifest.xml
        ├── kotlin/com/broadcast/app/
        │   ├── BroadcastApplication.kt
        │   ├── data/
        │   │   ├── local/
        │   │   │   ├── AppDatabase.kt
        │   │   │   ├── MessageDao.kt
        │   │   │   ├── MessageEntity.kt
        │   │   │   ├── ChannelDao.kt
        │   │   │   ├── ChannelEntity.kt
        │   │   │   ├── TrustedIdentityDao.kt
        │   │   │   └── TrustedIdentityEntity.kt
        │   │   ├── prefs/
        │   │   │   ├── SettingsDataStore.kt
        │   │   │   └── UserPreferences.kt
        │   │   └── repository/
        │   │       ├── MessageRepository.kt
        │   │       └── MessageRepositoryImpl.kt
        │   ├── crypto/
        │   │   ├── KeyManager.kt
        │   │   ├── ChannelCrypto.kt
        │   │   └── TrustStore.kt
        │   ├── mesh/
        │   │   ├── NearbyMeshManager.kt
        │   │   ├── MeshPayload.kt
        │   │   ├── SeenMessageCache.kt
        │   │   ├── MeshEngine.kt
        │   │   └── PeerConnectionState.kt
        │   ├── service/
        │   │   ├── MeshForegroundService.kt
        │   │   └── MeshSessionState.kt
        │   ├── permissions/
        │   │   ├── PermissionManager.kt
        │   │   └── RequiredPermissions.kt
        │   ├── ui/
        │   │   ├── MainActivity.kt
        │   │   ├── navigation/AppNavHost.kt
        │   │   ├── chat/{ChatScreen,ChatViewModel,ChatUiState}.kt
        │   │   ├── channels/{ChannelsScreen,ChannelsViewModel,ChannelsUiState}.kt
        │   │   ├── settings/{SettingsScreen,SettingsViewModel,SettingsUiState}.kt
        │   │   ├── onboarding/{PermissionOnboardingScreen,PermissionOnboardingViewModel}.kt
        │   │   └── theme/{Theme,Color,Type}.kt
        │   └── util/
        │       ├── RateLimiter.kt
        │       └── IdGenerator.kt
        └── res/...
```

## 架構分層

```
UI (Compose) -> ViewModel -> MessageRepository (single source of truth)
                                  |--> Room (AppDatabase/MessageDao) - 訊息歷史
                                  |--> MeshSessionState singleton -> MeshEngine (in Foreground Service)
                                                                          |--> SeenMessageCache (dedup)
                                                                          |--> NearbyMeshManager (Nearby Connections SDK)
```

- `MeshForegroundService` 擁有 `NearbyMeshManager` + `MeshEngine` + `SeenMessageCache` 的生命週期
- `MeshSessionState`(singleton)暴露 `connectedPeerCount: StateFlow<Int>`、`isServiceRunning: StateFlow<Boolean>`、`meshEngine: MeshEngine?`,供 UI 觀察與發送訊息使用,不需 AIDL/Binder
- `MessageRepository.sendMessage()` 經過長度/頻率檢查後,呼叫 `MeshSessionState.meshEngine?.originateMessage(...)`,並寫入 Room

## 核心資料模型

**MessageEntity (Room)**:`id(UUID,PK)`, `channelId`, `senderNickname`, `senderPublicKey`, `content`(已解密的明文,私密頻道若無金鑰則存 null/佔位), `timestamp`, `receivedAt`, `isOwnMessage`, `priority`(0=normal,1=emergency), `trustWarning`(Boolean,TOFU 指紋不符時為 true)。`id` 為 PK + `OnConflictStrategy.IGNORE` 天然防重複插入。

**ChannelEntity (Room)**:`channelId(PK)`, `displayName`, `type`(PUBLIC/PRIVATE), `joinedAt`。私密頻道的對稱金鑰**不存入 Room**,改由 `ChannelCrypto` 透過 Tink keyset(EncryptedSharedPreferences 機制)依 `channelId` 儲存派生金鑰,降低資料庫匯出時的金鑰外洩風險。

**TrustedIdentityEntity (Room)**:`nickname(PK 之一)`, `publicKeyFingerprint`, `firstSeenAt` — TOFU 記錄表,複合鍵 `(nickname)` 對應目前信任的指紋。

**MeshPayload(wire format, kotlinx.serialization JSON)**:
```kotlin
@Serializable
data class MeshPayload(
    val id: String,
    val channelId: String,        // "public" 或私密頻道 id(由頻道名稱 hash 產生)
    val senderNickname: String,
    val senderPublicKey: String,  // base64 Ed25519 公鑰
    val content: String,          // 公開頻道:明文;私密頻道:base64 AES-GCM ciphertext
    val isEncrypted: Boolean,
    val timestamp: Long,
    val ttl: Int,
    val priority: Int,             // 0=normal, 1=emergency
    val signature: String          // base64 Ed25519 簽名,涵蓋除 signature/ttl 外的所有欄位
)
```

**保留策略**:每次插入後(每 ~20 則)執行 `deleteOlderThan(now - 7days)` 與 `trimToLimit(500)`(以頻道分別計算或全域計算皆可,MVP 採全域)。

## 安全架構(加密 / 身份驗證)

### KeyManager.kt
- App 首次啟動時,使用 **Google Tink**(`androidx.security` / `com.google.crypto.tink`)產生本機 Ed25519 簽名金鑰對,keyset 透過 Android Keystore 包裹後存於 app 私有儲存
- 提供 `sign(bytes): ByteArray`、`verify(publicKey, bytes, signature): Boolean`、`publicKeyBase64(): String`、`fingerprint(): String`(公鑰 SHA-256 前 8 bytes,顯示於設定頁供使用者核對)

### ChannelCrypto.kt
- 建立/加入私密頻道時,使用者輸入「頻道名稱」+「密碼」
- `channelId = SHA-256(channelName)` 的 hex 前綴(公開、可在 mesh 中作為路由識別,不含密碼資訊)
- 對稱金鑰 = `PBKDF2WithHmacSHA256(password, salt = channelName, iterations = 100_000, 256-bit)`,派生後存入 Tink AEAD keyset(本機,不上傳不轉發)
- `encrypt(channelId, plaintext): ByteArray`(AES-256-GCM)/ `decrypt(channelId, ciphertext): ByteArray?`(無金鑰回傳 null)

### TrustStore.kt(TOFU)
- `checkAndRecord(nickname, publicKeyFingerprint): TrustResult`:
  - 若 `nickname` 未出現過 → 寫入 `TrustedIdentityEntity`,回傳 `TRUSTED`
  - 若 `nickname` 已出現且指紋相同 → `TRUSTED`
  - 若 `nickname` 已出現但指紋不同 → 回傳 `MISMATCH`(不阻擋訊息,但 `MessageEntity.trustWarning = true`,UI 顯示警示)

## Mesh Flooding 邏輯(MeshEngine.kt)

`handleIncomingFrame(rawBytes, fromEndpointId)`(2026-06-12 修訂,實作為 `MeshEngine` + `IncomingMessageProcessor`):
1. 解析為 `WireMessage`(欄位邊界檢查,4KB frame 上限);失敗 → 丟棄
2. 若 `seenCache.hasSeen(id)` → 丟棄(flood echo 不重複驗章)
3. `IncomingMessageProcessor` 驗證管線:時間窗(+10 分/−7 天)→ DB id 去重 → **以 `publicKey` 驗證 `signature`,失敗 → 直接丟棄,不顯示不轉發** → 官方 key/保留暱稱冒充檢查(冒充 → 拒收)→ 非官方緊急訊息 per-key 限流 → TOFU 檢查取得 `trustWarning` → 寫入 Room
4. **通過驗證後才** `seenCache.markSeen(id)` — 未驗證的 id 不入 cache,防止偽造 frame 預先毒化 cache 壓制同 id 真訊息
5. 若 `payload.isEncrypted`(Phase 4):以 `ChannelCrypto.decrypt(channelId, content)` 嘗試解密;成功則顯示明文,失敗(無金鑰)則仍寫入 Room 但內容顯示為「🔒 已加密(無金鑰)」
6. 若 `now - timestamp <= 1hr` 且 `ttl - 1 > 0` → 轉發 `payload.copy(ttl = ttl-1)` 給除來源外的所有已連線端點(轉發**不需要**解密成功,加密 payload 原樣中繼)

`originateMessage(content, nickname, ttl, channelId, priority)`:
1. 若 `channelId` 對應私密頻道且本機有金鑰 → `ChannelCrypto.encrypt(channelId, content)`,`isEncrypted = true`;否則(公開頻道)`isEncrypted = false`
2. 建立 `MeshPayload`(新 UUID,`senderPublicKey = KeyManager.publicKeyBase64()`)
3. 以 `KeyManager.sign(...)` 簽署,填入 `signature`
4. `markSeen` → `onMessageAccepted`(寫入明文版本到 Room,自己一定有金鑰)→ `transport.send(...)`

`NearbyMeshManager` 實作 `NearbyTransport` 介面,包裝 `ConnectionsClient`(`Strategy.P2P_CLUSTER`,同時 advertise + discover,自動接受連線)。

## Foreground Service

- `MeshForegroundService`:`onCreate` 建立 mesh 元件並註冊到 `MeshSessionState`;`onStartCommand` 呼叫 `startForeground()`(通知顯示連線裝置數),啟動 advertising/discovery;`onDestroy` 停止並清理。
- Foreground service type: `connectedDevice`(Android 14+ 需要)

## 權限處理(Android 12+)

`RequiredPermissions.kt` 依 SDK 版本回傳對應清單:
- API ≤30: `BLUETOOTH`, `BLUETOOTH_ADMIN`
- API ≥31: `BLUETOOTH_SCAN`, `BLUETOOTH_ADVERTISE`, `BLUETOOTH_CONNECT`
- 所有版本:`ACCESS_FINE_LOCATION`(MVP 階段不設 `neverForLocation`,確保 discovery 穩定性)
- API ≥33: `NEARBY_WIFI_DEVICES`, `POST_NOTIFICATIONS`

`PermissionOnboardingScreen` 以卡片逐步說明各權限用途,使用 `RequestMultiplePermissions`,並檢查藍牙/定位系統開關狀態。

## AndroidManifest 重點

- 上述所有權限
- `<service android:name=".service.MeshForegroundService" android:foregroundServiceType="connectedDevice" android:exported="false" />`

## 設定儲存(DataStore)

`UserPreferences(nickname, ttl=5, serviceAutoStart=true)`,獨立於 Room,供 Settings/Chat ViewModel 讀取。

## 防濫用機制

- UI:輸入框限制 280 字 + 字數計數;發送後 3 秒內按鈕 disable(緊急訊息切換開啟時不 disable)
- Repository:`RateLimiter`(`canSend`/`recordSend`,3 秒間隔)+ 長度/空白檢查,僅套用於本機發出的**非緊急**訊息;`priority == 1`(緊急)的訊息跳過本機頻率限制
- 接收/轉發端(2026-06-12 修訂):一般訊息靠 SeenMessageCache 防迴圈 + 簽名驗證防偽造;**非官方 key 的緊急訊息另受 `PerKeyRateLimiter` 限流**(3 則/10 分鐘/key,於簽章驗證之後執行,攻擊者無法偽冒他人 key 消耗其配額),超限直接拒收不轉發

## Build 設定

- Kotlin 2.0.x, AGP 8.5.x, compileSdk/targetSdk 35, minSdk 26
- 依賴:Compose BOM, Room(runtime/ktx/compiler via KSP), DataStore Preferences, `play-services-nearby`, `kotlinx-serialization-json`, `kotlinx-coroutines-android`, `navigation-compose`, `lifecycle-viewmodel-compose`, `com.google.crypto.tink:tink-android`(Ed25519 簽名 + AES-GCM + Keystore-backed keyset)

## 分階段實作順序與驗證

**Phase 1 — 骨架(UI + Room + Settings + 加密身份基礎,無網路)**
- Gradle 專案、Compose theme、`AppNavHost`
- `AppDatabase`/`MessageEntity`(含 channelId/senderPublicKey/priority/trustWarning)/`MessageDao`、`ChannelEntity`/`ChannelDao`、`TrustedIdentityEntity`/`TrustedIdentityDao`、`SettingsDataStore`
- `KeyManager`(首次啟動產生 Ed25519 keypair,設定頁顯示指紋)
- `ChatScreen`(訊息直接寫入 Room,暫無 mesh,先支援公開頻道)、`SettingsScreen`(含本機指紋顯示)
- 驗證:單機執行,訊息顯示、暱稱/TTL 設定持久化、清除歷史功能正常、重啟後指紋不變

**Phase 2 — Nearby Connections 單跳(需 2 台實機)**
- `PermissionManager`/`RequiredPermissions`(先用簡易系統對話框)
- `NearbyMeshManager`(advertise+discover+連線+傳送/接收原始文字,無 TTL/dedup)
- `MeshPayload` 序列化 + Ed25519 簽名/驗證(無加密、單一公開頻道)
- 驗證:兩台實機互傳訊息成功、簽名驗證通過、連線裝置數顯示正確;手動竄改 payload 內容應導致簽名驗證失敗並丟棄

**Phase 3 — Mesh flooding 邏輯(需 3+ 台實機)**
- `SeenMessageCache`、完整 `MeshEngine`(dedup/TTL/轉發/簽名驗證),TTL 由 DataStore 讀取
- 驗證:
  - A-B-C 鏈狀拓樸(A、C 不在彼此範圍內,皆在 B 範圍內):A 發送訊息應透過 B 轉發到 C
  - TTL=1 時 A 的訊息不應到達 C;TTL=5(預設)應可達
  - 重複訊息不被重複顯示
  - seen-cache 10 分鐘過期、超過 1 小時訊息不轉發(可用單元測試搭配可注入 clock)

**Phase 4 — 私密頻道加密 + TOFU 身份驗證 + 緊急訊息**
- `ChannelCrypto`(PBKDF2 派生金鑰 + AES-256-GCM,Tink keyset 儲存)
- `TrustStore`(TOFU 記錄與 mismatch 警示)
- `ChannelsScreen`:建立/加入私密頻道(輸入名稱+密碼)、頻道清單、切換目前頻道
- `ChatScreen` 增加:頻道切換器、🆘 緊急訊息切換開關與紅色 banner 顯示、TOFU mismatch 警示標示
- `MeshEngine` 接上加密/解密與 TOFU 檢查邏輯(見「安全架構」章節)
- 驗證:
  - 兩台裝置加入相同密碼的私密頻道 → 互相可解密顯示;第三台裝置(無密碼)收到訊息但顯示「🔒 已加密」且仍能正常轉發給其他裝置
  - 模擬同暱稱不同金鑰發送訊息 → 收訊裝置顯示 TOFU 警示
  - 標記緊急訊息 → 即使在 3 秒冷卻內仍可連續發送,且 UI 以紅色 banner 顯示

**Phase 5 — Foreground Service + 完整權限引導 + 防洪水收尾**
- `MeshForegroundService` 完整生命週期 + 通知 + `connectedDevice` FGS type
- `MeshSessionState` singleton
- 完整 `PermissionOnboardingScreen`
- `RateLimiter` + 280 字限制(UI + Repository 雙重,緊急訊息例外)
- Room 保留策略(7 天 / 500 則)
- 驗證:
  - 背景測試:雙方 app 切到背景後仍可收發訊息(需留意各廠牌電池優化可能殺死 service,文件中註明需引導使用者關閉電池優化)
  - 在 API 30/31/33/34 等不同版本實機測試權限引導流程
  - 防洪水:快速連發確認被阻擋、超過 280 字確認被截斷/阻擋、緊急訊息可繞過限制
  - 多裝置(3-4台)長時間聊天,確認歷史持久化與保留策略正確運作

## NEXT_STEPS(留待後續迭代,不在本次 MVP 範圍)

詳見專案根目錄 `NEXT_STEPS.md`:
- 匿名/可拋式身份重設(裝置可一鍵產生新金鑰對並捨棄舊身份,UI 需說明會中斷 TOFU 信任鏈)
- 低功耗模式(電量低時自動降低 advertising/discovery 頻率,僅保留接收與緊急訊息轉發能力)

**測試限制**:Nearby Connections 行為需 2+ 台實體 Android 裝置(emulator 不支援藍牙/Wi-Fi Direct)。建議準備至少 3 台裝置做 multi-hop 測試。`MeshEngine`/`SeenMessageCache` 的邏輯可透過注入 `NearbyTransport` mock 在 JVM 上做單元測試。

## 關鍵檔案

- `app/src/main/kotlin/com/broadcast/app/mesh/MeshEngine.kt`
- `app/src/main/kotlin/com/broadcast/app/mesh/NearbyMeshManager.kt`
- `app/src/main/kotlin/com/broadcast/app/service/MeshForegroundService.kt`
- `app/src/main/kotlin/com/broadcast/app/data/repository/MessageRepositoryImpl.kt`
- `app/src/main/AndroidManifest.xml`