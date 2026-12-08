# Android Agent: Supabase history contract in atlas-commerce

**Reviewed:** 2026-10-21 (session date)
**Website main inspected:** `dd319495c624ab83d9a2cbeb3cd213b3c04ad459` (`worker/lib/agentSupabaseDraft.ts`, `worker/routes/admin.ts`, `wrangler.jsonc`, and the history-capability tests)
**Contract origin:** website PR #269
**Scope:** source/config/test inspection and mocked Worker tests only. No live Worker, Supabase project, production credentials, deployment, migration, or old-conversation import was used.

## Android 1.9.0 compatibility target

The goal is to make the upcoming Android **1.9.0** work with the current Supabase-history Worker contract. This is not a backward-compatibility project: old Android builds are out of scope. The earlier inspection of Android `1.0.7` was irrelevant to this release target and must not be used to gate or characterize 1.9.0.

This checkout's current `app/build.gradle.kts` still declares `versionName` `1.8.2`; the 1.9.0 candidate/tag/APK is not present here. The Agent changes have not compiled or passed tests, so **1.9.0 compatibility remains unverified**. The release candidate must build and pass the checks below before it is called compatible. The production contract is usable without operation receipts: production writes omit `operation_id`, use versioned PUT acknowledgements, and preserve an unresolved encrypted operation after a lost acknowledgement rather than pretending it succeeded. Receipt replay remains preview-only.

## Current website Worker contract

- `/api/assist/status` returns `data.agent_history` with `storage`, `version_type`, `require_expected_version`, `retention_days`, `image_api`, and `physical_cleanup`. The website repository's checked-in production config selects Supabase for Agent conversation snapshots and transcripts; when ready, the Worker contract reports `storage: "supabase"`, string versions, required expected versions, 30-day retention, and no production `operation_receipts`. Legacy/unselected or demo paths may still advertise `storage: "r2"`; Android must fail closed for those and never fall back to R2. The website separately configures encrypted Agent image objects on R2 beta, which is not Android thread history.
- The isolated storage preview reports `storage: "supabase-preview"`. It advertises `operation_receipts: "preview-v1"` only when `useAgentReceiptsPreview` is enabled by the isolated preview environment and its explicit receipt flag. Production does not enable that route/protocol. Preview image capability is marked experimental; the Android client does not implement its upload/reference/retention/cleanup lifecycle.
- `GET /api/admin/agent/threads` returns summaries in `data`; Supabase metadata includes `storage`. `GET /:id` returns `{data: {title, messages, updated_at}, meta: {version, storage}}`; an empty/tombstoned ID has `meta.empty: true` and `meta.version: null`.
- Supabase `PUT /:id` requires `expected_version` to be present. `null` is create-only and a returned string version is used for later conditional updates. Success data includes `{id, title, storage, version}`; stale/closed writes return `AGENT_THREAD_CONFLICT` (409). Current server-generated versions are decimal strings with a positive-integer regex, although Android treats them as opaque strings and never parses/increments them.
- The base production PUT has no receipt. Supplying `operation_id` when the receipt preview is not explicitly enabled is rejected (`AGENT_RECEIPTS_UNAVAILABLE`). In preview, PUT accepts the 32-lowercase-hex operation ID and atomically returns `operation_id`, `version`, `current_version`, `replayed`, and `storage`. The receipt GET is `/api/admin/agent/threads/:id/operations/:operationId`; it is only available in receipt-preview mode. A missing receipt is a 404 and replay is an exact same-ID/same-CAS operation, not a new operation.
- Supabase DELETE creates a tombstone and acknowledges cleanup as pending; subsequent create-only writes to that ID conflict. Chat requires an existing parent in Supabase mode. Model transcript storage is separate from the thread snapshot.
- Supabase-mode chat rejects images and documents; snapshot PUT rejects inline image data. Production advertises `image_api: "unavailable"`. Android explicitly refuses attachments while this contract is active; it does not upload, store, or silently strip them.

## Android behavior implemented on this branch

- Parses the Worker's capability field names. History endpoints are enabled only when storage is recognized as `supabase` or `supabase-preview`, `version_type` is `string`, and `require_expected_version` is true. Omitted `agent_history`, incomplete fields, and legacy R2 fail closed.
- Uses opaque version strings and explicit JSON `expected_version: null` for create-only. On production Supabase without receipt advertisement, it omits `operation_id`; it accepts only a successful PUT envelope with matching thread ID, negotiated storage, and a nonblank returned version as confirmation. Subsequent updates use that returned version.
- The optional replay path is enabled only for the exact advertised `supabase-preview` + `operation_receipts: "preview-v1"` combination. It uses the operation-receipt GET, and may replay only the same stored operation ID and exact original CAS snapshot after a receipt-not-found response. It never retries a conflict.
- If a production write acknowledgement is lost, no detail read or matching-text comparison is used to infer success. The encrypted operation remains pending, same-thread writes/chat are blocked, and the user can copy its text or save it as a separate thread after a confirmed versioned write. Confirmation markers do not delete the encrypted original operation file.
- Pending operations are encrypted at rest and scoped by API origin plus normalized account username. Server/account/role changes do not remove the stored payload or encryption key. Full message snapshots are retained instead of truncating to a suffix.
- Streaming/token handling and approval paths were left unchanged. Attachment selections remain local and the UI explains that attachments were not sent.

