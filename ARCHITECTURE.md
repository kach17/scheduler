# Architecture

Small on purpose: two Gradle modules, six layers, one rule. If a change needs a new layer, a framework or a second way of doing something that already has a place here, stop and ask the owner.

## The rule

Each layer may use only the layers on its left. Nothing uses a layer to its right.

```
core  <-  logic  <-  presentation  <-  platform / data / ui / widget
(Kotlin, tested)        (Kotlin, tested)          (Android, tested on the phone)
```

| Layer | Path | Owns | Must not |
|---|---|---|---|
| core | `core/` | what a schedule is: `Parser`, `ScheduleService`, `Outcome`, `Fmt`, ports | know Android or the app |
| logic | `app/.../logic` | pure helpers: timeline layout, `.ics` parsing, status, codec, yes/no words | know presentation, screens, Android |
| presentation | `app/.../presentation` | what to show and say: `Assistant`, `OutcomePresenter`, `Panel`, `CaptureSession`, `Texts`, settings model, ports for speech | know Android, screens, the phone |
| platform | `app/.../platform` | the phone: speech in/out, alarms, notifications, prefs, threads | hold decisions |
| data | `app/.../data` | Room storage behind `ItemRepository` | hold decisions |
| ui | `app/.../ui` | Compose screens, the thin `MainViewModel` | hold decisions or wording |
| widget | `app/.../widget`, `CaptureActivity` | the home-screen widget and the capture bar's window | hold decisions or wording |

The first three rows are checked by `LogicChecks` ("architecture: ..."). Run the checks from the project root.

## One place for each thing

| Thing | Lives in | Never |
|---|---|---|
| Changing the schedule | `ScheduleService` (voice, typing, buttons, notification actions, the capture bar all call it) | write to the repository directly |
| Understanding text | `Parser` | parse in a screen |
| Every word the user reads or hears | `presentation/Texts.kt` | a string literal in `ui`, `platform` or `widget` (checked) |
| Times and lengths as text | `core/Fmt` | format a time by hand |
| What a result looks like | `OutcomePresenter` -> `Panel` | decide in a screen |
| Sizes, gaps, colours, corners, motion, haptics | the kit: `ui/Kit*.kt` (tokens, `Role`/`AppSurface`, `Tone`, grouping, motion) | a number, colour, shape or animation in a screen (checked) |
| What Back closes, and how layers (screens, sheets, overlays) are closed | `presentation/Back.kt` decides, `ui/KitNav.kt` listens (once) | a `BackHandler`, a close button or an `onDismiss` on a screen (checked) |
| What the screens ask the phone for (mic, settings pages, files) | `ui/AppActions.kt`, provided once | passing it down as parameters |
| What a screen reader hears (headings, spoken labels, decoration, what is out of reach behind a panel), and what happens at large font sizes | the kit: `asHeading`, `spoken`, `decorative`, `inert` (`KitInteraction`), `CappedFontScale` (`KitLayout`), `ActionRow` stacking | `contentDescription` or a fixed-size shape around text on a screen (checked) |
| Where things sit on a hand-laid screen (the timeline) | the kit: `placedAt` (sides by padding, top by offset) | an `offset(` in a screen (checked): an offset on the sides runs past the screen's edge |
| Repeated screen pieces | the kit: `KitButtons`, `KitText`, `KitGroup` (rows, sections, choices), `KitSurface` (sheets, messages) | a second, similar component |
| Colours, shapes, type | `MaterialTheme` (dynamic colour) | a hard-coded colour, radius or font size |
| The capture bar's behaviour | `CaptureSession` (checked); the activity only draws and connects it | logic in `CaptureActivity` |
| Database work | off the main thread: `MainViewModel` or `Worker` | a Room call on the main thread |

## From a sentence to a change (inside `core`)

```
text -> normalize -> intent -> parts -> Command -> ScheduleService -> Outcome
        (clean up)   (which)  (when, length,  (typed)  (one handler     (data the
                              repeat, target)          per command)      app presents)
```

- **Intents** are one file each (`ShiftIntent.kt`, `SkipIntent.kt`, ...), listed in order in `Parser.kt`. Each has a cheap trigger and a builder; the first that claims the sentence and builds a command wins. `create` is last and takes the rest. The order is the precedence.
- **Parts** are facts in a registry (`Facts.kt`): each is read lazily, only when something asks for it, after the facts it depends on. The finders themselves are in `TimeText.kt`. Words the parser knows (kinds, connectives) are in `Vocabulary.kt`; shared phrasing (politeness, obligation, title cleanup) in `Phrasing.kt`. Date and occurrence arithmetic lives in `Calendar.kt`, used by both the parser and the service.
- **Effects** are declared once in `Effects.kt`: every command is `APPLY` (applied at once, with Undo), `CONFIRM` (moving or removing: always a proposal) or `READ`. `ScheduleService.conclude` is the only place that turns an effect into behaviour.
- **The corpus** (`core/src/test/.../Corpus.kt`) is every sentence we have met and how it must parse. `GAPS` lists what does not work yet.

Checks that keep this honest: the corpus, "intents: a sentence is claimed by one intent, or the overlap is declared", and "effects: every command does what effectOf declares".

## Two voice flows, kept apart on purpose

- **In the app:** hold the mic, speak, let go (`MainViewModel` + `HoldToTalk`). Never hands-free.
- **From the widget:** the capture bar listens for one sentence by itself (`CaptureSession`). The only hands-free place.

They look alike (both turn `SpeechEvent`s into an `Assistant` call) but differ in who decides when speech ends, so they are not merged. Both go through `Assistant.submit`.

## How to add things

- A new thing the app understands, in this order:
  1. add its sentences to `Corpus.kt` (what they should parse to);
  2. a `Command` type (`Command.kt`), and its effect in `Effects.kt` (it will not compile without one);
  3. an `Intent` in its own file, listed in `Parser.kt` where it must win; if the overlap check complains, reorder or declare the overlap in the check;
  4. a handler in `ScheduleService` that ends in `conclude(...)`, plus one example line in the "effects" check;
  5. its wording in `Texts`; its look through `OutcomePresenter`.
- A sentence the app got wrong in real use: add it to `Corpus.kt` (or `GAPS` if not fixed yet). Sentences it did not understand are kept on the phone in `files/unrecognised.txt`; nothing leaves the device.
- A new screen or sheet: draw it on the design canvas first, add a `Panel` case, reuse the kit; related things go in an `AppGroup` under a `Section` (2dp inside a group, corners by position, one container colour), never spaced by hand.
- A new setting: don't. Settings stay at four settings and one action (see APP_MAP.md).

## Deliberately not here

Dependency injection, more modules, a repository per screen, use-case classes, an event bus, a logging library. `Graph` in `SchedApp.kt` is the whole wiring.
