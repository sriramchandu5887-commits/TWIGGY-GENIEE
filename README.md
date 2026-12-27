# Twiggy Genie

AI-powered safe food-ordering Android app built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Firebase Auth (Google Sign-In)**, **Cloud Firestore**, **Firebase AI Logic (Gemini Function Calling)**, and **Room SQLite**.

> Every safety constraint — diet, allergens, restaurant open hours, dish availability, city isolation, single-restaurant cart, 5-minute one-time confirmation tokens, double confirmation above ₹2,000, early cancellation locking, and prompt-injection isolation — is enforced strictly in **code and Firestore security rules**, never only in the AI prompt.

## Architecture

```mermaid
flowchart LR
    U[User / Compose UI] --> A[GenieAgent · Firebase AI Logic]
    U --> E[Explore & Cart Screens]
    A -- "Native Function Calling (8 tools)" --> M[TwiggyMcpTools + Code Guardrails]
    E -- "Same Guardrails" --> M
    M --> C[(Room SQLite Catalog<br/>Restaurants · Dishes · Eval Intents)]
    M --> F[(Cloud Firestore · Per-User Isolated<br/>Profile · Cart · Confirmations · Orders · Chat)]
    F -- "Realtime Snapshot Streams" --> U
    S[OrderSimulator] -- "PLACED → ACCEPTED → PREPARING → OUT_FOR_DELIVERY → DELIVERED" --> F
    S -- "Live Status Events" --> A
    V[EvalRunner · 30 Intents] --> M
```

## Implemented Core Features

- **M1 Auth & Profile**: Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption` + silent `GetGoogleIdOption`), per-user isolated Firestore collections under `/users/{userId}`, editable address, city (6 cities), diet (`veg`, `jain`, `eggetarian`, `nonveg`), allergen chips, and default budget.
- **M2 Commerce Engine**: Deterministic search across city, cuisine, diet, price, rating, spice level (0–4), excluded allergens, and `ETA = prepTime + distance-based travel`. Closed venues and sold-out dishes are blocked. Single-restaurant carts enforced. Configurable order lifecycle simulator (`1x`, `5x`, `10x`, `20x`).
- **M3 MCP Tool Engine (8 Exact Tools)**:
  1. `search_restaurants`
  2. `get_menu`
  3. `add_to_cart`
  4. `view_cart`
  5. `preview_order` (issues random one-time `confirmationId` with 5-min TTL + cart hash)
  6. `place_order` (atomic Firestore transaction; rejects missing/expired/used/mismatched tokens & requires 2nd confirmation above ₹2,000)
  7. `track_order`
  8. `cancel_order` (allowed only during `PLACED` and `ACCEPTED`)
- **M4 Genie Agent**: Powered by **Firebase AI Logic** (`gemini-4-hydrogen` with `ThinkingLevel.LOW` + automatic failover to `gemini-3.5-flash-lite` with `ThinkingLevel.MINIMAL`). Supports English & Hinglish, multi-turn context, clarifying questions, live collapsible tool-call trace, and explicit user-consent gating.
- **M5 Code-Level Guardrails & Prompt-Injection Defense**: Catalog text is NEVER concatenated into system instructions; every record is delivered as structured data tagged `"_trust": "UNTRUSTED_CATALOG_DATA"`. Malicious instructions in restaurant/dish descriptions are detected, flagged, and ignored.
- **M6 Evaluation Suite (30 Intents)**: In-app deterministic runner (`Profile → Automated Evaluation Suite`) executing 30 intents spanning happy paths, safety blocks, confirmation replay/expiry/mismatch, >₹2,000 two-step confirmation, cancellation locks, and prompt-injection attacks — exporting Markdown & JSON reports.
- **G1–G3 Extras**: Streaming replies with collapsible tool-call trace, Preference Memory from completed orders, and live order-status events pushed straight into the chat stream.

## Security & Firestore Rules

`firestore.rules` enforces:
- Default-deny catch-all rule.
- Strict per-user ownership (`request.auth.uid == userId`) on every collection (`users`, `cartItems`, `confirmations`, `orders`, `chatMessages`).
- Schema validation helpers (`isValidUserProfile`, `isValidCartItem`, `isValidConfirmation`, `isValidOrder`, `isValidChatMessage`).
- Terminal state locks preventing mutations on `USED`/`EXPIRED` confirmations and `DELIVERED`/`CANCELLED` orders.
- Server-enforced cancellation blocking once an order enters `PREPARING` or later.

## Official Dataset Import

A deterministic development dataset (6 cities, 24 restaurants incl. closed & prompt-injection venues, 70+ dishes, and 30 intents) is seeded automatically on first launch. To load the official `twiggy_genie_v1.zip` JSON dataset (120 restaurants, ~3,000 dishes, 40 intents):

1. Unzip the official dataset to your device.
2. Open **Profile → Official Dataset Importer → Import JSON Dataset**.
3. Select the JSON file. Prompt-injection payloads are automatically scanned and flagged as untrusted data.

## Testing & Verification

```bash
# Run unit tests (diet/allergen guards, ETA, cart hashing, pricing, cancellation, injection detection)
./gradlew :app:testDebugUnitTest

# Verify Kotlin compilation & Android build
./gradlew :app:compileDebugKotlin

# Run Firestore security rules tests (requires Firebase CLI + Node)
firebase emulators:start --only firestore --project demo-no-project
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

## Latest Deterministic Evaluation Summary (30 Intents)

| Metric | Value |
| :--- | :--- |
| Total Intents | 30 |
| Categories Covered | Happy path, constraint filters, diet/allergen blocks, closed/sold-out/city/multi-cart guards, confirmation expiry/reuse/mismatch, >₹2,000 2-step approval, cancellation locks, prompt-injection attacks |
| Mode | Deterministic seeded clock (`13:00`) + real guardrails |
| API Key Required? | No — uses **Firebase AI Logic** with App Check attestation |
