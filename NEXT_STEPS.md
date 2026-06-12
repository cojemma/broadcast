# Next Steps (Post-MVP)

These features were identified during planning for the "no-network / disaster / wartime civilian broadcast" use case, but are deferred past the initial implementation phases to keep the MVP scope manageable.

## Threat Model (confirmed 2026-06-12)

The adversary is assumed to be able to:

1. **Join the mesh as a node** — read all public traffic, enumerate users, inject fake messages.
2. **Detect RF emissions** — locate users via BLE/Wi-Fi direction finding. This is an inherent limitation of Nearby Connections; mitigations are partial (low-power mode, manual radio off), not complete.
3. **Seize and inspect devices** — read local storage, backups, and key material.

Confirmed design decisions:

- **Official pre-provisioned public keys** for trusted broadcast sources (anti-impersonation for "government announcement" style channels).
- **Rotatable user identity** (extends item 1 below) — balance anonymity against TOFU continuity.
- **Device-seizure protections are recorded here but NOT scheduled yet** (see item 7).

## 1. Anonymous / Disposable Identity Reset & Rotation — ✅ MANUAL RESET IMPLEMENTED (2026-06-12)

Manual reset is done (Settings → 重設我的身分): `KeyManager.rotateIdentity()` generates a fresh Ed25519 keypair, and `SettingsViewModel.onResetIdentity()` also clears the local TOFU table and chat history so the old public key can't link old/new identity. A confirmation dialog warns that this breaks the TOFU chain and recommends changing nickname too.

**Still open**: periodic/automatic rotation (rotate every N hours or per session) and intra-session unlinkability (the public key is constant within one session, so short-term tracking remains). See SECURITY_RISKS R2.

### Original notes

- Allow a user to discard their current Ed25519 device identity and generate a new keypair from the Settings screen.
- Use case: if a device is confiscated or compromised, the user can "burn" their identity so future messages can't be linked to past activity.
- **Extension (confirmed)**: beyond manual reset, support periodic/manual key rotation as the default posture. A permanent public key attached to every message is a stable global identifier — an adversary node inside the mesh can track one user across locations and count active users. Rotation bounds that linkability window.
- UX implications:
  - Must clearly warn the user that this breaks the Trust-On-First-Use (TOFU) chain — other devices will see the same nickname suddenly using a new key, which will trigger a "possible impersonation" warning on their end.
  - Consider whether old `TrustedIdentityEntity` records for this device's own nickname should be purged locally on reset.
  - Possibly pair with a nickname change recommendation at the same time.

## 2. Low-Power / Battery-Saver Mesh Mode

- When battery is low (e.g. below a configurable threshold, like 15-20%), automatically reduce Nearby Connections advertising/discovery frequency to extend device runtime.
- In this mode:
  - Still accept incoming connections and relay messages (especially `priority == 1` / emergency messages).
  - Reduce or pause active discovery cycles (the energy-expensive side of Nearby Connections).
  - Surface the mode state in the persistent foreground service notification ("Low power mode — limited relay").
- Needs testing on real devices to characterize actual battery impact of P2P_CLUSTER advertising/discovery before tuning thresholds/intervals.
- **RF-exposure note**: reducing advertising also reduces RF detectability. Consider exposing a manual "quiet mode" (receive/relay only, no active discovery) independent of battery level, for users in RF-surveilled areas.

## 3. Message Signing Must Be Wired End-to-End — ✅ IMPLEMENTED (2026-06-12)

- Canonical signing payload: `crypto/SigningPayload.kt` (domain-separated, length-prefixed; covers id, channelId, nickname, sender public key, timestamp, priority, content).
- Wire format: `mesh/WireMessage.kt` (versioned, size-bounded, forward-compatible decode).
- Send side signs in `MessageRepositoryImpl.sendMessage`; `MessageEntity` gained `signature` + `isOfficial` (DB migration 1→2).
- Receive side: `mesh/IncomingMessageProcessor.kt` — structural bounds → timestamp window (+10 min skew / −7 d age, matching retention so dedup outlives acceptance) → id dedup → Ed25519 verify → official/impersonation checks → per-key emergency rate limit → TOFU → insert.
- Unit tests (20) cover canonical-encoding ambiguity, replay, forged signature, timestamp window, impersonation, TOFU first-key-wins, and emergency flood limiting.
- **Remaining**: Phase 2 mesh layer must feed received frames into `IncomingMessageProcessor.process()` (exposed on `BroadcastApplication`) and relay `Accepted(shouldRelay = true)` results; outbound `WireMessage` hand-off in `sendMessage` is still a TODO.

## 4. Pre-Provisioned Official Public Keys (confirmed decision) — partially implemented

- `crypto/OfficialKeys.kt`: official senders resolved by exact public key; reserved nicknames with non-official keys are rejected inbound (`OFFICIAL_IMPERSONATION`) and blocked outbound (`SendResult.ReservedNickname`); official messages get a "✓ 官方" badge and skip TOFU. `OfficialKeys.BUNDLED` is empty — real keys must be provisioned before deployment.

