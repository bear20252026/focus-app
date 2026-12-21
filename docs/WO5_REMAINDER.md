# WO-5 Remainder (branch `r32/wo5-viewmodels`, HEAD after integrate merge `6007d04`)

## Baseline on `6007d04` (verified this turn)

- Local: JDK 17 + Android SDK `android-37.2` / build-tools 37.0.0 installed; `:app:compileDebugKotlin`
  and `:app:testDebugUnitTest` run locally. Baseline = **583 tests, 0 failures, 0 errors** (107 XML).
  Python gates all exit 0: `theme_lint`, `path_lint`, `spec_lint`, `color_gate`, `icon_gate`,
  `check_launcher_assets`, `tools/tests` unittest (8 OK).
- CI on `6007d04`: Build APK **success**, crash-check **success**; emulator-shots run still in progress
  at handoff (prior baseline `2d66551`/`0afe8ab` failed only on pre-existing WO-4 auto mismatches;
  static API30/API34 shots passed).
- Local env notes: Gradle must run with proxy env vars unset (`env -u http_proxy -u https_proxy ...`),
  `JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64`; `local.properties` (`sdk.dir`) is gitignored.

## Delivered so far (kept)

- `ui/shell/OverlayController.kt` — §4.4 sealed `GlassOverlay` (TimerSheet, TaskSortMenu,
  ConfirmClearTrash, DeletedTaskSheet, ActivityMoreMenu, ActivityAddCardSheet, DiscardChangesPill,
  SettingsModal) + controller `stack`/`show`/`replaceTop`/`dismissTop`/`dismiss(predicate)`/`clear`.
- `ui/shell/GlassOverlayLayer.kt` — subscribes controller stack, routes activate/dismiss to owning VM.
- `ui/navigation/NavTarget.kt` — minimal `NavTarget` placeholder + `typealias FocusRoute` (WO-6 replaces
  with Navigation Compose; do not pre-implement NavHost).
- `ui/feature/{dashboard,tasks,activity,timer,settings,search,onboarding}/` —
  `<Name>ViewModel(container, savedStateHandle)`, `uiState: StateFlow<@Immutable UiState>`, action API,
  stateless `Screen(state, onAction, onNavigate)`. Screen bodies are still placeholder `Box`es.
- `TaskDraft`/`AddActivityDraft` bound to `SavedStateHandle` (`TaskDraftStore`,
  `AddActivityDraftStore`) with round-trip JVM tests.
- Tests: `OverlayControllerTest`, `TaskDraftSavedStateTest`, `AddActivityDraftSavedStateTest`,
  `SearchMatcherTest`.
- Lifecycle deps (`lifecycle-viewmodel-ktx/-compose/-runtime-compose/-savedstate` 2.9.4) in
  `app/build.gradle.kts` and `tools/spec_lint.py` whitelist; new main files registered in spec_lint inventory.

## Onboarded cold-start bug — root cause + applied stopgap

Observation (WO-4): after completing onboarding, force-stop relaunch fell back to Onboarding.

Root cause: `AppState(container)` reads `container.settingsRepository.settings.value.onboarded`
**synchronously** to build the initial `Navigator` route. The DataStore-backed `settings` flow is
`stateIn(Eagerly, FocusSettings())`; on a cold launch the first file-backed emission can land after
the Activity/state is constructed, so `.value` is still the default snapshot (`onboarded=false`).
`Navigator` captures that once and never re-reads the late emission, so the app starts Onboarding.

Fix applied in `core/State.kt`: an init collector on the domain settings flow reconciles the startup
route — when persisted `onboarded=true` and the current route is `Route.Onboarding` with an empty back
stack, it `setTab(Route.Dashboard)`. Pure JVM / test paths inject no domain repository, so the collector
is not attached and existing behavior is unchanged (583 tests stay green). When the new root/feature VM
owns routing in the stateless slice, this reconcile should live there as a flow-driven initial route.

## Remaining slices (do NOT merge to `r32/integrate` until complete and final CI green)

