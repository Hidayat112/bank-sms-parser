# Bank SMS Parser

An Android-focused React Native prototype that classifies Indian bank SMS messages with a native Kotlin parser. It deliberately favors false negatives over false positives: only completed credit-card transactions are included, and every exclusion carries a specific reason and confidence score.

No SMS permission, inbox access, network parser, server, or runtime LLM is used. The app reads only `samples.json`.

## How to run

Prerequisites: Node 22+, Yarn 1.x, JDK 17, Android Studio/SDK, and an Android emulator or device.

```bash
yarn install
yarn android
```

Metro can be started separately with `yarn start`.

Run Kotlin parser tests:

```bash
cd android
./gradlew testDebugUnitTest
```

Optional JavaScript checks:

```bash
npm run lint
npm test -- --runInBand
```

## Parsing architecture

The React Native layer loads `samples.json`, extracts each `text`, and calls `NativeModules.SmsParser.parseSms`. `SmsParserModule.kt` validates the array, executes parsing on a dedicated background executor, preserves input order, and maps Kotlin models directly to React Native maps.

The core is pure Kotlin/JVM:

```text
samples.json
    → TypeScript native wrapper
    → SmsParserModule
    → AndroidParserConfigLoader
    → BankSmsParser
        → normalization and malformed validation
        → ordered hard exclusions
        → completed-event and credit-instrument gates
        → product-first issuer resolution
        → amount/currency/card/merchant/date/type extraction
        → confidence gate
    → ParsedResult[]
    → summary, rows, detail modal
```

`BankSmsParser.kt` has no Android or React Native imports, so it is directly unit-testable. Android-specific `AndroidParserConfigLoader.kt` loads and compiles the versioned `android/app/src/main/assets/parser_config.json`; the same structure is mirrored in `ParserConfig.DEFAULT` for JVM-side tests.

Exclusion logic is separated from extraction logic by pipeline stage. Structural exclusions run first against the full SMS body, before any inclusion logic. Only if an SMS survives that stage does the parser strip advisory suffixes and attempt issuer resolution, transaction-type detection, and field extraction. That split matters for messages like account transfers that end with “block CC” support text.

Bank detection reads the SMS body, not sender ID. Product rules run before bank-name aliases so co-branded/fintech wording is resolved correctly: `Edge Federal` / `Jupiter` resolves to `Federal Bank`, and `BOBCARD One` resolves to `BOBCARD / Bank of Baroda`.

Config lives in `android/app/src/main/assets/parser_config.json` and is loaded into Kotlin data classes. To add a new bank, add a canonical body alias under `banks`. To add a co-branded card, add a `products` entry with an `issuer` and one or more body patterns. To add a new exclusion, add an `exclusions` entry whose `reason` matches `ExcludeReason` and whose `patterns` capture the structure of that message family. This keeps parser orchestration stable while the rule catalog grows.

I structured it this way so the parser remains explainable in a walkthrough: rule precedence is explicit, the bridge stays dumb, and new banks or message families can be added without rewriting the parser core.

## Confidence scoring

Eligibility and confidence are separate. A hard exclusion can never be overcome by a high extraction score.

- Explicit credit-card or product evidence starts high at `0.94`.
- A known-bank generic card template starts lower at `0.72`.
- Missing card suffix, merchant, or date reduces confidence.
- Missing issuer, unsupported instrument, invalid amount grouping, or a score below `0.60` fails closed.
- Clearly malformed input returns `MALFORMED_SMS` at `0.10`.
- Clear exclusions use high confidence because confidence describes certainty in the decision, not the probability that a transaction exists.

Amounts require a nearby currency token and valid Indian or Western grouping. Currency is never assumed. Dates that cannot be parsed safely are returned as `null`; otherwise they are normalized to ISO `YYYY-MM-DD`.

## Samples you struggled with

**Sample 1** includes “block CC” but the actual event says money was sent from an HDFC bank account. Treating any `CC` token as positive evidence would create a false positive, so the account-transfer structure must win.

**Samples 5 and 22** say “Axis Bank Card,” not “Credit Card.” I included these narrowly because both use a completed bank-card-spend template, include a masked card and merchant, have no account/UPI/debit evidence, and sample 22 is the visible foreign-currency case. They receive lower confidence than explicit credit-card templates.

**Sample 17** describes a prior spend being converted to EMI. Counting it as a fresh transaction would double-count the original purchase, so it needs an exclusion that fires before inclusion.

**Sample 19** says money was received toward a credit card. That is a bill payment, not a merchant credit or refund.

**Sample 25** has invalid numeric grouping (`2,4`) and therefore should fail safely as `MALFORMED_SMS`.

## Testing

`BankSmsParserTest.kt` covers the full visible-sample decision split and the minimum parser behaviors the assignment calls out:

- clear credit-card spend
- debit-card exclusion
- OTP exclusion
- UPI/savings-account exclusion
- fintech/co-branded issuer attribution
- refund
- foreign-currency transaction
- malformed SMS

There are also named tests for support-footer confusion, generic-card reduced confidence, and unknown generic-card fail-closed behavior to reduce overfitting to the visible 25 messages.

## What I would do with a full week

