# Voice Scheduler

Offline, voice-controlled scheduler for people with ADHD. Kotlin, Jetpack Compose (Material 3 Expressive), Room, on-device SpeechRecognizer. Min Android 12. No cloud, no sync, no phone-calendar reading; calendar `.ics` files can be imported from Settings.

## Layout (each layer only knows the one to its left; see `ARCHITECTURE.md`)

| Layer | Path | Android? | Tested here? |
|---|---|---|---|
| core | `core/` – `ScheduleService`, `Parser`, `Outcome`, ports (`Clock`, `ItemRepository`, `BusyTimeSource`) | no | yes, 63 checks |
| logic | `app/.../logic` – `ContinuousLayout`, `IcsImport`, `StatusLine`, `Codec`, `VoiceWords` | no | yes |
| presentation | `app/.../presentation` – `Assistant`, `OutcomePresenter`, `Panel`/`UiState`, `HoldToTalk`, `Choices`, `SettingsModel`, `CalendarImport`, `Texts`, `CaptureSession`, `SavedLine`, ports `SpeechInput`/`SpeechOutput` | no | yes |
| platform | `app/.../platform` – `SpeechListener`, `Speaker`, `Reminders`, receivers, `Prefs`, `Threads` | yes | no |
| widget | `app/.../widget` – Glance widget, `WidgetRefresh`; `CaptureActivity` + `ui/CaptureScreen` (the capture bar) | yes | no (the logic behind them is) |
| data | `app/.../data` – Room | yes | no |
| ui | `app/.../ui` – thin `MainViewModel`, Compose screens, shared parts | yes | no |

Rules: decisions live in presentation/core; `MainViewModel` only owns threads, the hold gesture and state. All copy is in `Texts`. Choices (repeat, reminder lead time, duration, gap) are enums implementing `Labeled`, drawn by one generic `ConnectedGroup`. Sheets share `SheetBody`, `ActionRow`, `AppGroup`, `Section`, `ListRow`.

## Checks

Core: compile `core/src/main` + `core/src/test/.../AllChecks.kt`, run `sched.core.AllChecksKt`.
App logic: compile core main + `logic` + `presentation` + `app/src/test/.../LogicChecks.kt`, run `sched.app.LogicChecksKt`.

## Behaviour

Hold the mic, say a short sentence, release. No hands-free listening. Spoken replies only after spoken commands (can be muted). If offline voice is unavailable the app says so; there is no fallback. Proposals apply only on confirm and every change is undoable.

## NOT compiled

The `platform`, `data` and `ui` layers have never been compiled (no Android SDK in the authoring sandbox). Expect a first round of compile errors. Likely spots:
- Material3 pinned to 1.5.0 beside BOM 2026.09.00 (BOM maps to 1.4.0); `compileSdk 36` with `android.suppressUnsupportedCompileSdk=36`.
- Expressive APIs: `HorizontalFloatingToolbar`, `FloatingToolbarDefaults.vibrantFloatingToolbarColors()`, `VibrantFloatingActionButton`, `LoadingIndicator`, `ToggleButton` + `ButtonGroupDefaults.connected*ButtonShapes()`, `SmallExtendedFloatingActionButton`. `@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)` may need adding or removing.
- Hold-to-talk pointer handling in `NowScreen`; progressive blur via offscreen layer + `BlendMode`.
- Imports in `ReminderReceiver.kt` / `BootReceiver.kt` (split by hand).

## Known gaps

- Screen readers: Settings, Back, Type and mic have labels, but hold-to-talk itself is not operable by TalkBack. A tap-to-talk alternative would break the "no hands-free" rule, so it is a decision for the owner.
- The Info sheet (spoken schedule listing) reuses the Choose-sheet row style; it has no board on the design canvas.
- Copy lives in `Texts` rather than `strings.xml`; move it if you localise.
- Sleep time uses two sequential time-picker dialogs.
- Old V2–V4 boards remain on the design canvas.

## Capture rules (one pipeline, everywhere)

- A task with no length is saved at once with a fixed **15 min** (`Settings.defaultTask`). It is never asked about and is not a setting.
- Anything the person says is kept: "call mom at 4pm for half an hour" is 16:00-16:30; "call mom at 4pm" is 16:00-16:15.
- A flexible task is placed in the next free slot and saved immediately. The line shown afterwards says when it landed; Undo is one tap.
- Questions remain only where something is truly missing (title, date or time) or truly conflicting (clash, which one).