1. **Expand feature UiStates/actions** off the retained core holders + `TimerCoordinator`. The current
   skeletons use domain models; the old screens consume core `Task`/`Record`/`DeletedTask`/`Stats`/
   `Summary`/`DayBucket`/`TimelineSegment` retained in `core/`. Decide one read-side type and keep
   conversions explicit; VMs must not reach back into the old facade.
2. **Migrate screen bodies** from `ui/screens/**` + `ui/screens/parts/**` into `ui/feature/<name>/`,
   each stateless `Screen(state, onAction, onNavigate)`; preserve layout, text, testTags, semantics,
   scroll state and visual equivalence so shot flows still match.
   - Main files still carrying `st.`/`bridge.` (call-site count): AddActivity 61, TaskDetail 35,
     parts/ActivityExtraCards 32, AppShell 30, TaskListScreens 27, parts/ActivityScreenListParts 23,
     parts/ActivityExtrasShareParts 21, TopBars 20, parts/ActivityScreenHeaderParts 19, AppOverlays 17,
     ThemeScreens 17, Dashboard 16, ActivityParts 16, SettingsScreen 15, BottomClusterParts 14,
     parts/ActivityExtrasOverviewParts 14, Onboarding 14, parts/SettingsParts 13,
     parts/TimerSheetParts 12, MainActivity 12, parts/ActivityAddCardSheet 10, TasksOverview 9,
     TimerSheet 8, SearchScreen 7, ActivityScreen 7, BottomDock 6, plus the parts with 2–4 sites.
3. **Wire feature VMs in AppShell** via `viewModel(factory=...)` / `CreationExtras` supplying
   `AppContainer` + `SavedStateHandle`; mount the new `OverlayController`/`GlassOverlayLayer`; retire
   `UiBridge` + `AppOverlays`. Back-press chain: top overlay → sheet/screen back → dock/tab.
4. **Drafts** stay in the SavedStateHandle stores and are wired into the Tasks/Activity VMs + screens;
   keep config-change / process-death round-trip tests green.
5. **Delete the 11 legacy files** after screens no longer reference them:
   `AppStateViewModel.kt`, `core/State.kt`, `core/SettingsFacade.kt`, `core/TaskSession.kt`,
   `core/ActivitySession.kt`, `core/TimerSession.kt`, `core/OverlayFacade.kt`, `core/SessionUiState.kt`,
   `core/AppSelectors.kt`, `ui/shell/UiBridge.kt`, `ui/shell/AppOverlays.kt`.
   Move shared types that other code still needs (`OverlayBridge`, `DayInfo`, `InMemoryCheckpointStore`)
   to a retained location before deletion; remove their spec_lint REGISTERED entries and re-check gates.
   `AppSelectors` is only referenced by `R27CrossPageLinkageTest.kt` — relocate those pure selectors to a
   retained pure-object holder and repoint the test.
6. **Rewire the ~32 JVM tests** that construct the old facade to core repositories / new VMs / pure
   selectors; preserve or strengthen assertions; keep ≥583 tests, never below 567.
7. **Resolve WO-4 baseline shot mismatches** (timer capsule HH:MM on `activity-merged`, the
   not-on-page `add-kind-menu`/`add-wheel-end`/`add-discard`/`timer-sheet`/`activity-*`/
   `dashboard-recent-bars`, dark valid-rate <90%) so the final SHA emulator-shots run is green on
   API34 auto/static + API30 static, Light/Dark ≥90%. Re-read the merged `tools/shots.sh` and shot flows
   before diagnosing; this is tracked alongside WO-4 sign-off, not introduced by WO-5.

## Acceptance greps (final must hold)

- `AppHolder|UiBridge|DesignDimens|GlassIntensity|NotoSc|TimerDriver|AppStateViewModel` in
  `app/src/main` = 0.
- `AppState` in `ui/feature` = 0.
- `rememberLayerBackdrop` / `layerBackdrop` calls only in `ui/shell/AppShell.kt` (GlassConfig/GlassSurface
  hits are comments or the `drawBackdrop` consumer).
- `Color(0x` in `ui/feature` = 0.
