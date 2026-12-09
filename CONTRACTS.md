# Contracts

What every kind of component does, decided once in the kit (or one pure rule), so a screen never decides it. A screen names
*what a thing is*; the contract below is *what it does*. Each row says where it lives and what guards it.

| Component | It always… | Lives in | Guard |
|---|---|---|---|
| Anything tappable | has a ≥48 dp target, ripples in its own shape, squares up when pressed | `tappable`, `AppSurface` | scan: no `clickable` outside the kit |
| Sheet (`AppSheet`) | announces its title when it opens and reads as one group; its handle follows a finger and closes it; a tap on a blank part drops the keyboard; its height eases | `KitSurface` | scan: no raw surfaces/sheets in screens |
| Layer over the timeline | is one of `None / Modal / Prompt`. **Modal** (forms, typing): a transparent scrim closes it on tap, the screen behind is hidden from a screen reader. **Prompt** (questions, results): the timeline still scrolls, but a tap on it closes the prompt instead of acting | `BottomLayer.decide` + `NowScreen` | table test `bottom layer` |
| Bottom of the screen | the toolbar, the "back to now" chip and the message are decided together: message and chip never show together, the chip only shows when nothing is open | `BottomLayer.decide` | same table test |
| Back | closes what is on top, one layer at a time | `Back.top`, `BackRoot` | test `back` |
| Text | is an `AppText(t, Type, Ink)`: a size from the type scale and a colour by meaning (Normal, Quiet, Accent, OnContainer, OnStrong, Inherit). Screens never pick a style or a colour for words | `KitText` | scan: no `MaterialTheme.typography`, no `Text(… color/style =`, no `LoadingIndicator(` outside the kit (the busy mark is `Busy`) |
| Colour of drawings | is a `Mark` (Accent, Ground, Tint, Quiet): the now-line, a chosen day, the veil. Screens never touch the colour scheme | `KitSurface` | scan: no `colorScheme` / `cs.` outside the kit |
| Time | is the app's `Clock`: nothing in screens or presentation reads the system clock, and the first `UiState` is built from it | `UiState.at`, `MainViewModel` | scan + test `clock` |
| Dates in words | are said by `Texts` (`dayTitle`, `monthTitle`, `weekdayInitial`, `weekdayName`), once | `Texts` | scan: no `DateTimeFormatter` / `getDisplayName` in screens |
| Pressed look | reads `rememberPress()`; nobody builds an interaction source | `KitInteraction` | scan |
| Dialog buttons | are `DialogButton(label, onClick)` | `KitButtons` | |
| Work off the main thread | goes through the view model's `background()`: IO thread, result on main, a failure becomes the "something went wrong" message (or a given one) and never a crash | `MainViewModel` | test `threads` |
| Text field | starts a sentence with a capital, drops focus on a blank tap, has one keyboard action | `AppTextField` | |
| Gestures (hold to talk, sideways swipe, tap-at-a-place) | are kit modifiers. A hold that is interrupted (call, system gesture, lost pointer) **cancels**, only a real lift sends | `KitInteraction` | scan: no `pointerInput` outside the kit |
| Empty timeline space | offers "New event" in a screen reader's actions menu (it cannot aim at a time) | `tappedAt` | |
| Switch row | is one control (a checkable list item); the switch only shows state | `SwitchRow` | |
| Time picker | has the dial/keyboard toggle; after the first step the left button goes back a step | `AppTimeDialog`, `TimeStepsDialog` | |
| Month | turns by swipe like days do; its title is a heading | `MonthOverlay` | |
| Notification | tapping it opens that item (not just the app); channel name from resources | `Reminders` | resource check |
| App | adaptive + themed (monochrome) icon, predictive back on, a long-press shortcut to capture, a widget preview | manifest, `res/` | test `manifest` |

## Wording

- The core never writes a sentence. `ScheduleService` returns `Say` facts (`Say.Skipped(title, day)`, `Say.NoSlotBeforeDeadline(length, deadline)`, …); `Texts.say` turns each into words, and `Texts.question(slot)` words the question for a missing piece. Wording is edited in one place, and a core test checks the meaning, not the English. Guard: test `words`.
- Times, dates and lengths are written by `Fmt` (shared by core and app), so "16:00" and "1 h 20 min" are one way everywhere.
- The command parser is rules for English. A second language needs its own rules as well as its own `Texts`; that is not a strings-only job.

## Deliberately not done

- **Drag a block to reschedule.** It would need a second way to do the same for a screen reader and for the keyboard; editing the time in the form is the one way for now.
- **Dragging a sheet from anywhere.** Only the handle drags: a drag on the body would fight scrolling lists and text selection.
- **Multi-line text fields.** A command or a title is one line.
- **A clear button in the field.** The system's own select-all/cut covers it.
- **Screenshot tests.** They need a decision on a device matrix and a place to keep the pictures.
