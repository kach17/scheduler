# Material 3 Expressive: where each part stands

Pinned to Material 3 `1.5.0-alpha17`, checked 2026-12-09 against that release's API listing (androidx source of 2026-04-13) with `tools/apicheck.py`, which reads every stock call in `app/` against the real listings (names, parameters, arity, missing functions).

**Why alpha17 and not newer.** From alpha18 on, Compose is built against compileSdk 37 and needs Android Gradle plugin 9.1 or newer (1.5.0 stable fails the AAR metadata check on AGP 8.7.3 and compileSdk 36). alpha17 is built against compileSdk 35 (minimum AGP 8.6), so it builds with this project. To move to 1.5.0 or later, update AGP to 9.1.1+ and compileSdk to 37 first; the time picker and field shape rows below then change. Material 3 Expressive is still evolving, so each part lives behind one kit function and is changed in one place.

| Part | Kit function | State |
|---|---|---|
| Theme, spring motion scheme | `SchedTheme` (`MaterialExpressiveTheme`, `MotionScheme.expressive()`) | in |
| Emphasized type (focal and selected text) | `KitText`, `Timeline` | in: `*Emphasized` styles, no hand weights (scan enforces) |
| Buttons: Medium size, shape morph on press | `ActionButton`, `AppIconButton`, `AppTextButton` | in |
| Button group: pressed button grows, neighbours give way (spring) | `ActionRow` | in, built from the weights; the stock `ButtonGroup` is not used because it hides buttons it cannot fit |
| Large flexible top bar, collapsing | `CollapsingScreen` (Settings) | in |
| Small top bar with title and subtitle (Now) | `AppTopBar` | in: the date title is tapped and dragged inside the stock bar |
| Text fields: rounded shape | `AppTextField` | in, with the theme's extra-large shape (`roundedShape` arrives after alpha17) |
| Time picker | `AppTimeDialog` (`TimePickerDialog`) | in, standard dialog with the dial/keyboard toggle; the vibrant Expressive one arrives after alpha17 |
| Dimming eases with the theme spring | `Modifier.dimmed` | in |
| Press morph on blocks and day cells; open block rounder | `AppSurface` (`settleShape`), `pressDisc` | in |
| One decorative shape (cookie) on the first-run tile | `heroShape` | in |
| Standalone sheet, loading indicator, wavy progress | | not used |

## Checks that stand in for a build

`tools/apicheck.py <androidx checkout at the pinned version> app/src/main/kotlin core/src/main/kotlin` reads every stock Compose, Glance and Activity call against the real API listings. It needs a checkout of androidx at the release matching the pinned version (its `api/current.txt` files), so it is run by hand when a library is bumped. The suite (`LogicChecks`) also checks, without a build, that every `android:` resource reference is on a verified list and that every named app resource exists. CI is still the final check.


## Behaviour contracts

What each kind of component *does* (layers, sheets, text, gestures, fields, back) is in [CONTRACTS.md](CONTRACTS.md). The look is
decided by this file's tables; the behaviour by that one. New checks: no `pointerInput` and no `MaterialTheme.typography` outside the kit,
the `BottomLayer` table test, and a manifest check (adaptive themed icon, predictive back, shortcut target exists).
