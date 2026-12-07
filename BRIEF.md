# Offline Voice Scheduler (Android)

A small Android app to manage appointments, tasks and reminders by voice. It is a scheduling tool, not a chatbot. Everything runs on the device, with no internet, no accounts and no cloud.

## Who it is for
People with ADHD who lose track of time, struggle to start tasks, and forget things within seconds. Every product decision is checked against this:
- **Make time visible.** A proportional timeline (1 minute = 1 px), a "now" line, free time shown as real empty space, and a countdown to what is next.
- **Make starting easy.** The next item is shown large, with one obvious action.
- **One thing in focus.** The home screen shows what is next, not a full list. Unscheduled tasks sit in a quiet "Inbox" with just a count.
- **Capture faster than forgetting.** One tap on the mic, no fields first.
- **Few decisions.** The app proposes one slot. "Next option" is secondary.
- **No shame.** No red "overdue", no streaks, no guilt wording. A missed task reads "Still on your list" with three equal choices.
- **Decisions are the enemy.** At most three choices on screen, one clearly primary. Defaults come pre-selected (e.g. the duration you usually pick). Nothing blocks you from carrying on. Edits apply instantly with Undo, no Save button. Rarely used options (reminder, colour, delete) sit behind "More".
- **Sparse.** Show only what is still ahead today: finished items disappear. Hour grid lines are left out; only a few time labels show.
- **Predictable.** Same layout and button positions on every screen. Little motion, only to confirm that something happened.
- **Colour means something.** One accent marks what is next or new. Everything else is neutral. The user can colour an item by hand.

## Platform
- Kotlin, Jetpack Compose, Room, java.time, AlarmManager/NotificationManager.
- Min Android 12 (API 31). English only.
- Speech: the system's on-device `SpeechRecognizer` only. If the device does not support it, the app says so and the mic is disabled. No bundled models, no fallbacks.
- Voice only produces a text string. Typed input uses the same path.
- Spoken replies (Android text-to-speech) only when the command was spoken. Manual edits are silent. A mute setting. If offline voice data is missing, replies stay on screen.
- No widget in version 1.

## Screens (three, plus settings)
1. **Now:** a large "next up" card with time left, today's proportional timeline, an Inbox row, and the controls Type / Speak / Week.
2. **Capture:** the same layout while a command runs: text appears as it is recognised, the app asks at most one question, shows the proposed slot on the timeline as a dashed block, and confirms with one big button.
3. **Edit:** a bottom sheet for manual changes (title, day, start, duration chips, reminder chips, colour).

## What it does
- **Appointments:** create, update, move, cancel, query, daily/weekly view, conflict detection.
- **Tasks:**
  - Flexible: the user gives a duration, the app proposes a free slot.
  - Deadline: the app finds a slot before the deadline, or explains why it can't.
  - Recurring: daily, weekdays, weekly, monthly, every N days. Each occurrence has its own done state.
- **Reminders:** at a time, before an appointment, at task start ("time to start"), a heads-up before a transition, before a deadline. Snooze, quiet hours. One reminder by default; follow-ups are a single on/off switch. Dismissing never completes a task.
- **Missed tasks:** shown as "Still on your list" with Reschedule, Skip and Keep, equal weight, calm wording. Never moved automatically.
- **Now:** a "what is next" lookup powers the home card.

## Rules (enforced in one place)
1. Nothing overlaps. Nothing is scheduled in the past or inside sleep/blocked time.
2. Tasks are never split. Existing commitments are never moved without confirmation.
3. Search the next 24 h by default; ask before searching further (e.g. 7 days).
4. Leave free time: buffers between items and a daily cap on scheduled minutes.
5. Confirmation by risk: moves, cancels, deletes and flexible-task placement need confirmation. Simple adds and completions apply immediately with Undo.
6. Ask only for missing essentials. Learn default durations per task title so the question fades.

## Architecture
Two modules: `core` (pure Kotlin, no Android, tested on the JVM) and `app`.

- **Parser:** text in, a typed `Command` out. Deterministic. Knows nothing about storage, time zones or Android.
- **ScheduleService:** the only way to change the schedule. Voice, typed input, buttons and notification actions all call it.
- **Proposal, then commit:** every change returns a `Proposal`, and only `commit()` applies it. Confirmation, voice yes/no and undo all use this.
- **Slot finder:** a list of small constraints (sleep, busy time, deadline, earliest start). A new rule is a new constraint.
- **Reminders:** one function derives trigger times from an item. The alarm layer arms them, and a single "rebuild all" covers edits, reboot and time zone change.
- **Edges behind small interfaces:** Clock, ItemRepository, BusyTimeSource (calendar), ReminderScheduler. Real versions in `app`, fakes in tests.

## Data
- Each item has an optional colour (empty = neutral).
- Room is the source of truth. One item table with a `kind` (appointment, task) and type-specific fields. Recurrence and reminder rules are stored separately.
- Appointments mirror to a dedicated local calendar (event id stored, no duplicates). Tasks stay in the app.
- External calendar events are read-only busy time.
- Recurrence: store the rule, generate occurrences for a rolling 30-60 day window.
- JSON export/import, since there is no cloud backup.

## Build order
1. **Core:** parser, scheduler, recurrence and reminder derivation, with unit tests (no phone needed).
2. **App shell:** Room, schedule view, task list, confirmation card, reminders and snooze. Fully usable with typed input.
3. **Voice:** add the mic button and check it in Airplane Mode on a real phone.

## Done when
Works offline on Android 12+, voice commands create/move/cancel/query appointments and manage flexible tasks, proposals respect deadlines and existing commitments, nothing is split or moved or changed without approval, reminders survive a reboot, and nothing needs the internet.

## Not in scope
LLMs or any generative AI, cloud, accounts, sync, wake word, continuous listening, auto-splitting tasks, auto-rescheduling missed tasks, auto-moving appointments.
