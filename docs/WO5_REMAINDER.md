# WO-5 Remainder (checkpoint `0afe8ab`, branch `r32/wo5-viewmodels`)

## Delivered in this checkpoint

- `ui/shell/OverlayController.kt` — §4.4 sealed `GlassOverlay` (TimerSheet, TaskSortMenu,
  ConfirmClearTrash, DeletedTaskSheet, ActivityMoreMenu, ActivityAddCardSheet, DiscardChangesPill,
  SettingsModal) + controller `stack`/`show`/`replaceTop`/`dismissTop`/`dismiss(predicate)`/`clear`.
- `ui/shell/GlassOverlayLayer.kt` — subscribes controller stack, routes activate/dismiss to owning VM.
- `ui/navigation/NavTarget.kt` — minimal `NavTarget` placeholder + `typealias FocusRoute` (WO-6 replaces with Navigation Compose).
- `ui/feature/{dashboard,tasks,activity,timer,settings,search,onboarding}/` —
  `<Name>ViewModel(container, savedStateHandle)`, `uiState: StateFlow<@Immutable UiState>`,
  action API, stateless `Screen(state, onAction, onNavigate)`. VMs read/write via
  `container.taskRepository` / `activityRepository` / `settingsRepository` / `timerCoordinator`
  (StateFlow + `combine`), never the old global facade.
- `TaskDraft` / `AddActivityDraft` bound to `SavedStateHandle` (`TaskDraftStore`,
  `AddActivityDraftStore`) with round-trip JVM tests.
- Tests: `OverlayControllerTest` (push/pop/replaceTop/dismiss(predicate)/clear/back-press priority),
  `TaskDraftSavedStateTest`, `AddActivityDraftSavedStateTest`, `SearchMatcherTest`.
- Lifecycle deps (`lifecycle-viewmodel-ktx/-compose/-runtime-compose/-savedstate` 2.9.4) added to
  `app/build.gradle.kts` and `tools/spec_lint.py` whitelist; new main files registered in spec_lint inventory.

CI on `0afe8ab`: Build APK **success** (583 unit tests, 0 failures; assembleDebug/Release; androidTest API34 success),
crash-check **success**. emulator-shots **failure** on API34 auto — same pre-existing WO-4 baseline
mismatches (`activity-merged` timer capsule HH:MM missing, `add-kind-menu`/`add-wheel-end`/`add-discard`/
`timer-sheet`/`activity-*`/`dashboard-recent-bars` not-on-page); static API30/API34 shots succeeded.
Base `16c32d0` shots run 50728507991 fails with the same set, so this checkpoint introduced no new shot mismatch.

## Remaining slice (not done this turn; do NOT merge to `r32/integrate` until complete)

1. **Migrate screen bodies** out of `ui/screens/**` into `ui/feature/<name>/` so each screen takes
   `UiState` + callbacks only (zero old-facade / bridge params). Affected main files (39) still reference
   the old facade: `MainActivity`, `ui/components/Hint.kt`, all `ui/screens/**` and `ui/screens/parts/**`,
   `ui/shell/{AppShell,AppOverlays,TopBars,BottomDock,BottomClusterParts,TimerSheet,parts/TimerSheetParts}.kt`,
   plus `core/{State,SettingsFacade,TaskSession,ActivitySession,TimerSession,OverlayFacade,SessionUiState,AppSelectors,Clock,DataModels,LocaleHelper,QuoteRotation}.kt`.
2. **Wire feature VMs in AppShell** via `viewModel(factory=...)` / `CreationExtras` supplying
   `AppContainer` + `SavedStateHandle`; replace old `UiBridge` overlay state with `OverlayController`;
   back-press chain: top overlay → sheet/screen back → dock/tab.
3. **Delete legacy files** (after screens no longer reference them):
   `AppStateViewModel.kt`, `core/State.kt`, `core/SettingsFacade.kt`, `core/TaskSession.kt`,
   `core/ActivitySession.kt`, `core/TimerSession.kt`, `core/OverlayFacade.kt`, `core/SessionUiState.kt`,
   `core/AppSelectors.kt`, `ui/shell/UiBridge.kt`, `ui/shell/AppOverlays.kt`.
   Remove their entries from `tools/spec_lint.py` `REGISTERED`; re-check all python gates.
4. **Rewire 32 existing JVM tests** that construct the old facade to target repositories / new VMs /
   pure selectors; keep baseline ≥567 green.
5. **Resolve WO-4 baseline shot mismatches** (timer capsule clock on `activity-merged`, etc.) so the
   final SHA emulator-shots run is green; this is tracked alongside WO-4 sign-off, not introduced here.