- Split extractors and rule engines into smaller classes with per-rule trace output.
- Add JSON schema validation and conflict detection for aliases and regexes.
- Add property-based tests for amount grouping, punctuation, casing, and adversarial phrase mutations.
- Support more issuer aliases, Indian languages/transliteration, currencies, and ambiguous date formats.
- Improve merchant cleanup with configured stop words and bank-template strategies.
- Add parser telemetry that records only anonymous rule IDs and never raw SMS.
- Benchmark a large corpus, calibrate confidence empirically, and version fixture expectations.
- Add accessibility/UI tests and a production migration strategy for persisted parse versions.

## Production Android design note

A production version starts with policy, not code. `READ_SMS` and `RECEIVE_SMS` are dangerous permissions, and Google Play restricts SMS access to apps whose core approved functionality qualifies or that act as the default SMS handler. Credit-card optimisation is not automatically eligible. Before building inbox access, I would obtain a Play policy determination and design a fallback such as user-forwarded messages, bank-notification access where policy allows, statement import, or a user-initiated document flow. The permission screen would explain the exact local benefit, data retention, and that denial leaves manual import available. It would ask only at the moment the user enables automatic parsing and respect permanent denial without repeatedly prompting.

If approved, the initial import would query only required columns from `Telephony.Sms`, in bounded pages, after explicit consent. Each row would be processed locally. Room would store the provider `_id`, received timestamp, normalized-content hash, parser version, and result—not necessarily the raw body. A transaction identity derived from issuer, card suffix, amount, timestamp, and reference number would prevent duplicates when providers re-index rows or the same alert appears twice. A persisted high-water mark plus a small overlap window would support incremental reads while the content hash keeps retries idempotent.

For a notification inside 30 seconds, a manifest-declared `BroadcastReceiver` for an approved SMS-delivery broadcast is the primary path. Android may create the app process to deliver the broadcast even when no activity is open; the receiver must do minimal work, hand the body to the on-device Kotlin parser, persist atomically, and post the recommendation notification promptly. It must not perform network parsing. `ContentObserver` is useful while the process is alive and can cover provider changes, but it is not a dependable wake-up mechanism after process death. WorkManager is the durable reconciliation path for missed or incomplete work, retries, reboot recovery, and periodic incremental scans; periodic work cannot guarantee a 30-second deadline. Expedited one-time work may help after receipt but is quota-limited, so the receiver path must remain fast enough itself or use a narrowly justified foreground service where current Android restrictions permit it.

Process death is expected. Receiver work is idempotent, database writes are transactional, and unfinished work is represented as durable state. A boot/package-replaced receiver schedules reconciliation. Backoff handles transient storage failures. If background execution is delayed, the app catches up later and labels recommendations with the actual transaction time rather than pretending they were real-time.

Indian OEM behavior needs explicit handling. Xiaomi MIUI/HyperOS, Realme, OPPO ColorOS, Vivo FuntouchOS, and OnePlus OxygenOS may add autostart controls, aggressive battery managers, background freezing, and task-clearing behavior on top of Doze, app standby buckets, and Android battery optimisation. No implementation can honestly guarantee 30 seconds when a user or OEM has force-stopped or frozen the app. The settings screen would run non-invasive health checks: permission state, battery-optimisation exemption state, recent receiver heartbeat, notification permission, and reconciliation freshness. Only after detecting a problem would it show device-specific, version-aware steps for Autostart/Auto-launch, “Allow background activity,” battery mode, and notification channels. It would explain the battery/privacy trade-off, deep-link to official settings where possible, avoid dark patterns, and provide a “test with sample alert” diagnostic.

Privacy remains local-first: encrypt sensitive persisted fields, never log SMS bodies, minimize retention, expose delete/export controls, and keep parsing functional offline. Any future analytics would contain parser version and anonymous reason codes only, with explicit consent. The app would display when real-time reliability is degraded and recover through WorkManager reconciliation rather than silently claiming coverage.

## AI tool usage

I used Cursor to help scaffold parts of the React Native and Kotlin structure, and to compare alternative parser approaches before settling on the final rule pipeline. Prompts that worked well were specific and adversarial: asking for false-positive-safe exclusion ordering, co-branded issuer resolution, and concrete sample-by-sample reasoning. Vague prompts like “write a bank SMS parser” mostly produced shallow regex suggestions and had to be refined.

AI helped with the initial bridge/module scaffold, parser skeleton, and some first-pass regex ideas. I rewrote the exclusion taxonomy, ordered precedence, confidence behavior, config layout, Kotlin tests, UI wording, and README explanations to make the implementation explainable and consistent with the assignment. I manually verified the visible-sample policy, sample 1 footer trap, samples 5 and 22 generic-card ambiguity, fintech issuer attribution, malformed amount handling, bridge output shape, and the policy/privacy claims in the production note.

## Known limitations

- The parser intentionally handles English-like message templates represented by this assignment.
- Merchant extraction is heuristic and may omit location suffixes or over-capture surrounding text.
- Generic-card inclusions are intentionally narrow and receive lower confidence.
- Sender IDs are not consumed, by design.
- No actual SMS permission or production background component is implemented.

## Screen recording

The local demo is at [`demo/bank-sms-parser-demo.mp4`](demo/bank-sms-parser-demo.mp4). Before submission, this should be uploaded and replaced with the public recording URL requested by the assignment.