## Remaining contract and recovery gaps

1. Production has no durable operation-receipt endpoint. After a lost production PUT acknowledgement, Android must retain the pending operation and cannot safely reconcile it automatically or claim it was saved. The safe recovery is a separately acknowledged copy or manual transcript copy, not an overwrite.
2. PR preview receipts are experimental and gated to the isolated environment; they are not production support and must not be enabled based on the preview fields or tests.
3. Android 1.9.0 is the only client release in scope. Its exact source/tag/signed APK has not been validated from this checkout; do not claim it works until the actual 1.9.0 candidate passes the focused and full checks.
4. The Worker client-facing contract should clarify opaque-version semantics despite its current numeric-string generator/validator, plus stale/deleted/expired and CAS rules.
5. Chat request/stream completion has no demonstrated production operation receipt covering the model turn, transcript append, and assistant snapshot as one recoverable client operation. Streaming disconnects may leave a user turn in the transcript without a confirmed Android reply. Do not blindly resubmit such a turn; this needs a defined server/client reconciliation contract.
6. Android image/document persistence is unsupported. Preview image routes are experimental, production advertises no image API, and Android has not integrated upload references, authorization, expiry, or cleanup.
7. Thread payload limits are 500 messages and 1.5 MB serialized payload. Android sends the full snapshot; this limit needs an explicit UX/recovery path if reached.
8. Added unit/contract tests cover account and API-origin store scoping, store reconstruction with an unresolved production operation, exact preview replay payload/CAS/operation ID, preview-only replay gating, stale receipt versions, attachment rejection, streaming final-reply behavior, proposal ID parsing, and approval API routing. They have **not run**: focused and full Gradle unit tests and `assembleDebug` stop because Java/JDK is unavailable. These are JVM tests, not actual Android process-death, offline, account-switch, or multi-device integration tests; no Android SDK, `adb`, or emulator is available.

## Android 1.9.0 validation and rollout path (not performed)

1. Keep this scoped to Android 1.9.0; no backward-compatibility work for old Android builds is required. Do not import old R2 conversations, delete old history or pending operations, or promote preview receipt support.
2. Set/build the intended 1.9.0 candidate and validate its source plus APK. Confirm capability negotiation, parent creation before chat, opaque expected-version CAS, conflict/tombstone handling, explicit attachment rejection, and production lost-ack preservation.
3. In an isolated non-production environment, run focused and full Android tests plus `assembleDebug`, then exercise account/API-origin changes, process restart, conflicting versions, deletion/expiry, offline/lost acknowledgement, and preview-only receipts against the exact Worker revision. Preview tests do not authorize production receipt enablement.
4. Once the actual 1.9.0 candidate passes these checks and the production Worker advertises supported Supabase history, enable the intended production configuration for this release. Monitor conflicts, pending unresolved writes, and history errors; keep rollback from discarding encrypted pending snapshots or old R2 data.
5. No production enablement, deployment, old-history import, or pending-data deletion occurred during this work.

## Earlier isolated PR #269 tests

The results below were from PR #269 head `fcd184f54c4e69af778e27d8214ac9420ed8e290`, not a test run of the current website `main` commit listed above. That head was fetched to `/tmp/atlas-pr269-current` (not the Android repo and without switching branches). Dependencies were installed in that isolated checkout; the tests use fake in-memory database/storage and stubbed network access, not production credentials or live Supabase.

```text
npm ci --ignore-scripts --no-audit --no-fund
npx vitest run worker/__tests__/agent-history-capabilities.test.ts worker/__tests__/agent-supabase-preview-routes.test.ts worker/__tests__/agent-supabase-adapter.test.ts worker/__tests__/agent-supabase-turn-integration.test.ts worker/__tests__/agent-operation-receipts-draft.test.ts worker/__tests__/agent-operation-receipts-routes.test.ts worker/__tests__/agent-preview-chat.test.ts

7 test files passed; 17 tests passed.
```

The preview-chat suite emits an expected `[agent-stream-failed]` log while testing a transcript failure path; the suite passes. Android checks attempted in this session:

```text
./gradlew testDebugUnitTest --no-daemon --tests 'ma.etherealmber.atlascommerce.AgentConversationStateTest' --tests 'ma.etherealmber.atlascommerce.AgentPendingOperationStoreTest' --tests 'ma.etherealmber.atlascommerce.AgentWorkerThreadContractTest' --tests 'ma.etherealmber.atlascommerce.ui.screens.agent.AgentStreamingTest'
./gradlew testDebugUnitTest --no-daemon
./gradlew assembleDebug --no-daemon
```

All three exited 1 before Gradle started with `JAVA_HOME is not set and no 'java' command could be found in your PATH.` Thus the newly added Android tests are unexecuted, no compile result exists, and no APK or device test was produced. `git diff --check` passed.
