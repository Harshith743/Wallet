# UI/UX and performance polish audit

Branch `fable-experiment` (from `dev` @ 62034d36), audited 2026-10-16. Read-only round: no product code was changed; this document and a `changes.md` line are the only outputs. Phase 2 (implementation) starts only after the owner approves the plan at the end.

## 1. Context and scope

- **The app**: a personal fork of Ivy Wallet (Kotlin 2.0.20, Compose 1.6.8, Material3 1.2.1, Hilt 2.52, Room 2.6.1 at schema v132, Arrow, kotlinx-serialization backups, WorkManager, Haze 0.7.3; minSdk 28, compileSdk 34, AGP 8.5.2). Distributed as a side-loaded debug APK.
- **"Upstream"** = the pristine clone at `C:\Projects\personal\ivy-wallet` (head 710733dbe, Nov 2024). The fork's own `main` already holds the foundation changes (Firebase/poll removal, `applicationId com.wallet`).
- **Own code** (29 commits on `dev`, all by the owner's git identity; 244 files differ from upstream): new module `feature/credit-cards`; `feature/accounts` (tab, frosted toolbar, breakdown drawer, segment toggle); `feature/home` HomeTab/HomeHeader (frosted header); `feature/main` (frosted bottom bar); `shared/ui/core/haze/FrostedGlass.kt`; `shared/data`/`shared/domain` (credit-card data, secrets, BIN dataset, skins); `feature/transactions` (card routing); `app/src` (nav graph, RootActivity, manifest). Ownership of every cited line below was checked with `git blame` (author = owner → **own**, else **upstream**).
- **Constraints honoured in the plan**: no Room schema change without a tested migration; backup/import/export formats untouched; no dependency upgrades or architecture refactors unless a specific fix needs one (each such item is flagged `decision: schema` or `decision: dependency`); design-look changes are flagged `decision: design` and need the owner's call.
- **How the findings were produced**: four independent read-only reviews (own-code UI/UX, upstream UI/UX, Compose runtime, data/startup/APK), each finding carrying a `path:line` plus a verbatim quote. A script checked that every file exists, the line is in range and the quote sits within ±3 lines, then blamed the line for ownership; 89 findings were submitted, 88 passed, one had a wrong line (corrected). I then re-read the highest-impact claims myself. Finding ids keep their reviewer prefix (`A-` own UI/UX, `B-` upstream UI/UX, `C1-` Compose runtime, `C2-` data/startup/APK) so Phase 2 commits can reference them.

## 2. Method and before-numbers

All numbers below come from scripts or commands kept in the session scratchpad (`audit/compose_metrics.py`, `audit/explain_plan.py`, `audit/lint_baseline.py`, `audit/static_counts.sh`, `audit/verify_findings.py`, `apkanalyzer`). No device was attached during the audit, so runtime numbers (cold start, frame timing, memory) are listed in §6 as Phase 2 prerequisites.

### 2.1 Build and APK

| Measurement | Value |
|---|---|
| `app-debug.apk` file size / download size | 96,407,541 B (96.4 MB) / 29,891,690 B (29.9 MB) |
| Dex files / method references (debug) | 26 dex files, 87.0 MB of dex, ≈290 k method refs (largest: `classes.dex` 64,805, `classes24.dex` 64,913, `classes25.dex` 64,716) |
| `app-demo.apk` (R8 + resource shrinking, debug keystore) | 12,363,479 B (12.4 MB) / download 7,058,797 B (7.1 MB); 1 dex (6.64 MB, 39,476 method refs); `resources.arsc` 2.0 MB; build 46 min, **no R8 warnings or missing-class errors**; `mapping.txt` 78 MB |
| Fonts in debug APK | 18 Raleway TTFs = 2,922,528 B; source ships 28 TTFs (18 Raleway + 10 OpenSans) in `shared/ui/core/res/font` **and** a byte-identical copy in `temp/old-design/res/font`; only 7 Raleway + 4 OpenSans weights are referenced |
| Largest non-dex entries (debug) | `resources.arsc` 2.58 MB; `onboarding_illustration_{accounts,categories,import}.png` 360/344/321 KB in density-less `drawable/`; `donate_illustration.png` 166 KB (`drawable-nodpi`); `preview_widget_wallet_balance.png` 110 KB |
| `assets/dexopt/baseline.prof` in debug APK | absent; no `profileinstaller`, `benchmark`, `baselineprofile` or `core-splashscreen` in the version catalog |
| R8 config | `app/proguard-rules.pro` ≈25 lines (retrofit rules without retrofit, `-dontwarn coil.**`); no module ships `consumer-rules.pro`; kotlinx-serialization ships its own R8 rules inside the jar (verified) |
| Lint baseline (`app/lint-baseline.xml`) | 1,310 suppressed issues: UnusedResources 663, ComposeUnstableReceiver 167, ComposeModifierMissing 103, VectorPath 86, ComposeParameterOrder 78, ComposeMultipleContentEmitters 52, ComposeContentEmitterReturningValues 49, ComposeUnstableCollections 42, IconLocation 12, PrivateResource 10, ContentDescription 6, … The baseline still references the pre-modularisation path `../ivy-resources`, so it is stale and does not guard the current modules. |

### 2.1a Minified build (`:app:assembleDemo`)

- `:app:assembleDemo` succeeded (46 min cold, full release variants of every module); the log has no R8 warnings, so the ~25-line `proguard-rules.pro` is sufficient at build time. Runtime behaviour of the minified build (backup export/import, Keystore secrets, widgets) is still unverified and is part of Phase F's checklist.
- Debug → demo: file size 96.4 MB → 12.4 MB, download size 29.9 MB → 7.1 MB, method references ≈290 k → 39.5 k.
- Resource shrinking kept **17 of the 28 TTFs (2,111,072 B)** even though only 11 weights are referenced, because `Resources.getIdentifier` is used in the code base (`ItemIcon.kt:219`), which puts the shrinker in safe mode. So C2-14 is a real release-size item (~1 MB), not only a debug one.
- The three onboarding PNGs survive (279/263/248 KB after zip); 194 PNGs total 1.21 MB, 21 WebPs; `res/` is 5.46 MB of the 12.4 MB.
- `assets/dexopt/baseline.prof` (6,848 B) and `baseline.profm` **are** merged into the demo APK by AGP, but nothing installs them on a side-loaded device (C2-17). The profile is small (library rules only); an app-specific profile would come from C2-17 step 2.

### 2.2 Compose compiler metrics (strong skipping + intrinsic remember are ON in every module)

Reports come from `<module>/build/compose_compiler/*_debug-*` (`:app` applies the Compose plugin directly and has no report). Under strong skipping **every one of the 795 restartable composables is skippable** (0 "restartable, not skippable" lines in all `*-composables.txt`), so the upstream `ci-actions/compose-stability` tool (which only lists non-skippable composables) reports nothing useful. The meaningful numbers are unstable *classes* and unstable *arguments*: an unstable parameter costs only when the caller hands over a **new instance** per recomposition.

| Module | Restartable | Unstable classes (inferred) | Known unstable args |
|---|---:|---:|---:|
| feature/credit-cards (own) | 199 | 20 | 33 |
| feature/accounts (own) | 56 | 1 | 5 |
| feature/home (mixed) | 51 | 2 | 5 |
| feature/main (mixed) | 14 | 1 | 1 |
| temp/legacy-code | 663 | 98 | 117 |
| feature/import-data | 94 | 10 | 17 |
| feature/reports | 49 | 8 | 25 |
| feature/loans | 59 | 3 | 14 |
| all 34 modules | 1,768 (module.json) | 308 | 308 |

Unstable parameters actually reaching own composables are few: `AccountId?` (`selectedId`, `revealedCardId`, `activeCardId`, `cardId`) and `balance: BigDecimal` in Home. The 20 "unstable classes" in credit-cards are events, mappers and the skin catalog (not composable parameters), so the recomposition problems in own code come from **identity-compared lambdas and un-remembered holders** (C1-07), not from stability inference.

### 2.3 Room

| Measurement | Value |
|---|---|
| Tables / indices in `132.json` | 13 tables, **0 indices** (only primary-key autoindexes) |
| `EXPLAIN QUERY PLAN` over all 75 DAO `SELECT`s (schema loaded into sqlite in-memory) | **55 SCAN, 20 SEARCH**; all 20 SEARCHes use a primary-key autoindex. Every `transactions` query except `findById`/`findByIds` is `SCAN transactions` + `USE TEMP B-TREE FOR ORDER BY` (31 of 33). `tags_association.findByAssociatedId`, `loan_records.findAllByLoanId`, `planned_payment_rules.*` are scans too. |
| `runBlocking` / `GlobalScope` / `allowMainThreadQueries` in main source | 0 |

### 2.4 Static UI counts

| Measurement | Value |
|---|---|
| `items(`/`itemsIndexed(` calls in main source | 28; 5 pass a `key` (3 same-line, 2 multi-line); 23 un-keyed (8 in `temp/legacy-code`, 1 own: `EditCreditCardFields.kt:422`; `AccountsTab.kt:214` accounts list is un-keyed, multi-line) |
| `Color(0x…)` literals | credit-cards 71 (skin catalog + face), old-design 60 (palette), shared/ui 57, legacy 27, onboarding 13 |
| `collectAsState(` / `collectAsStateWithLifecycle` | 4 / 0 |
| `BoxWithConstraints` files | 69 (receiver-type convention; only `RevealableCard` and `SegmentPillToggle` are real per-item subcompositions) |
| `IvyIcon(` call sites passing a `contentDescription` | **2 of 69** (default is the literal `"icon"`, `temp/old-design/.../IvyIcon.kt:26` and `:48`; `CircleButtons.kt:42/66/89` and legacy `IvyIcon.kt:17` have the same default) |
| `Icon(` calls with a literal English `contentDescription` | 16 (`contentDescription = "…"` literals by module: legacy 15, onboarding 6, contributors 4, credit-cards 2, accounts 2, home 1, app 1, …) |
| `imePadding` anywhere in the repo | **0 files** (`navigationBarsPadding` 23, `statusBarsPadding` 23, `systemBarsPadding` 10); the activity is edge-to-edge with `adjustResize`, so keyboard insets are never applied |
| Own strings translated | 0 of 17 locale folders contain the fork's ~100 new strings (`view_details`, `pay_now`, …) |
| Paparazzi snapshots | 82 PNGs: credit-cards 28, accounts 12, categories 10, loans 6, reports 4, disclaimer 4, shared/ui 4, transactions 2, search 2, home 2, exchange-rates 2, contributors 2, balance 2, attributions 2. **None** for Edit transaction, Budgets, Planned payments, Settings, Onboarding, Home more-menu. Base config: `DeviceConfig.PIXEL_6_PRO` only, no font-scale variant, `maxPercentDifference = 0.005`. |
| Legacy code size | `temp/legacy-code` 242 files / 28,019 lines; `temp/old-design` 34 files / 2,698 lines |

## 3. Findings: UI/UX

Format: **id Title** · origin · effort · risk · decision. Then location, problem, user-visible impact, proposed fix.

### 3.1 Own code

**A-01 Edit screen and pay sheet ignore the keyboard inset** · own · S · low · none
- `feature/credit-cards/src/main/java/com/ivy/creditcards/edit/EditCreditCardScreen.kt:79` `modifier = Modifier.padding(innerPadding),`
- The app is edge-to-edge (`RootActivity.kt:159` `setDecorFitsSystemWindows(window, false)`), M3 `Scaffold`'s default insets exclude the IME, and nothing in the repo calls `imePadding()`. Same in `PaySheet.kt:48`.
- Impact: on the ~12-field form the keyboard covers "Repayment account", "UPI id" and Save; the list cannot scroll past the end. In the pay sheet the account chips and confirm button sit under the keyboard.
- Fix: `Modifier.padding(innerPadding).imePadding()` on the LazyColumn (or `contentWindowInsets = ScaffoldDefaults.contentWindowInsets.union(WindowInsets.ime)`); `.imePadding()` after `.navigationBarsPadding()` in `PaySheet`.

**A-02 Card face clips text at fontScale 1.3 and on narrow phones** · own · M · medium · design
- `feature/credit-cards/src/main/java/com/ivy/creditcards/ui/CreditCardFace.kt:101` `.aspectRatio(CreditCardFaceDefaults.AspectRatio)`
- Fixed height (width / 1.586), every line `maxLines = 1` without `overflow` (lines 162, 267, 301, 315) and hard `sp` sizes. On a 360 dp phone the details face has ~167 dp of inner height and needs ~161 dp at scale 1.0; at 1.3 the footer is clipped. `PeekHeight = 72.dp` (`CardStack.kt:49`) is smaller than the scaled peek header.
- Impact: amount/limit and name truncated mid-glyph for large-font users and on 5.0-inch devices; the revealed 19-digit number plus copy icon overflows.
- Fix: `overflow = TextOverflow.Ellipsis` on all single-line texts; `heightIn(min = width / AspectRatio)` instead of a strict aspect ratio (or clamp the face's effective font scale); derive `PeekHeight` from `LocalDensity.fontScale`.

**A-03 Touch targets below 48 dp** · own · S · low · none
- `CreditCardFace.kt:274` `.clickable(onClick = secrets.onCopyNumber),`
- Copy icon 16 dp with a bare `clickable`; reveal button 40 dp; "View details" pill 30 dp (`CardStack.kt:55`); toolbar icons 24 + 2×8 = 40 dp (`AccountsHeader.kt:111`); colour swatches 40 dp (`EditCreditCardFields.kt:427`).
- Impact: the most used controls are hard to hit and fail the Material 48 dp rule.
- Fix: `Modifier.minimumInteractiveComponentSize()` on the copy icon, reveal button, swatches and the pill's clickable row (the pill row already reserves 54 dp, so spacing is unchanged); `clickAreaPadding = 12.dp` for the toolbar icons.

**A-04 Card faces have no merged semantics or role** · own · M · low · none
- `feature/credit-cards/src/main/java/com/ivy/creditcards/ui/RevealableCard.kt:122` `.clickable {`
- The face is a clickable, draggable surface with ~10 separate Text nodes and no `semantics(mergeDescendants = true)`, `Role.Button`, state description or custom action for swipe-to-reveal. The pill chevron carries the literal `"view details"` (`CardStack.kt:276`); `CreditCardsEmptyState.kt:33` uses `IvyIcon` with its default `"icon"`.
- Impact: TalkBack reads a dozen unrelated fragments per card and never says it is tappable or how to open the quick actions.
- Fix: `semantics(mergeDescendants = true) { role = Role.Button; contentDescription = …; customActions = listOf(CustomAccessibilityAction("Quick actions") { … }) }`; `null` descriptions for decorative icons.

**A-05 M3 AlertDialog and ModalBottomSheet inside the legacy Accounts tab** · own · M · medium · design
- `feature/credit-cards/src/main/java/com/ivy/creditcards/CreditCardsContent.kt:143` `AlertDialog(`
- Delete is an M3 `AlertDialog`, pay/mark-as-paid an M3 `ModalBottomSheet` (`PaySheet.kt:39`), while every other modal on the tab is an Ivy bottom modal (`ReorderModalSingleType` at `AccountsTab.kt:261`, `AccountModal` from the FAB, upstream `DeleteModal`). The dialog also lacks Ivy's red destructive button.
- Impact: delete/pay feel like a different app than "Add account"/"Reorder" one tap away; different back-press and dim behaviour.
- Fix: `DeleteModal` for the card delete on the tab; pay sheet as an `IvyModal` with `ModalTitle` + `ModalPositiveButton` (or, if the owner prefers M3 here, at least colour the confirm with the error colour).

**A-06 Edit screen renders the empty form before the card loads, then flips; no progress for save/photo import** · own · S · low · none
- `EditCreditCardScreen.kt:115` `enabled = !state.saving && !state.loading,`
- `loading` only disables Save; the form is composed with VM defaults (`numberEntryVisible = true`, `EditCreditCardViewModel.kt:79`) and then jumps to the loaded values. `saving` and `imageStore.stage(uri)` have no visible in-flight state.
- Impact: flicker on every edit; nothing happens for up to a second after Save/photo pick, inviting double taps.
- Fix: `LinearProgressIndicator` while loading/saving (or `Crossfade(loading)`); a `photoImporting` flag with a placeholder in `PhotoSection`.

**A-07 Details and payments screens show a blank body while loading; a missing card silently pops back** · own · S · low · none
- `feature/credit-cards/src/main/java/com/ivy/creditcards/details/CreditCardDetailsScreen.kt:96` `if (card == null) return@Scaffold`
- Body empty until `load()` finishes; the title flashes from the fallback to the card name (line 84); `CreditCardPaymentsScreen.kt:68` renders an empty list while loading; a vanished card just calls `nav.back()`.
- Fix: progress indicator while loading; stable title (pass the name in the screen args); a toast/snackbar before popping.

**A-08 Copy card number: no feedback, and the full PAN goes on the clipboard without the sensitive flag** · own · S · low · none
- `CreditCardDetailsScreen.kt:164` `onCopyNumber = { state.fullNumberText?.let { clipboard.setText(AnnotatedString(it)) } },`
- No confirmation on Android ≤12; on 13+ the system clipboard preview shows the whole number because `ClipDescription.EXTRA_IS_SENSITIVE` is not set.
- Fix: build the `ClipData` manually with the sensitive extra; show "Card number copied" via a `SnackbarHost`.

**A-09 No confirmation after mark-as-paid, record payment, delete or reorder; errors vanish** · own · S · low · none
- `feature/credit-cards/src/main/java/com/ivy/creditcards/CreditCardsViewModel.kt:219` `paySheet = null`
- `confirmPayment()`/`confirmDelete()`/`reorder()` close and reload silently; a failed `recordPaymentUseCase` (`onRight` only) also closes the sheet.
- Fix: a one-shot `message` in `CreditCardsUiState` shown by Ivy's toast or a `SnackbarHost` in `CreditCardsOverlays`; keep the sheet open with an error line on `onLeft`.

**A-10 Reveal fails silently for any secrets error other than "missing"; CVV mask wrong for Amex** · own · S · low · none
- `CreditCardDetailsViewModel.kt:170` `ifLeft = { error -> secretsMissing = error is CardSecretsError.Missing },`
- Keystore/decrypt failures leave the eye button looking dead; `MaskedCvv = "XXX"` regardless of network.
- Fix: `secretsError` in the state rendered like `card_secrets_missing` (plus retry); mask length from `card.network`.

**A-11 Hardcoded English content descriptions and raw enum names shown to the user** · own · S · low · none
- `EditCreditCardFields.kt:169` `label = { Text("${stringResource(R.string.network)}: ${state.network.name}") },`
- The network chip and menu show `MASTERCARD`, `RUPAY`, `UNKNOWN`; literals `"view details"` (`CardStack.kt:276`), `"edit"` (`CreditCardDetailsScreen.kt:89`), `"reorder"`/`"settings"` (`AccountsHeader.kt:79/96`).
- Fix: map `CardNetwork` to labels (reuse the wordmark table); string resources for the descriptions; `null` for decorative icons.

**A-12 ~100 new strings exist only in `values/`** · own · M · low · none
- `shared/ui/core/src/main/res/values/strings.xml:514` `<string name="view_details">View details</string>`
- None of the 17 locale folders has the fork's strings. Impact: a non-English user gets a half-translated Accounts tab and an English card flow. Fix: translate at least the ~25 user-facing labels/errors per locale (or decide the fork is English-only and say so).

**A-13 Card face uses raw `TextStyle` sizes (system Roboto) while the rest of the tab is OpenSans; 9/10 sp overrides** · own · S · low · design
- `CreditCardFace.kt:157` `fontSize = 14.sp,` (no `fontFamily` anywhere in the file; Ivy's typography is OpenSans, `IvyWalletDesign.kt:25`). `AccountsHeader.kt:214` `.copy(fontSize = 9.sp)`, `QuickActionGrid.kt:80` `.copy(fontSize = 10.sp)`.
- Impact: two typefaces a few dp apart (visible in the snapshots: header/pill OpenSans, card Roboto); 9-10 sp labels below readable minimums.
- Fix: a `CardFaceTypography` derived from `UI.typo` (at least `fontFamily = UI.typo.b1.fontFamily`); `UI.typo.c` unmodified for badge and quick-action labels.

**A-14 Hardcoded white "Pay now" button, overdue chip and reveal button lose contrast on light skins and photos** · own · S · low · design
- `CreditCardFace.kt:367` `color = Color.White,` (also line 210 chip, 343 reveal button). The COLOR skin palette includes `Yellow`, the IMAGE skin can be a bright photo with a 35 % scrim.
- Fix: derive from `card.skin.textColor` with `findContrastTextColor`; 1 dp translucent border on chip and reveal button.

**A-15 Switching ACCOUNTS / CREDIT CARDS swaps the list with no transition** · own · M · medium · design
- `feature/accounts/src/main/java/com/ivy/accounts/AccountsTab.kt:213` `when (segment) {`
- Content and summary text are replaced instantly while only the pill thumb animates. Fix: `AnimatedContent` (fade + slight horizontal slide) with one LazyColumn per segment (both list states already exist), or at least `Crossfade`.

**A-16 Cards segment renders nothing while loading, then pops in; header shows a bare "₹"** · own · S · low · none
- `CreditCardsContent.kt:54` `state.loading && state.cards.isEmpty() -> Unit`; `AccountsTab.kt:335` builds `amountText` from an empty `totalDueText`, so the header briefly reads "NO STATEMENT DUE ₹".
- Fix: a skeleton box with the card aspect ratio while loading; hide the summary until loaded; `animateContentSize()`.

**A-17 Frosted header overlays let taps fall through to items scrolled underneath** · own · S · low · none
- `AccountsTab.kt:768` `.frostedPanel(state = hazeState, hairline = hairline, inspectionScrim = inspectionScrim)`
- The overlay header has no pointer handler on its empty area (the bottom bar does: `MainBottomBar.kt:620`), and items under the glass stay in the semantics tree. `HomeTab.kt:154` has the same gap.
- Impact: tapping beside the segment pill opens the account row peeking through the glass; TalkBack lands on hidden rows.
- Fix: a consume-click modifier on the header; `semantics { isTraversalGroup = true; traversalIndex = -1f }`.

**A-18 Breakdown subtitle lower-cases the date ("due on 11 oct")** · own · S · low · none
- `AccountsTab.kt:344` `subtitle = "•• ${card.last4} · ${card.statement.text().lowercase()}",` — visible in the "drawer expanded" snapshot. Fix: drop `.lowercase()` (or lower only the first letter).

**A-19 Dark mode: black card colours vanish in the breakdown dot and the reorder modal** · own · S · low · none
- `feature/accounts/src/main/java/com/ivy/accounts/BreakdownDrawer.kt:73` `.background(color)` (no border); `CreditCardsReorderModal.kt:53` paints the name in the raw card colour. Dark skins are common (OneCard `0xFF111114`, HSBC black).
- Fix: 1 dp `UI.colors.medium` border on the dot; `color.dynamicContrast()` (as upstream does at `AccountsTab.kt:490`) or `pureInverse` text with a coloured dot in the reorder row.

**A-20 Segment pill labels clip at large font sizes and long translations** · own · S · low · none
- `feature/accounts/src/main/java/com/ivy/accounts/AccountsHeader.kt:45` `private val PillHeight = 40.dp`; the label gets 16 dp of height, enough for 12 sp at 1.0 but not at 1.3; `maxLines = 1` without ellipsis.
- Fix: `heightIn(min = PillHeight)`, `overflow = Ellipsis`, badge outside the label's weight.

**A-21 Half-width text fields with labels too long for them** · own · S · low · design
- `EditCreditCardFields.kt:281` `label = R.string.opening_due,` — "Opening due amount"/"Opening unbilled amount" wrap to two lines (visible in the "edit add" snapshots); "Payment due day (1–31)" clips on 360 dp.
- Fix: shorter labels with the range in `supportingText`, or full-width fields.

**A-22 Quick-action grid overflows its 55 % drawer on small phones; 10 sp two-line labels** · own · S · low · none
- `QuickActionGrid.kt:36` `private val CellWidth = 56.dp` — three fixed cells need 176 dp but the drawer is ~158-180 dp on 320-360 dp phones; labels have no ellipsis.
- Fix: `Modifier.weight(1f)` per cell, `UI.typo.c` with `overflow = Ellipsis`, `OpenFraction = 0.6f` below 360 dp.

**A-23 Due-count badge is a fixed 16 dp circle: two-digit counts clip** · own · S · low · none
- `AccountsHeader.kt:206` `.size(BadgeSize)`. Fix: `defaultMinSize(16.dp)` + horizontal padding + pill shape, or M3 `Badge`.

**A-24 Hardcoded corner radii instead of `UI.shapes` tokens** · own · S · low · design
- `CreditCardFace.kt:54` `val CornerRadius: Dp = 20.dp` (account cards on the same tab use `r4` = 16 dp); "Pay now" 12 dp where Ivy buttons are `rFull`; 6 dp chip, 2 dp accent, 12 dp previews.
- Fix: expose `CreditCardFaceDefaults.shape` from `UI.shapes`; `rFull` for Pay now; `r4` for previews.

**A-25 Empty cards segment still shows the total-due summary with a chevron that opens an empty drawer** · own · S · low · none
- `AccountsTab.kt:323` `AccountsSegment.CREDIT_CARDS -> {` — the summary is rendered regardless of `cards.isEmpty()` (snapshot "creditCards empty"). Fix: hide the summary when there are no cards.

**B-24 Credit-card account on the Transactions screen: Edit/balance leave for the card flow, Delete still runs the generic account flow** · own · S · medium · design
- `feature/transactions/src/main/java/com/ivy/transactions/TransactionsScreen.kt:332` `account != null && isCreditCard -> {`
- Edit, balance tap and row all go to `EditCreditCardScreen`, but the toolbar still says "Edit" with the pencil icon and Delete opens the generic account-deletion dialogs (`account_confirm_deletion_description`, line 554) that delete through `TransactionsViewModel.deleteAccount`.
- Fix: `showDeleteButton = !isCreditCard` (or route delete to the card flow); "Card" label/icon when `isCreditCard`; decide whether the balance tap should still offer "Adjust balance".

### 3.2 Upstream code

**B-01 Status-bar icon colour sticks after closing an account/category screen** · upstream · S · low · none
- `feature/transactions/src/main/java/com/ivy/transactions/TransactionsScreen.kt:111` `nav.onBackPressed[screen] = {`
- The screen flips the status-bar text to match the account colour (line 628) and only restores it in the `onBackPressed` handler, but the X button and Delete exit through `nav.back()`, which pops without running handlers (`Navigation.kt:65-71`).
- Impact: in dark theme, open a light-coloured account, tap X: Home comes back with dark status-bar icons on black (invisible clock/battery). Happens on every account visit.
- Fix: `DisposableEffect { onDispose { setStatusBarDarkTextCompat(view, darkText = theme == LIGHT) } }`, or make `Navigation.back()` run the handler.

**B-02 Edit-transaction screen relies on a 600 dp spacer instead of IME insets** · upstream · M · medium · none
- `feature/edit-transaction/src/main/java/com/ivy/transaction/EditTransactionScreen.kt:429` `Spacer(Modifier.height(600.dp)) // scroll hack`
- Root column has `statusBarsPadding().navigationBarsPadding().verticalScroll()` but no `imePadding()`; `enableEdgeToEdge()` makes the manifest `adjustResize` inert, so the keyboard overlays the column (only `EditBottomSheet` compensates manually).
- Impact: Description/Date/"Add planned date" sit under the keyboard; the user scrolls through blank space; on short phones the bottom button is unreachable until the keyboard closes.
- Fix: `imePadding()` on the column plus a spacer equal to the bottom-sheet height; same in `EditPlannedScreen.kt:195`.

**B-03 Delete and Duplicate give no confirmation or undo** · upstream · S · low · none
- `EditTransactionViewModel.kt:614` `transactionRepo.deleteById(TransactionId(it.id))` — `delete()`/`duplicate()` close silently; the injected `Toaster` is only used for transfer validation.
- Fix: toast after the write; better, an M3 snackbar with Undo that re-saves the loaded transaction.

**B-04 Pay / Skip planned payment: no feedback, card jumps lists without animation** · upstream · S · low · none
- `temp/legacy-code/src/main/java/com/ivy/legacy/ui/component/transaction/TransactionCard.kt:259` `onPayOrGet(transaction)`
- The card disappears from Upcoming and re-appears in History with no toast and no `animateItemPlacement()` (the keyed `items` in `Transactions.kt:220/251` support it).
- Fix: `Modifier.animateItemPlacement()` on `TransactionCard` in both sections; toast/snackbar "Paid".

**B-05 Compact category cards show the account fallback icon** · upstream · S · low · none
- `feature/categories/src/main/java/com/ivy/categories/CategoriesScreen.kt:350` `defaultIcon = R.drawable.ic_custom_account_s,` (the full card uses `ic_custom_category_s`, line 526). Fix: use the category icon.

**B-06 Compact category row: long names push the amount off-screen** · upstream · S · low · none
- `CategoriesScreen.kt:364` `Text(` — no `weight`, `maxLines` or `overflow` in a `SpaceBetween` row. Fix: `weight(1f, fill = false)`, `maxLines = 1`, `Ellipsis`, 8 dp spacer.

**B-07 Categories screen has no empty state** · upstream · S · low · none
- `CategoriesScreen.kt:174` `items(state.categories, key = …)` — unlike Budgets/Planned payments there is no empty branch, and a non-matching search shows a blank page. Fix: an empty item mirroring `NoBudgetsEmptyState`, plus a "No results" variant.

**B-08 Upcoming/Overdue expand-collapse pops; sorted lists jump** · upstream · S · low · none
- `temp/legacy-code/.../transaction/Transactions.kt:136` `if (upcoming.expanded) {` — only the chevron animates; cards are added/removed instantly; Categories sort reshuffles without motion. Fix: `animateItemPlacement()` on `TransactionCard`, `CategoryCard` and the section dividers.

**B-09 Tag chips are unreadable in light theme** · upstream · S · low · none
- `TransactionCard.kt:296` `color = BlueLight,` — `#B3E6FF` 12 sp on `UI.colors.medium` (light grey) ≈ 1.2:1 contrast. Fix: `UI.colors.primary` or a pill with `UI.colors.pure` background.

**B-10 Green-on-white text buttons fail contrast (Reports Export, Onboarding)** · upstream · S · low · design
- `feature/reports/src/main/java/com/ivy/reports/ReportScreen.kt:382` `textColor = Green,` — `#14CC9E` on `#FAFAFA` ≈ 2.0:1; same in `OnboardingType.kt:112-113` and `OnboardingSplashLogin.kt:227`. Fix: solid green button with contrast text, or a darker green token for text on light surfaces.

**B-11 "Skip all" button has the same colour as the list background** · upstream · S · low · none
- `Transactions.kt:178` `val isLightTheme = UI.colors.pure == White` — background `Gradient(White, White)`/`(Black, Black)` on a `pure` list; brittle in AMOLED. Fix: `IvyOutlinedButton(solidBackground = true)` or `Gradient.solid(UI.colors.medium)`.

**B-12 Legacy circle buttons are 36-40 dp and announce "icon"** · upstream · M · low · none
- `temp/legacy-code/src/main/java/com/ivy/legacy/legacy/ui/theme/components/CircleButtons.kt:42` `contentDescription: String = "icon",` — `CircleButton` 36 dp, `CircleButtonFilled` 40 dp; back arrow (`BackBottomBar`), Reports filter, `ReorderButton`, Home more-menu arrow and Categories sort keep the "icon" label.
- Fix: `minimumInteractiveComponentSize()` inside the two composables; make `contentDescription` required and pass localized strings.

**B-13 `IvyIcon` default "icon" leaks into decorative and state icons** · upstream · M · low · none
- `temp/old-design/src/main/java/com/ivy/design/l1_buildingBlocks/IvyIcon.kt:26` `contentDescription: String = "icon"` (also `:48` and legacy `IvyIcon.kt:17`) — 67 of 69 call sites rely on it: transaction type glyph, section expand arrow (no expanded/collapsed state), search icon, empty-state icons, all nine Settings rows.
- Impact: screen-reader users hear "icon, 10.00 BGN", "icon, Upcoming". Fix: default `contentDescription: String? = null`; `stateDescription` on the section divider.

**B-14 Category/account chips on transaction cards are 32 dp tap targets** · upstream · S · low · none
- `TransactionCard.kt:430` `.clickable {` on a 32 dp `ItemIconS` + 12 sp text. Fix: `clickable` outside an 8 dp vertical padding, or `minimumInteractiveComponentSize()`.

**B-15 Sort-modal rows have a fixed 64 dp height** · upstream · S · low · none
- `CategoriesScreen.kt:630` `.height(64.dp)` with 20 sp text + 16 dp padding: clips at fontScale 1.3. Fix: `defaultMinSize(minHeight = 64.dp)`.

**B-16 More-menu quick-access labels overflow on 360 dp phones** · upstream · S · low · none
- `feature/home/src/main/java/com/ivy/home/HomeMoreMenu.kt:569` `.defaultMinSize(minWidth = 92.dp)` × 4 per row = 368 dp before spacers. Fix: `weight(1f)` per button or `FlowRow(maxItemsInEachRow = 4)`.

**B-17 Planned-payment rule row cannot wrap** · upstream · S · low · none
- `feature/planned-payments/src/main/java/com/ivy/planned/list/PlannedPaymentCard.kt:246` `Text(` — two unconstrained uppercase texts in a `Row`; clipped at fontScale 1.3. Fix: `FlowRow` or one annotated string with `softWrap`.

**B-18 Off-scale hardcoded font sizes bypass `UI.typo`** · upstream · S · low · design
- `CategoriesScreen.kt:550` `balanceFontSize = 30.sp,` (type scale is 40/32/20/16/12); `SettingsScreen.kt:805/1006` `.copy(fontSize = 14.sp)`. Fix: `UI.typo.nH2` to match Accounts cards; `nC`/`nB2` for settings descriptions.

**B-19 Palette constants used where theme tokens exist** · upstream · S · low · none
- `temp/legacy-code/.../transaction/HistoryDateDivider.kt:90` `color = if (cashflow > 0) Green else Gray` (section income uses `UI.colors.green`); raw `Gray` in Budgets, Transactions, Planned empty states. Negative days are not distinguished (colour-only, same as "no data"). Fix: theme tokens; explicit "-" prefix for negative cashflow.

**B-20 Onboarding splash/login pads the navigation bar twice** · upstream · S · low · none
- `feature/onboarding/src/main/java/com/ivy/onboarding/steps/OnboardingSplashLogin.kt:151` `.navigationBarsPadding()` right after `.systemBarsPadding()` (line 150). Impact: bottom button floats ~16-48 dp above the bar. Fix: remove line 151.

**B-21 Reports loading state is a text overlay with no progress indicator** · upstream · S · low · none
- `ReportScreen.kt:101` `if (state.loading) {` — full-screen blur with "Generating report…" in orange, no spinner, no cancel. Fix: `CircularProgressIndicator` + keep Close interactive.

**B-22 Categories/Budgets/Planned titles scroll away while Accounts has a frosted sticky toolbar** · upstream (vs own) · M · medium · design
- `CategoriesScreen.kt:140` `Text(` — title + Sort/Reorder live in the first list item and a legacy `BackBottomBar`; the owner's Accounts tab uses `FrostedHeaderScaffold` + `frostedPanel` (`AccountsTab.kt:164-176, 751-783`).
- Impact: Sort/Reorder disappear on scroll; Accounts → Categories feels like two apps.
- Fix (if the owner wants the frosted language everywhere): wrap Categories, Budgets, Planned payments in `FrostedHeaderScaffold` from `shared/ui/core/.../haze/FrostedGlass.kt:103`.

**B-23 Category cards order Expenses | Income; account cards order Income | Expenses** · upstream · S · low · design
- `CategoriesScreen.kt:423` `label = stringResource(R.string.month_expenses),` first; Accounts uses `IncomeExpensesRow(income, expenses)` (`AccountsTab.kt:401-405`); confirmed in the dark snapshots. Fix: move `IncomeExpensesRow` to `shared/ui/core` and pick one order.

**B-25 Tappable rows with no ripple** · upstream · S · low · none
- `feature/budgets/src/main/java/com/ivy/budgets/BudgetScreen.kt:276` `.clickableNoIndication(rememberInteractionSource()) {` — also Transactions header/balance, Upcoming/Overdue headers, savings-goal row. Impact: taps seem ignored on a slow query, users double-tap. Fix: default ripple.

## 4. Findings: performance

### 4.1 Own code

**C1-01 Two nested Haze sources blur the whole tab every scroll frame** · own · M · medium · design
- `feature/main/src/main/java/com/ivy/main/MainScreen.kt:79` `.haze(` on the tab wrapper (source for the bottom bar) plus a second `.haze(...)` on each tab's LazyColumn (`HomeTab.kt:184`, `AccountsTab.kt:181`).
- Haze 0.7.3 re-draws the source content into a per-child RenderNode with a `RenderEffect` blur on API 31+; nested sources mean the list is recorded for the normal draw, again for the header child, and both again for the bottom-bar child; `noiseFactor = 0.05` adds a shader pass per child. Below API 31 it is a plain tint.
- Impact: per-frame GPU/record cost on every Home/Accounts scroll frame; the most likely own-code jank source on mid-range devices.
- Fix: one source: make the tab LazyColumn the only `haze` source and hand its `HazeState` to the bottom bar (hoisted); drop the noise; try 16-20 dp. Haze 1.x fixes it structurally but needs Compose 1.7 (dependency upgrade, out of scope unless the owner wants it).
- Measure: `dumpsys gfxinfo framestats` while flinging Home before/after removing one source.

**C1-07 Cards segment: `cardsNavigation(nav)` and the callback holders are rebuilt per recomposition, so every card face recomposes on any state change** · own · S · low · none
- `feature/accounts/src/main/java/com/ivy/accounts/AccountsTab.kt:249` `navigation = cardsNavigation(nav),` — a plain function creating five new lambdas per recomposition of the lazy item; `CreditCardsNavigation` is stable (compiler report) so its lambdas are compared by identity and always differ, `CreditCardsContent` never skips, and it rebuilds `CardStackCallbacks` (`CreditCardsContent.kt:61`) and the quick-action callbacks, so every `RevealableCard`/`QuickActionGrid` recomposes.
- Impact: a reveal swipe, card select, drawer toggle or `listed` threshold crossing recomposes all card faces (~10 Text nodes each plus `AsyncImage` for photo skins) instead of one.
- Fix: `remember(nav) { cardsNavigation(nav) }`; `remember(onEvent, navigation) { CardStackCallbacks(…) }`.

**C1-08 Accounts list items are un-keyed and `accountRows` is copied on every recomposition** · own · S · low · none
- `AccountsTab.kt:214` `AccountsSegment.ACCOUNTS -> items(state.accountsData) {` (no key); `AccountsViewModel.kt:124` `return accountRows.toImmutableList()` allocates a new list per `uiState()` call.
- Fix: `key = { it.account.id.value }`; store `accountRows`/`accountsData` as `ImmutableList` at assignment time.

**C1-10 Each `RevealableCard` is its own `BoxWithConstraints`** · own · S · low · none
- `feature/credit-cards/src/main/java/com/ivy/creditcards/ui/RevealableCard.kt:79` `BoxWithConstraints(modifier = modifier.fillMaxWidth()) {` only to compute `openOffset`; `CardStack` already knows the width. Fix: pass `openOffsetPx` down and use `Box`.

**C1-14 Segment pill thumb animates via a composition-read offset inside a `BoxWithConstraints`** · own · S · low · none
- `AccountsHeader.kt:142` `.offset(x = thumbOffset)` (state read in composition, per frame of the toggle, inside the frosted header). Fix: `offset { IntOffset(…) }` lambda; `onSizeChanged` instead of `BoxWithConstraints`.

**C1-11 Bottom bar FAB animation values are read in composition** · mixed (own frosted bar on upstream FAB) · S · low · none
- `feature/main/src/main/java/com/ivy/main/MainBottomBar.kt:134` `.offset(y = expandedBackgroundOffset)`; `fabRotation`, `buttonsShownPercent` likewise, so `BottomBar`, `TransactionButtons` and `FrostedTabsBar` (a blur consumer) recompose on every spring frame of the "+" menu. Fix: `offset {}`/`graphicsLayer {}` lambdas and `State<Float>` parameters.

**C2-06 Credit-card overview does two all-time scans per card and re-filters the result three times** · own · S · low · none
- `shared/domain/src/main/java/com/ivy/domain/usecase/creditcard/CreditCardsOverviewUseCase.kt:87` `(transactionRepository.findAllByAccount(cardId) + transactionRepository.findAllTransfersToAccount(cardId))` — both unindexed scans, every row mapped (with per-row `accountRepository.findById` in the mapper), then filtered twice and walked four more times in `CreditCardStatementCalculator`; recomputed on every `AccountChange` (C2-05).
- Fix: one query per card (`accountId = :id OR toAccountId = :id`) or one `IN (:cardIds)` query; indices from C2-02; ideally three `SUM` queries bounded by the statement date.

**C2-18 Card skin photo: downsample bounds only the width; `imagePath()` does directory I/O per resolve** · own · S · low · none
- `shared/data/core/src/main/java/com/ivy/data/skin/CardSkinImageStore.kt:52` `while (width / (sample * 2) >= maxWidth) sample *= 2` — a 3000×4000 portrait is staged at 1500×2000; `imagePath()` lists the directory and calls `mkdirs()` on every mapping. Fix: sample on the long edge; cache `cardId → path`.

**C2-19 BIN dataset: 98 KB CSV parsed once into a retained singleton map** · own · S · low · none
- `shared/domain/src/main/java/com/ivy/domain/creditcard/BinDataset.kt:105` `context.assets.open(AssetFileName).bufferedReader().useLines(::parseBinCsv)` — lazy, once, on IO. Acceptable; optionally warm it when the add-card screen opens.

### 4.2 Upstream code (Compose runtime)

**C1-02 Home list callbacks are rebuilt with `then2`, so every visible `TransactionCard` recomposes on any Home recomposition** · upstream · S · low · none
- `feature/home/src/main/java/com/ivy/home/HomeTab.kt:219` `onPayOrGet = forward<Transaction>() then2 {` (five callbacks, lines 219-233) via `temp/legacy-code/.../frp/Composition2.kt:34`, which allocates a fresh function object per call; strong skipping memoizes lambda literals, not helper results, so `HomeLazyColumn` and every visible row recompose whenever `HomeUi` does.
- Impact: each `HomeUi` recomposition (header expand toggle, hide-balance timer, any state write in `reload()`) recomposes all on-screen rows (icon lookups, amount/date formatting). Visible stutter on header expand/collapse and after returning from EditTransaction.
- Fix: plain lambda literals `{ onEvent(HomeEvent.PayOrGetPlanned(it)) }`.

**C1-03 Every scroll delta on Home fires a ViewModel event and a coroutine** · upstream · S · low · none
- `HomeTab.kt:352` `onSetExpand(listState.firstVisibleItemScrollOffset == 0)` in `onPostScroll` → `HomeEvent.SetExpanded` → `viewModelScope.launch` (`HomeViewModel.kt:237`) per scroll delta. `expanded` is still used (`HomeHeader.kt:83` greeting alpha / mini balance row), so only the plumbing is wrong.
- Fix: `derivedStateOf { firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0 }` in the UI (as `AccountsTab.rememberUnfoldState` does at `AccountsTab.kt:835`), drop the event, the state field and the nested-scroll connection (also closes C1-19).

**C1-04 Header expand animation reads state in composition, recomposing the frosted header per frame** · upstream · S · low · none
- `feature/home/src/main/java/com/ivy/home/HomeHeader.kt:138` `.alpha(percentExpanded)` and `if (percentExpanded < 1f)` (line 157) recompose the header, re-measure the `FrostedHeaderScaffold` and the list's top padding every spring frame. Fix: `graphicsLayer { alpha = … }` with un-read `State<Float>`; keep `BalanceRowMini` composed and fade it.

**C1-05 Per-row resource lookup by name for every badge icon** · upstream · S · low · none
- `temp/legacy-code/src/main/java/com/ivy/legacy/legacy/ui/theme/components/ItemIcon.kt:219` `val itemId = context.resources.getIdentifier(` on every composition; 2-4 lookups per transaction row. Fix: a process-wide cache keyed by name/size, or `remember(iconName, size)`.

**C1-06 Amount/date formatting allocates `DecimalFormat`, `Currency` and `DateTimeFormatter` per row per composition** · upstream · S · low · none
- `temp/legacy-code/src/main/java/com/ivy/legacy/utils/AmountFormatting.kt:96` `private fun Double.formatFIAT(): String = DecimalFormat("#,##0.00").format(this)`; `IvyCurrency.kt:206` `Currency.getInstance(code)` after a linear `CRYPTO.find`; `HistoryDateDivider.kt:52` builds `DateTimeFormatter.ofPattern` twice per divider; `BalanceRow.kt:104` per account card. Fix: cached formatters (`ThreadLocal<DecimalFormat>`, maps), or pre-format in the ViewModel as `AccountsViewModel`/`CreditCardUi` already do.

**C1-09 `HomeViewModel.reload` writes ~10 state fields sequentially, a burst of recompositions on every return to Home** · upstream · M · low · none
- `feature/home/src/main/java/com/ivy/home/HomeViewModel.kt:293` `} then ::loadAppBaseData then ::loadIncomeExpenseBalance then` — `uiState()`'s `LaunchedEffect(Unit)` re-runs `reload()` on every re-entry, and each step is a separate snapshot write producing a new `HomeState` (up to ~8 recompositions and list re-layouts within a few hundred ms; rows flicker as history, upcoming, overdue arrive). Fix: compute into locals and commit once with `Snapshot.withMutableSnapshot` (as `CreditCardsViewModel.kt:145` does); skip the reload when nothing changed by observing `DataObserver.writeEvents`.

**C1-12 Blank first frame while `appLocked` is null; `appDesign(ivyContext)` allocated four times per root recomposition** · upstream · S · low · design
- `app/src/main/java/com/ivy/wallet/RootActivity.kt:108` `null -> { // display nothing`; `appDesign(ivyContext)` at lines 112, 133, 147, 150 returns a fresh anonymous `IvyWalletDesign` each time. Fix: see C2-09; `remember(ivyContext) { appDesign(ivyContext) }`.

**C1-13 Keyboard inset is read in composition and animated twice in `IvyModal` and `EditBottomSheet`** · upstream · M · medium · none
- `temp/legacy-code/src/main/java/com/ivy/legacy/ui/component/edit/core/EditBottomSheet.kt:128` `val keyboardShownInsetDp by animateDpAsState(` fed by the IME inset read in composition and then tweened; same in `IvyModal.kt:92`. Impact: amount/category/account sheets "snap then slide" when the keyboard opens, with per-frame recomposition. Fix: `imePadding()`/`WindowInsets.ime` and animate only `percentExpanded`.

**C1-15 CustomerJourney cards allocate a `Paint` and a software shadow layer on every draw** · upstream · S · low · none
- `feature/home/src/main/java/com/ivy/home/customerjourney/CustomerJourney.kt:84` `.drawColoredShadow(cardData.background.startColor)` → `ComposeExt.kt:115` `val paint = Paint()` + `setShadowLayer` inside `drawBehind`. Fix: `remember { Paint() }` or `Modifier.shadow(...)`.

**C1-16 `TransactionCard` does four linear account lookups per row and one in the click lambda** · upstream · S · low · none
- `temp/legacy-code/.../transaction/TransactionCard.kt:122` `baseData.accounts.find { it.id == transaction.accountId }?.currency` (also 126, 315, 344, 113). Fix: resolve once per row with `remember`, or a `Map<UUID, Account>` in `AppBaseData`.

**C1-17 `TransactionsScreen` rebuilds `AppBaseData`/`LegacyDueSection` inside the LazyColumn content lambda; whole list clipped to a rounded shape** · upstream · S · low · none
- `feature/transactions/src/main/java/com/ivy/transactions/TransactionsScreen.kt:403` `baseData = AppBaseData(` (lines 403-425); `.clip(UI.shapes.r1Top)` at line 306. Fix: `remember` the holders; draw the rounded corners as a background.

**C1-18 `EditTransactionScreen` creates a new `FocusRequester` every recomposition** · upstream · S · low · none
- `EditTransactionScreen.kt:267` `val titleFocus = FocusRequester()`. Fix: `remember { FocusRequester() }`.

**C1-19 Home nested-scroll connection is remembered with no keys** · upstream · S · low · none
- `HomeTab.kt:345` `val nestedScrollConnection = remember {` — latent staleness only; disappears with C1-03.

### 4.3 Upstream code (data, startup, APK)

**C2-02 No indices on any table: every hot-path query is a full scan + sort** · upstream · M · low · **schema**
- `shared/data/core/schemas/com.ivy.data.db.IvyRoomDatabase/132.json:194` `"indices": [],` (13×). Measured: 55 of 75 DAO `SELECT`s are `SCAN`; every `transactions` list query also sorts through a temp B-tree.
- Impact: linear-in-table-size latency for Home history, Accounts, Transactions, Planned payments, Loans, Search; multiplied by the per-account and per-row patterns below.
- Fix: version 133 with `@Entity(indices = …)` and a migration of `CREATE INDEX IF NOT EXISTS`: `transactions(isDeleted, dateTime)`, `(accountId, dateTime)`, `(toAccountId, dateTime)`, `(categoryId, dateTime)`, `(dueDate)`, `(recurringRuleId)`, `(loanId)`, `(loanRecordId)`; `tags_association(associatedId)`; `loan_records(loanId)`. Export `133.json`, add a `MigrationTestHelper` 132→133 androidTest. Backup JSON is unaffected (indices are not serialised). **Needs the owner's approval (schema change).**

**C2-01 Home recomputes totals with 4 full `transactions` scans per account, sequentially before the list** · upstream · M · medium · design
- `feature/home/src/main/java/com/ivy/home/HomeViewModel.kt:323` `val incomeExpense = calcIncomeExpenseAct(` — per included account two range queries (`AccTrnsAct`), then `calcWalletBalanceAct` (line 331) two all-time queries per account, every row mapped to the domain model only to be summed; all before the history loads.
- Impact: empty balance/history for hundreds of ms to seconds on big DBs; repeats on every period change and planned-payment action.
- Fix: two aggregate `GROUP BY accountId, type` queries (and the transfer-in equivalent); load totals, history and due sections concurrently and publish each as it arrives. "Design" only in the sense that it changes the loading order the user sees.

**C2-03 N+1 account and exchange-rate lookups per transaction in history dividers and due sections** · upstream · M · low · none
- `temp/legacy-code/src/main/java/com/ivy/legacy/domain/action/transaction/TrnsWithDateDivsAct.kt:30` `getAccount = accountDao::findById then { it?.toLegacyDomain() },` — one `SELECT * FROM accounts WHERE id = ?` per income/expense row, 1-2 rate queries per foreign-currency row, tags per transaction; same shape in Home upcoming/overdue, Transactions and Search.
- Impact: a month with 300 transactions = 300-900 extra round-trips on Home load.
- Fix: load accounts and rates once per load into maps and pass map-backed lambdas; batch tags once per list.

**C2-04 `foldTransactions` is O(n²)** · upstream · S · low · none
- `temp/legacy-code/src/main/java/com/ivy/legacy/domain/pure/transaction/FoldTransactions.kt:38` `transactions = transactions.drop(1),` in a recursion (also `:71`, `:120`): n list copies per fold, under every balance/income/expense computation. Fix: a plain loop accumulating one `BigDecimal` per value function; public signatures unchanged.

**C2-05 Accounts tab: per-account all-time + range scans; reorder triggers N saves and N reloads** · mixed · M · low · design
- `feature/accounts/src/main/java/com/ivy/accounts/AccountsViewModel.kt:231` `val accountsDataList = accountDataAct(` (2 all-time + 2 range scans per account); `reorder` saves one by one (line 202), each save posting a `DataObserver` event that restarts the whole load (`collectLatest`, line 74), then an explicit `startInternally()`.
- Fix: aggregate queries from C2-01; `saveMany` in `reorder`; drop the manual restart; debounce the observer.

**C2-07 Transactions screen (account mode): the same due query runs six times and the balance twice** · upstream · S · low · none
- `feature/transactions/src/main/java/com/ivy/transactions/TransactionsViewModel.kt:418` `accountLogic.calculateUpcomingIncome(initialAccount, range)` — six `ioThread` hops each re-querying `findAllDueToBetweenByAccount`; account fetched twice; ~12 scans per open. Fix: fetch upcoming/overdue once and derive the sums; load history concurrently.

**C2-08 Search loads and maps the entire `transactions` table on every keystroke** · upstream · S · low · none
- `feature/search/src/main/java/com/ivy/search/SearchViewModel.kt:79` `val filteredTransactions = allTrnsAct(Unit)` → `findAll()` + whole `tags_association`, filtered in Kotlin, no debounce. Fix: a `LIKE` DAO query (a title-only one exists at `TransactionDao.kt:194`) with `.debounce(250)` + `collectLatest`.

**C2-09 Cold start: first frame is a blank dark window gated on Room open + two IO coroutines** · upstream · M · low · **dependency**
- `app/src/main/java/com/ivy/wallet/RootViewModel.kt:64` `val theme = settingsDao.findAll().firstOrNull()?.theme` — nothing is composed until `appLocked` is non-null (set after the second IO coroutine), the theme only after Room opens; `Theme.MaterialComponents.NoActionBar` (dark) has no `windowBackground`/splash items.
- Impact: perceived slow launch and a dark-to-light flash for light-theme users.
- Fix order: (1) `androidx.core:core-splashscreen` with `setKeepOnScreenCondition { appLocked == null }` (new dependency, owner decision); (2) read the app-lock/onboarding flags from `SharedPrefs` synchronously in the VM init; (3) persist the last theme in `SharedPrefs` and apply it immediately.

**C2-10 Cold start: three app-widget broadcasts on the main thread before `setContent`; balance widget recomputes the wallet balance on every launch** · upstream · S · low · none
- `app/src/main/java/com/ivy/wallet/RootActivity.kt:164` `WalletBalanceWidgetReceiver.updateBroadcast(this)` (plus two more, `setupApp()` lines 162-164). Fix: run after first draw; refresh widgets from data-change points; cache the balance for the widget.

**C2-11 Cold start: WorkManager initialised and periodic work re-enqueued on every launch** · upstream · S · low · none
- `RootViewModel.kt:103` `transactionReminderLogic.scheduleReminder()` — the manifest removes `androidx.startup.InitializationProvider` (line 58), so WorkManager initialises on demand here (own Room DB + JobScheduler) while Home loads. Fix: a once-flag in `SharedPrefs` and defer like `MigrationsManager.kt:30`.

**C2-12 Loans tab: one `loan_records` query per loan** · upstream · S · low · none
- `feature/loans/src/main/java/com/ivy/loans/loan/LoanViewModel.kt:397` `val loanRecords = ioThread { loanRecordDao.findAllByLoanId(loanId = loan.id) }` inside a per-loan map. Fix: `findAll()` once and `groupBy`; index from C2-02.

**C2-13 Onboarding PNGs live in density-less `drawable/` and are upscaled 2.75-4× at decode** · upstream · S · low · none
- `feature/onboarding/src/main/java/com/ivy/onboarding/steps/OnboardingAccounts.kt:118` `painter = painterResource(id = R.drawable.onboarding_illustration_accounts),` — 1024×742 RGBA PNGs decode to ~27 MB (xxhdpi) / ~48 MB (xxxhdpi) bitmaps. Fix: `drawable-nodpi` + lossy WebP (≈60-100 KB each).

**C2-14 28 TTF fonts in source twice; only 11 referenced** · upstream · S · low · none
- `app/build.gradle.kts:47` `isShrinkResources = true` does **not** remove them: measured in `app-demo.apk`, 17 TTFs (2.11 MB) survive because the code base uses `Resources.getIdentifier` (safe-mode shrinking); the debug APK carries all 28 (2.9 MB of Raleway alone) and both modules merge the same files. Fix: delete the 17 unreferenced TTFs and the duplicate `temp/old-design` font folder (≈1 MB off the release APK, ≈2.3 MB off debug).

**C2-15 All library locales are packaged; no `resourceConfigurations` filter** · upstream · S · low · none
- `app/build.gradle.kts:25` `generateLocaleConfig = true` with no `resourceConfigurations`: AppCompat/Material/Compose/Biometric strings for ~85 locales stay in every APK. Fix: `resourceConfigurations += listOf("en", … the 17 shipped codes …)`.

**C2-16 R8: backup serialization is safe without extra rules; the proguard file carries dead retrofit rules** · upstream · S · low · none
- `app/proguard-rules.pro:13` `-if interface * { @retrofit2.http.* <methods>; }` (no retrofit in the project); `-dontwarn coil.**` (Coil ships its own rules). kotlinx-serialization 1.7.1 bundles `META-INF/com.android.tools/r8/kotlinx-serialization-r8.pro`, so backup fields cannot be renamed. Fix: delete the dead lines; add `-keepattributes SourceFile,LineNumberTable` and keep `mapping.txt` per release.

**C2-17 No Baseline Profile / `profileinstaller`: library Compose profiles are never installed on side-loaded APKs** · upstream · L · low · **dependency**
- `gradle/libs.versions.toml:29` `android-gradle-plugin = { … version = "8.5.2" }` — no `profileinstaller`/`benchmark`/`baselineprofile` entries; the debug APK has no `assets/dexopt/`. AGP merges library `baseline-prof.txt` into non-debuggable builds, but without `androidx.profileinstaller` nothing installs it on an adb/side-loaded install, so Compose, layout and Room run JIT-cold on first launches. See §5 for the recipe.

**C2-20 `RepositoryMemo` has no negative cache** · upstream · S · low · none
- `shared/data/core/src/main/java/com/ivy/data/repository/RepositoryMemo.kt:59` `return items[id] ?: withContext(dispatchers.io) {` — `TransactionMapper` calls `accountRepository.findById` per row (`TransactionMapper.kt:47`); a miss (orphaned rows) re-queries per row with a dispatcher hop. Fix: memoise misses or pre-warm `findAll()` per batch.

## 5. Baseline Profile: verdict and recipe

**Verdict: yes, worth it, in two steps, both needing the owner's approval because they add dependencies.** This fork is installed by side-loading, which is exactly the case where library-bundled profiles are never applied (Play would do it through DM files).

1. **Cheap step (one dependency, expected double-digit % cold-start gain on Compose apps)**: add `androidx.profileinstaller:profileinstaller:1.3.1` to `:app`. Because `AndroidManifest.xml:55-58` removes `androidx.startup.InitializationProvider` wholesale (to fix HiltWorker), either re-add the provider with only the `ProfileInstallerInitializer` meta-data (and remove just the WorkManager initializer with `tools:node="remove"`), or call `ProfileInstaller.writeProfile(context)` from `IvyAndroidApp.onCreate` on a background thread. This installs the Compose/Room/Lifecycle profiles that AGP already merges into non-debuggable builds (confirmed: `app-demo.apk` contains `assets/dexopt/baseline.prof`, 6.8 KB). It does nothing for `debug` builds, so the owner would need to install the `demo` (minified, debug-signed) build to benefit; this is a distribution choice.
2. **Full step (L)**: `androidx.baselineprofile` Gradle plugin (AGP 8.5.2 is supported), a `:baselineprofile` module (`com.android.test` + `androidx.benchmark:benchmark-macro-junit4` + `uiautomator`) with a `BaselineProfileRule.collect(packageName = "com.wallet")` journey (seed the onboarding/app-lock prefs, then Home → Accounts → Credit cards → Transactions → add transaction), generated on a Gradle-managed `aosp-atd` emulator or the owner's phone; commit `app/src/release/generated/baselineProfiles/baseline-prof.txt`. The `nonMinifiedRelease` variant needs a signing config that does not read env vars (point it at `debug.jks`). Regenerate manually when screens change; CI generation is optional (needs KVM).

## 6. Phase 2 prerequisites (before any code change)

1. **Device baseline (needs the phone attached; record the Android API level, since Haze blurs only on 31+)**:
   ```
   adb shell am force-stop com.wallet.debug
   adb shell am start -W -n com.wallet.debug/com.ivy.wallet.RootActivity      # ×3 cold, note TotalTime
   adb shell dumpsys gfxinfo com.wallet.debug reset
   # fling the Home list for ~10 s, then:
   adb shell dumpsys gfxinfo com.wallet.debug                                  # Janky frames %, 90th/95th/99th percentile
   # repeat for the Accounts tab (frosted header) and the credit-cards segment (unfold)
   adb shell dumpsys meminfo com.wallet.debug                                  # TOTAL PSS, Graphics
   ```
2. **Snapshot gaps to fill with record-only Paparazzi tests before touching an upstream screen** (so Phase 2 can show diffs instead of silently re-recording): Edit transaction, Budgets, Planned payments (list + edit), Settings, Onboarding steps, Home more-menu, Transactions with data, Categories empty / no-results.
3. **Font-scale and size variants**: `shared/ui/testing/.../PaparazziScreenshotTest.kt` renders `PIXEL_6_PRO` only. Proposal: a second rule config (`DeviceConfig.PIXEL_6_PRO.copy(fontScale = 1.3f)` and a 360 dp-wide config) applied to the own-code tests first, so A-02, A-20, A-22, B-06, B-15-B-17 become verifiable.
4. **Scripts**: the measurement scripts live in the session scratchpad; if the owner wants them in the repo they go under `docs/scripts/` (not `ci-actions/`).
5. **Lint baseline**: regenerate `app/lint-baseline.xml` once (it references a module that no longer exists) so the Compose lints guard the current modules; that is a one-time noisy diff and is proposed as its own commit.

## 7. Prioritized plan (impact-to-effort, small phases, one phase per go-ahead)

Each phase lists its items, expected commits, verification and the named re-measurement. Items marked ⚑ need the owner's decision before they are started.

**Phase A: own-code quick wins (all S, low risk; about 6-8 commits)**
- Insets and feedback: A-01 (`imePadding` on the edit screen and pay sheet), A-08 (sensitive clip + "copied" snackbar), A-09 (toasts/snackbars for pay, mark-as-paid, delete, reorder; error kept in the sheet), A-10 (secrets error + Amex mask), A-06/A-07 (progress indicators, stable titles), A-16 (loading skeleton, no bare "₹").
- Accessibility and i18n: A-03 (48 dp targets), A-04 (merged card semantics + custom action), A-11 (string resources for descriptions and network names), A-17 (header consumes taps, traversal group).
- Small visual fixes: A-18 (lowercased date), A-19 (dot border, reorder text contrast), A-20 (pill min-height + ellipsis), A-22 (weighted cells + ellipsis), A-23 (badge min-size), A-25 (no summary when empty), C1-14 (offset lambda).
- Verification: `:feature:credit-cards:testDebugUnitTest`, `:feature:accounts` tests, Paparazzi verify/record with the diffs shown, detekt. Re-measure: `IvyIcon`/literal-description counts in own modules → 0; `imePadding` files 0 → 2; snapshot diffs reviewed.

**Phase B: Compose runtime hot paths (S/M, low risk; about 6 commits)**
- Own: C1-07 (remember navigation/callback holders), C1-08 (keyed accounts list, immutable rows), C1-10 (drop per-card `BoxWithConstraints`), C1-11 (FAB animation reads in lambdas).
- Upstream, Home/Transactions: C1-02 (plain lambdas instead of `then2`), C1-03 (+C1-19, `derivedStateOf` at-top), C1-04 (header alpha in `graphicsLayer`), C1-09 (`withMutableSnapshot` in `reload`), C1-05 (icon-id cache), C1-06 (formatter caches), C1-15, C1-16, C1-17, C1-18.
- Verification: unit tests of the touched modules, Paparazzi verify (no visual change expected), detekt. Re-measure: `dumpsys gfxinfo` jank % on Home fling and on Accounts; Layout Inspector recomposition counts of `TransactionCard` and `CreditCardFace` during a header toggle / card reveal (before vs after).

**Phase C: data layer without schema change (S/M, low risk; about 7 commits)**
- C2-04 (loop fold), C2-03 (map-backed lookups + batched tags), C2-07 (dedupe due queries), C2-08 (`LIKE` query + debounce), C2-12 (loans group-by), C2-20 (negative cache), C2-06 (single query per card), C2-05 partial (`saveMany`, no manual restart, debounced observer), C2-11 (WorkManager once-flag, deferred), C2-10 (widget broadcasts after first draw).
- Verification: `:shared:domain`, `:shared:data:core`, `:feature:home`, `:feature:transactions`, `:feature:search`, `:feature:loans` unit tests (add tests for the fold loop and the search query), detekt. Re-measure: Room query count per Home load (temporary `RoomDatabase.Builder.setQueryCallback` logging in debug) before/after; cold start `am start -W` TotalTime.

**Phase D: upstream UX fixes the owner meets daily (S, low risk; about 8 commits)**
- Correctness: B-01 (status-bar colour restore), B-05 (category fallback icon), B-20 (double nav padding).
- Feedback and motion: B-03 (delete/duplicate feedback with Undo), B-04 + B-08 (`animateItemPlacement`, "Paid" toast), B-21 (progress in Reports), B-25 (ripples).
- Layout at large fonts / small widths: B-06, B-15, B-16, B-17.
- Contrast and tokens: B-09 (tags), B-11 (Skip all), B-19 (theme tokens, explicit negative sign), ⚑ B-10 (green buttons: token or solid button).
- Accessibility: B-12 (circle buttons 48 dp + required descriptions), B-13 (`IvyIcon` default `null` + divider state), B-14 (chip hit box).
- Keyboard: B-02 (`imePadding` on EditTransaction/EditPlanned, M), C1-13 (IME-synced sheets, M).
- Verification: record-only snapshots from §6.2 first, then verify with diffs shown; detekt. Re-measure: `IvyIcon` call sites without description 67 → 0; ripple/contrast checked on device.

**Phase E: schema and aggregates ⚑ (M, low-medium risk; 2-3 commits; needs approval of the v133 migration)**
- C2-02 indices (v133, migration, `133.json`, androidTest), then C2-01/C2-05 aggregate `GROUP BY` queries and concurrent loading for Home and Accounts.
- Verification: migration test on a copy of a real backup restored to a debug build; all module tests; backup export/import round-trip unchanged. Re-measure: `EXPLAIN QUERY PLAN` SCAN count 55 → expected ≤ 20; Home load query count and wall time; `am start -W`.

**Phase F: startup and APK ⚑ (S-L; 4-6 commits; two items add dependencies)**
- ⚑ C2-09 `core-splashscreen` + synchronous prefs gating + persisted theme (C1-12 included), ⚑ C2-17 step 1 `profileinstaller` (then step 2 if the owner wants the full profile), C1-01 single Haze source (+ noise off), C2-13 WebP in `drawable-nodpi`, C2-14 font cleanup, C2-15 locale filter, C2-16 proguard cleanup.
- Verification: `assembleDemo` succeeds, backup/restore still works on the minified build (R8), `dexopt/baseline.prof` present, detekt. Re-measure: `apkanalyzer apk download-size` debug/demo; `am start -W` ×3; `gfxinfo` on Home fling.

**Phase G: design-decision items ⚑ (each needs a yes/no before it is started)**
- A-02 card face grows with font scale (or clamps it), A-05 Ivy modals vs M3 on the tab, A-13 OpenSans on the card face, A-14 skin-derived button/chip colours, A-15 animated segment switch, A-21 shorter field labels, A-24 radius tokens, A-12 translations (or declare English-only), B-18 category balance size, B-22 frosted headers on Categories/Budgets/Planned, B-23 income/expense order, B-24 Transactions-screen delete/edit for cards.

## 8. Open questions for the owner

1. **Schema change**: may Phase E add indices (DB v133 with a tested migration)? Backup format stays the same.
2. **New dependencies**: `androidx.core:core-splashscreen` (C2-09) and `androidx.profileinstaller` (C2-17 step 1); later the Baseline Profile plugin/benchmark module (C2-17 step 2). Haze 1.x would need Compose 1.7 and is **not** proposed.
3. **Distribution**: are you willing to install the minified `demo` build instead of `debug`? Baseline/library profiles and the resource shrinker only apply there.
4. **Design calls** (Phase G list): modal language on the Accounts tab (Ivy vs M3), OpenSans vs system font on the card face, frosted headers on Categories/Budgets/Planned, income/expense column order, green text buttons, animated segment switch, card-face height at large fonts, translations.
5. **Device**: which Android version is your phone on (Haze blurs only on API 31+), and can it be attached for the §6.1 baseline before Phase 2?

## 9. Changed in Phase 2

### Phase A: own-code quick wins (2026-10-21, 13 commits on `fable-experiment`)

| # | Commit | Items | Snapshots |
|---|---|---|---|
| 1 | `e6cbaf15` test(ui): font-scale and narrow-width snapshot variants | §6.3 | +14 new (LargeFont / Narrow variants) |
| 2 | `a1ff2c51` fix(credit-cards): keyboard insets on the edit screen and pay sheet | A-01 | none |
| 3 | `56da50e5` feat(credit-cards): skeleton while the cards load, no summary without cards | A-16, A-25 | `accountTab creditCards empty` re-recorded (summary gone); +`cards loading` |
| 4 | `322eb1c8` feat(credit-cards): progress while the card screens load, save and import | A-06, A-07 | +`edit loading`, +`details loading` |
| 5 | `9c1f5eae` feat(credit-cards): feedback after pay, delete, reorder and copy | A-08, A-09 | none |
| 6 | `8a28518e` fix(credit-cards): show secrets errors, CVV mask by network | A-10 | none |
| 7 | `2cb1a055` fix(credit-cards): 48 dp touch targets and card semantics | A-03, A-04 | none (visual sizes kept; the swatch row is below the fold of `edit design colour`) |
| 8 | `08232707` fix(credit-cards): translatable labels and descriptions | A-11 | 12 `edit *` re-recorded ("Network: VISA" → "Visa") |
| 9 | `48e6df68` fix(ui): frosted panels consume taps and are read first | A-17 | none |
| 10 | `ba1ed83d` style(accounts): header, badge, toolbar targets and breakdown fixes | A-18, A-19, A-20, A-23, C1-14, A-03 (toolbar) | all 16 `accountTab *` re-recorded (badge placement, thumb geometry; drawer ones also dot border + date case) |
| 11 | `c8672e16` style(credit-cards): quick-action cells share the drawer width, 48 dp buttons | A-22, A-03 (grid) | `cards revealed` default + narrow re-recorded |
| 12 | detekt fixes (formatting only) | | |
| 13 | this document | | |

Before/after images of every re-recorded snapshot: `extra/polish-diffs/phase-a/index.html` (gitignored; left = before, right = after, one folder per commit).

**Closed:** A-01, A-03, A-04, A-06, A-07, A-08, A-09, A-10, A-11, A-16, A-17, A-18, A-19, A-20, A-22, A-23, A-25, C1-14. **Deferred:** A-02, A-05, A-12, A-13, A-14, A-15, A-21, A-24 (Phase G design calls, as agreed); §6.5 lint-baseline regeneration moved to Phase D.

**Decisions and deviations from the plan**
- Commits 4 and 5 of the plan were merged into one (the preview/snapshot files are shared).
- The due-count badge no longer sits inline after the segment label (that forced "CREDIT CAR…" at font scale 1.3); it hangs off the label's top-right corner through a small measured layout (`BadgedLabel`) that pulls it in over the last letter when the half-pill is full, so it is never clipped. Visible at every font size; see the accounts deltas.
- The segment thumb now spans its half exactly: the old `BoxWithConstraints` maths subtracted the pill padding twice (4 dp narrow, 8 dp short on the right). This changes every Accounts snapshot slightly.
- Quick-action labels moved from a 10 sp override to the 12 sp caption token (A-22); the quick-action buttons are 40 dp circles inside 48 dp targets, each announcing its label (the label text is cleared from the semantics tree to avoid double reading).
- The "Quick actions" accessibility action lives in `RevealableCard` and animates the drag state to its anchor (the reveal is drag-driven; setting the ViewModel flag would not slide the card), and the grid behind a closed card is cleared from the semantics tree.
- Feedback uses the app's existing `Toaster` (no Snackbar infrastructure exists; adding one to the legacy tab would be a design change).
- Not done: A-16 `animateContentSize`, A-04 `stateDescription`, A-22 `OpenFraction` below 360 dp (the narrow snapshot shows the grid fits), colour-swatch descriptions (colours have no names).
- Coverage gap found: the `edit design colour`/`photo missing` snapshots render only the top of the form, so the design section is never pictured; a scrolled variant would make A-21 and the swatch targets visible.

**Verification:** `:feature:credit-cards:testDebugUnitTest` (incl. new tests: failed payment keeps the sheet, toasts on success/delete/reorder, photoImporting reset, CvvMask), `:feature:accounts:testDebugUnitTest`, `verifyPaparazziDebug` for credit-cards, accounts and home, root `detekt`, `:app:assembleDebug`: all green at the last commit. The device checks (keyboard, toasts, TalkBack, header taps) are still to be done when the phone is attached.

### Phase B: Compose runtime hot paths (2026-10-23, 11 commits on `fable-experiment`)

| # | Commit | Items | Snapshots |
|---|---|---|---|
| 1 | `02968383` perf(credit-cards): remember callback holders, drop the per-card BoxWithConstraints | C1-07, C1-10 | unchanged |
| 2 | `8347a1b4` perf(accounts): keyed account rows, immutable state lists | C1-08 | unchanged |
| 3 | `14ba484d` perf(main): bottom bar animations read in layout and draw | C1-11 | none cover it |
| 4 | `6b023082` perf(home): header expand state derived from the list, no per-scroll events | C1-03, C1-04, C1-19 | `Home Screen` re-recorded (see below) |
| 5 | `6fa21492` perf(home): plain callbacks, cached shadow paint, remembered focus requester | C1-02, C1-15, C1-18 | unchanged |
| 6 | `61ad942f` perf(legacy): cache custom icon lookups | C1-05 | unchanged |
| 7 | `4cd5c687` perf(legacy): cache currencies, number and date formatters | C1-06 | unchanged |
| 8 | `f6d7f4fd` perf(legacy): resolve a transaction's accounts once per row, hoist list holders | C1-16, C1-17 (clip kept) | unchanged |
| 9 | `1c2befba` perf(home): commit a reload in two writes instead of eight | C1-09 | unchanged |
| 10 | `0785f6b2` style: detekt formatting | | |
| 11 | this document | | |

**Closed:** C1-02, C1-03, C1-04, C1-05, C1-06, C1-07, C1-08, C1-09, C1-10, C1-11, C1-15, C1-16, C1-17 (except the list clip), C1-18, C1-19. **Deferred:** C1-12 (with the splash screen, Phase F), C1-13 (IME-synced legacy modals, Phase D).

**Decisions and behaviour changes to know about**
- Home "expanded" is now derived from the list position in the UI. Two side effects are fixes: a list resting on a later item at offset 0 no longer counts as "at the top", and the value is right from the first frame after a restored scroll position (the ViewModel used to start with `expanded = true`). The `Home Screen` snapshot changed because the preview had forced `expanded = false`; it now shows the real at-rest header (greeting instead of the mini balance row). Before/after: `extra/polish-diffs/phase-b/index.html`.
- `HomeViewModel.reload` writes the header fields immediately (month chip, name, theme, hidden flags) and everything else in one snapshot after all queries, with the customer-journey cards last. The list, balance and due sections now appear together on every return to Home instead of trickling in.
- The `TransactionsScreen` list keeps its rounded-top clip (replacing it with a shaped background would show scrolled cards in the two top corners).
- Caches are process-wide and keyed by the current locale (currency display names, number symbols, date patterns), so an in-app language change still formats correctly; the icon-id cache stores misses too; unknown currency codes no longer throw on every row.
- `Modifier.alpha` was replaced by `graphicsLayer` with `clip = alpha < 1f` to keep its clipping semantics.

**Verification:** every touched module's unit tests (`shared/ui/core` time formatter tests included), `verifyPaparazziDebug` for credit-cards, accounts, home, transactions, categories, loans, reports, disclaimer and shared/ui/core (all unchanged except the declared Home re-record), root `detekt`: green at `0785f6b2`. Runtime numbers still need the phone (§6.1 commands plus `adb shell dumpsys gfxinfo com.wallet.debug` after a Home fling and after opening/closing the "+" menu, and Layout Inspector recomposition counts of `TransactionCard` during a header crossfade).

## 10. Before/after measurements

| Measurement (same scripts as §2/§6) | Before (f7f0bea6) | After Phase A |
|---|---|---|
| `IvyIcon(` calls in main source / with a real description | 69 / 2 | 67 / 2 (the two own-code decorative uses became `Icon(…, contentDescription = null)`; the rest are upstream) |
| Hardcoded English `contentDescription` literals in own modules (`feature/credit-cards`, `feature/accounts`) | 4 | 0 (29 remain upstream: legacy-code 15, onboarding 6, contributors 4, releases 2, shared/ui 1, home/customer-journey 1) |
| Files using `imePadding` | 0 | 2 |
| Own-code touch targets below 48 dp (copy icon, reveal button, pill, toolbar icons, swatches, quick actions) | 6 kinds | 0 |
| Own-code screens with a loading state | 0 of 4 | 4 of 4 (cards segment, edit, details, payments) |
| Own-code actions with feedback (pay, mark-as-paid, delete, reorder, copy) | 0 of 5 | 5 of 5 |
| Paparazzi snapshots (credit-cards / accounts / total) | 28 / 12 / 82 | 44 / 16 / 102 (font-scale 1.3 and 360 dp variants, loading states) |
| Snapshot device configs | 1 (Pixel 6 Pro) | 3 (+ font scale 1.3, + 360 dp Nexus 5) |
| `EXPLAIN QUERY PLAN` SCAN / SEARCH | 55 / 20 | unchanged (Phase C/E) |
| Debug APK file / download size | 96.4 MB / 29.9 MB | unchanged (Phase F) |
| Device numbers (cold start, jank, memory) | not measured (no device) | not measured (no device) |

### Phase B (static; runtime numbers wait for the phone)

| Measurement | Before Phase B | After Phase B |
|---|---|---|
| `then2`-built callbacks in `feature/*` | 8 (all in `HomeTab`) | 0 |
| Animated values read in composition in `MainBottomBar` + `HomeHeader` (`.alpha`, `.rotate`, `.offset(y =`) | 5 | 0 (all in `graphicsLayer`/`offset {}`/`layout {}`) |
| ViewModel events per Home scroll delta | 1 (+1 coroutine) | 0 |
| State writes per Home reload | up to 8 separate | 2 (+1 for the journey cards) |
| `BoxWithConstraints` in `feature/credit-cards` | 2 | 1 (the stack) |
| Un-keyed `items(list)` in own modules | 1 | 0 (the remaining `items(count)` is an index-based swatch row) |
| Per-row `Resources.getIdentifier` / `DecimalFormat(…)` / `DateTimeFormatter.ofPattern` on the hot paths (`ItemIcon`, `formatFIAT/Crypto`, `formatLocal`, `IvyTimeFormatter`) | every composition | once per key, cached |
| Linear `accounts.find` per `TransactionCard` | 3 (+1 per click) | 2 |
| Compose compiler unstable classes (credit-cards / accounts / home / main) | 20 / 1 / 2 / 1 | 20 / 1 / 2 / 1 (unchanged, as expected) |
| Snapshots | 102 | 102 (Home re-recorded) |
