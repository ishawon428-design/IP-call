# IP CALL — Dual SIM + SIP/VoIP Android Dialer

Native Kotlin + Jetpack Compose + Material 3 calling application (`com.ipcall.dialer`) combining cellular Dual SIM telephony via Android Telecom with a genuine RFC 3261 multi-account SIP/VoIP engine.

## Architecture (Local-First Clean Architecture + MVVM)
- **No mandatory Firebase or cloud backend** — all SIP accounts, app-owned call history, preferences, blocked numbers, and encrypted recordings stay on-device.
- **Security**:
  - Hardware-backed **Android Keystore AES-256-GCM** (`CredentialCipher`) encrypts SIP passwords, TURN credentials, balance API tokens, and VoIP call recordings.
  - Cloud backup and device transfer explicitly exclude databases, DataStore, and recordings (`backup_rules.xml`, `data_extraction_rules.xml`).
  - **TLS SIP transport** uses strict default system `TrustManager` certificate validation (never disabled).
  - `SecureLogger` scrubs `Authorization`, `Proxy-Authorization`, `password`, tokens, and Digest fields before logging.
- **Dual SIM & Android Telecom**:
  - `SimManager` detects active SIM 1 / SIM 2 cards, carrier names, slots, and numbers (when Android grants permission).
  - `TelecomCallRouter` places calls via `TelecomManager.placeCall` targeting the selected SIM `PhoneAccountHandle`, and always routes emergency numbers through Android's native dialer.
  - `IpCallInCallService` handles cellular incoming/outgoing calls when granted the Default Dialer role (`RoleManager.ROLE_DIALER`).
  - `IpCallConnectionService` integrates self-managed SIP calls with Android Telecom audio focus and Bluetooth routing.
- **SIP/VoIP Engine (`sip/`)**:
  - Modular `SipEngine` interface (`NativeKotlinSipEngine` default implementation; can be swapped with an NDK PJSIP/PJSUA2 build without modifying UI).
  - Real RFC 3261 `REGISTER`, MD5/SHA-256 Digest Auth (`401`/`407`), automatic re-registration, keep-alive, STUN (`RFC 5389`) mapped-address discovery, `OPTIONS` diagnostics, outgoing/incoming `INVITE`, `ACK`, `CANCEL`, `BYE`, Hold/Resume (`re-INVITE`), Blind/Attended Transfer (`REFER`), and SIP `INFO` + RFC 2833 RTP DTMF.
  - **Zero fake registrations**: an account is displayed as **Registered (Green)** only after the real SIP server responds `200 OK`.
  - Real `AudioRecord`/`AudioTrack` **G.711 PCMU/PCMA** RTP media pipeline with AEC, NS, AGC, jitter, and packet-loss tracking.
- **Balance Provider API (`data/remote/BalanceProvider.kt`)**:
  - Supports provider HTTPS REST APIs (Bearer Token, Basic Auth, API Key Header, Query Param) with JSONPath dot-notation extraction, plus SIM USSD balance requests (`TelephonyManager.sendUssdRequest`).
  - Displays `"Balance information unavailable from this provider."` when no API is configured — never invents balances.

## Honest Platform Limitations
1. **Cellular Call Recording**: Android OS restrictions prevent third-party apps from universally recording cellular SIM call audio. Local encrypted recording is supported on VoIP SIP calls only, with explicit participant consent.
2. **Guaranteed Background Incoming Calls**: Reliable delivery of incoming SIP calls when an app is force-stopped or under aggressive OEM battery limits requires a provider-operated push gateway (APNs/FCM) or disabling battery optimization.
3. **Codecs**: The built-in Kotlin RTP engine encodes/decodes G.711 PCMU/PCMA natively. Opus, G.722, GSM, and license-dependent G.729 require adding a custom NDK PJSIP/libopus library build.
4. **Device Testing**: Live SIM calling, carrier USSD, Bluetooth SCO, and real SIP server calls must be verified on physical Android hardware with active SIM cards and valid SIP provider credentials.

## SIP Configuration Guide
1. Open **Settings → SIP Accounts → +**.
2. Enter your Account Name, SIP Username/Extension, Password, Server/Domain, Transport (`UDP`, `TCP`, or `TLS`), and Port (`5060` / `5061`).
3. Optional: Configure STUN server (`stun.l.google.com:19302`), proxy/outbound proxy, caller ID, and codec preferences.
4. Tap **Save & Connect**, then use **Test** to verify a real `SIP 200 OK` response.

## Balance API Integration Guide
In any SIP Account editor under **Balance Provider API**:
- **HTTPS Balance Endpoint URL**: e.g. `https://api.yourprovider.com/v1/account/balance`
- **Auth Type**: `NONE`, `BEARER_TOKEN`, `BASIC_AUTH`, `API_KEY_HEADER`, `QUERY_PARAM`, or `USSD`
- **JSON Paths**: Dot-notation paths such as `data.balance`, `data.currency`, and optional `data.remaining_credit`