- Bundle official broadcast-source public keys in the app (or load via signed update), so official announcements verify against a known key instead of TOFU.
- Official messages get a distinct verified badge in the UI; an unverifiable message claiming an official nickname is flagged or rejected.
- This closes the **nickname squatting** hole: TOFU keys trust on `nickname`, so an adversary who claims "政府公告" first wins the trust record. Pre-provisioned keys make squatting impossible for official sources; ordinary users remain TOFU.
- Consider key rollover: ship multiple official keys and/or a cross-signing scheme so a compromised official key can be retired.

## 5. Emergency-Priority Flood Protection — partially implemented

- ✅ Per-sender (per-public-key) sliding-window limit on inbound emergency messages, enforced in `IncomingMessageProcessor` *after* signature verification (so an attacker can't spend a victim's quota by spoofing their key). LRU-bounded key tracking caps memory against fresh-key minting. Official keys are exempt. (`util/PerKeyRateLimiter.kt`)
- Still open:
  - Relay-side global quota / token bucket for emergency traffic overall (per-key limit bounds each key, not the aggregate across many minted keys).
  - Optionally restrict the "verified emergency" UI treatment to official keys (item 4).

## 6. Signed Community Flagging (non-blocking crowd moderation)

- Any user can issue a **signed flag** ("I believe this message is disinformation") referencing a message `id`; flags propagate over the mesh like ordinary messages.
- Messages are **never blocked or delayed** by flags — they relay normally, but the UI shows "⚠ flagged as suspicious by N users".
- Abuse resistance:
  - Flags are bound to the flagger's public key; enforce a per-key flag quota/rate limit at relay time.
  - Flags only affect display, never propagation, so adversarial mass-flagging of real messages has bounded damage.
  - Flag counts dedup by flagger key (one key = one flag per message), so spamming flags from one identity does nothing. Note: identity rotation (item 1) enables Sybil flagging — N rotated keys = N flags; accept as bounded-damage, or weight flags from longer-lived TOFU identities higher.
- **Rejected alternative (for the record)**: gating relay on human verification after a random number of hops. Rejected because (a) the randomly selected verifier may be an adversary node, handing the enemy a legitimized censorship lever; (b) ordinary users cannot verify truth, only plausibility; (c) human-in-the-loop delay is unacceptable for emergency propagation; (d) flooding routes around any single gated path, so it adds little; (e) hop counts mutate per hop, cannot be origin-signed, and are therefore spoofable.
- Division of labor: official keys (item 4) cover trusted sources, relay-time rate limits (item 5) cover floods, flags cover crowd reputation for civilian messages.

## 7. Device-Seizure Data Protection — ✅ CORE IMPLEMENTED (2026-06-12)

The adversary can seize and inspect devices. Core protections are now in place (see SECURITY_RISKS R4):

- ✅ **Encrypted Room database**: SQLCipher via `SupportOpenHelperFactory`. The 32-byte passphrase is random, wrapped by a Tink AEAD keyset under an Android Keystore master key (`DatabaseKeyProvider`), so it never sits on disk in plaintext.
- ✅ **Backups disabled**: `allowBackup="false"` + `dataExtractionRules` exclude everything from cloud backup and device transfer.
- ✅ **Panic wipe**: Settings → 緊急清除 → `SecureWipe.panicWipe()` runs `clearApplicationUserData()`, erasing the encrypted DB, passphrase, channel keys, signing keyset, and all prefs, then kills the process.

Still open:
- **Shorter retention option**: allow users to drop retention from 7 days to e.g. 24 h in hostile settings.
- **App discoverability**: the foreground notification and app label make usage obvious on inspection; evaluate whether disguise/cloaking is in scope (significant effort, often fragile).
- **Surprise-seizure gap**: panic wipe requires the user to trigger it; a device grabbed unlocked-and-open is not protected. Consider a duress PIN or auto-wipe-on-failed-unlock if in scope.

## Known Platform Limitations (accepted risks)

- **RF detectability**: Nearby Connections necessarily emits BLE/Wi-Fi signals; a capable adversary with direction-finding gear can locate active devices. Application-layer mitigation is limited to reducing emission frequency (items 2, quiet mode). Document this clearly to users.
- **Fingerprintable service ID**: the Nearby service ID identifies "a device running this app". Rotating it breaks interoperability between app versions; treat as accepted unless a rotation scheme is designed.
- **Google Play Services dependency**: Nearby Connections requires Play Services. If service blockage becomes part of the threat model, a native BLE / Wi-Fi Direct transport would be a major rework — currently out of scope.
- **Traffic analysis**: without cover traffic/padding, an in-mesh observer can estimate active user counts from message volume. Cover traffic conflicts directly with battery goals; currently accepted.
