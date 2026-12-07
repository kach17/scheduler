# Dev brief: Voice Scheduler (Android)

## Your job
Make this project **compile and run on a real Android 12+ phone, exactly as it is designed**. This is not a redesign or a feature pass. The code is complete and fixed in intent; the Android layers have never been compiled, so expect errors.

## What is verified and what is not
- `core/`, `app/.../logic`, `app/.../presentation`: pure Kotlin, compiled, tested (core 48 checks, app-logic checks). **Treat as correct.** Do not rewrite them. If a check fails, the change is wrong, not the check.
- `app/.../platform`, `data`, `ui`: never compiled. Fix compile errors here. Likely spots: Material3 Expressive APIs (version pinned 1.5.0 next to BOM 2026.09.00; `@OptIn` may need adding or removing), imports in `ReminderReceiver.kt` and `BootReceiver.kt`, the hold-to-talk pointer code and progressive blur in `NowScreen.kt`.

## Product in one paragraph
Offline, voice-controlled scheduler for people with ADHD. Hold the mic, say one short sentence, release. Everything on the phone. One thing in focus, few decisions, no shame wording.

## Hard rules (do not change or "improve")
1. **No hands-free listening.** Speech runs only while the mic is held.
2. **No speech fallback.** If offline recognition is missing, show the notice and offer typing. Do not add cloud or alternative engines.
3. **Spoken replies only after spoken commands**, and mutable in Settings.
4. **No network, no accounts, no sync, no analytics.** No INTERNET permission. No phone-calendar reading. Calendar `.ics` files are imported from Settings only.
5. **Proposals apply only on confirm; every change is undoable.** This lives in `ScheduleService`; do not bypass it.
6. **Settings stay at four rows.** Every extra setting is a decision for the user.
7. **No new dependencies** beyond what `app/build.gradle.kts` already lists, except to make it build.
8. **No new screens, features, animations, icons or copy.** All copy is in `presentation/Texts.kt`; change wording only if asked.

## Where things go
- Decisions and logic: `core` / `presentation` (pure Kotlin, no Android imports).
- `MainViewModel` stays thin: threads, hold gesture, screen state.
- UI uses the shared parts in `ui/Parts.kt` (`ActionButton`, `ActionRow`, `ListRow`, `SegmentedList`, `TrailingText`, `ConnectedGroup`, `SheetBody`, `SheetTitle/Text/Label`). If something looks repeated, use these; do not add a parallel component.
- Colours, shapes and type come from `MaterialTheme` (dynamic colour on). **No hard-coded colours, corner radii or font sizes.** Use real Material 3 Expressive components, not look-alikes.

## Design source of truth
The design canvas: https://claude.ai/artifact/9Kd5GgQUJq3pY3M7zk7Yjt (boards V5 to V7: Now, Holding, Scrolled, Confirm, Clash, Ask, NoSlot, Choose, Missed, MissedOne, Notice, Typing, Edit, EditMore, Settings, Gap, Import, FirstMic, FirstPack, FirstReminders). Older V2 to V4 boards are superseded; ignore them. The **Info** sheet (spoken schedule listing) has no board yet: it reuses the Choose-sheet row style. Where code and canvas disagree, tell the owner; do not decide.

## Layout rules that matter visually
- Timeline is continuous, 1.5 dp per minute, min block 64 dp (`ContinuousLayout`).
- Capture sheets are non-modal and leave a 112 dp zone at the bottom so the mic can be held to answer. Edit, EditMore, Gap and Import are modal.
- Hold under 350 ms shows a hint only and sends nothing.

## Do not
Add a hands-free or wake-word mode, tap-to-talk, a tutorial, onboarding extras, a widget, themes, gamification, streaks, or any "missed/overdue" shaming wording. Do not add logging libraries, DI frameworks or architecture layers. The structure is deliberate.

## Report back
1. What you changed to make it compile (file list, one line each).
2. Anything that did not behave like the canvas, with a screenshot.
3. Open question already known: TalkBack cannot operate hold-to-talk; leave as is until the owner decides.

## Definition of done
Builds clean, installs on an Android 12+ device, first-run works, hold-to-talk creates an item, undo works, reminder fires, `.ics` import adds events, core and app-logic checks still pass.
