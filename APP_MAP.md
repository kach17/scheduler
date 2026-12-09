# App map

What each screen is for, how people reach it, how it behaves, and what Settings contains. `BRIEF.md` says who the app is for and the rules; this file says how the pieces fit. A screen or setting that is not here does not get built.

## The test every screen passes
From the brief, as questions: Does it make time visible? Does it make starting easy? Is there one thing in focus? Does it add a decision? Does it shame? Is it predictable (same place, same button, same way out)? Anything that adds a decision needs a reason written here.

## Ways in
| From | Lands on | Notes |
|---|---|---|
| Launcher icon | Now | First ever launch: the three first-run steps, then Now. |
| Widget, tap an item | Now, with that item's edit sheet open | |
| Widget, tap the mic | Capture bar over whatever was on screen | Never opens the app. Closes itself when anything else comes to the front. |
| Reminder notification | Done / Snooze act in place | Neither opens the app. Dismissing never completes a task. |
| Reboot, time change, update | Nothing visible | Reminders are rebuilt in the background. |

## Screens
| Screen | Its one job | Leaves by |
|---|---|---|
| **Now** | Show where the day is and what is next. | It is the root: Back leaves the app. |
| **Sheet** (docked, one at a time) | Answer, confirm, list or edit one thing, without leaving Now. | Swipe, tap outside, Back, or its own decision button. |
| **Modal sheet** (More options, Import) | A decision that needs the whole attention. | Same as above. |
| **Month** | Jump to another day. | Tap a day, tap outside, or Back. |
| **Settings** | Change how the app plans and behaves. Rarely visited. | Back arrow or Back. |
| **First run** (3 steps) | Get the permissions that make the app useful, nothing else. | Forward only; Back leaves the app. |
| **Capture bar** | Say or type one sentence. | Done by itself, or tap outside. |

## Journeys
1. **First run.** Microphone, then (only if the speech pack is missing) language pack, then reminders. Each step can be skipped except the first.
2. **Capture by voice.** Hold the mic, speak, let go. A sheet proposes, or the thing is saved with Undo. Wrong is fixed by Undo or by saying "no, Thursday".
3. **Capture by typing.** Type opens the sheet with a field. Same path as voice after that.
4. **Add by tapping the timeline.** Tap an empty time, a form opens at that time.
5. **Change something.** Tap its block, the form opens. Changed and closed any way but a button: it comes back via Restore.
6. **Missed things.** "Still on your list": three equal choices, never automatic.
7. **Something is not working** (mic off, speech pack missing, notifications off, exact alarms off). Shown once as a short message with the fix, and kept under Setup in Settings until it works. Never blocks the app.
8. **Bring in a calendar file.** From Settings, preview, then add with Undo.

## Conditions, and what happens in each
One table, all screens together. "Today" is what the code does now, read from the source. Every earlier gap is now closed.

| Condition | What the person should see | Today |
|---|---|---|
| **First use, nothing planned** | Now shows the empty hint. The widget says "Nothing planned" with its mic. | Hint appears. It waits for the first load, so it does not flash. |
| **Mic permission never asked** | First run asks. | OK. |
| **Mic permission denied once** | Holding the mic asks again, once. | OK. |
| **Mic permission denied for good** (system won't ask again) | A short message on Now: "Microphone is off", with a button to the app's settings page. | The press now says "Microphone is off" with the fix. |
| **Speech service missing or off** | The mic looks unavailable. Pressing it says so and offers the fix. Type works. | Message and fix appear, and the mic is dimmed. |
| **Voice fails mid-sentence** | One short message: "Voice isn't working right now. You can type instead." | OK. |
| **Nothing heard / too short** | Nothing saved. Too short says "Hold the mic, say it, then let go." | OK. |
| **Sentence not understood** | "I didn't catch that", with an example. Kept on the phone for improving the parser. | OK. |
| **Notifications off** | Creating a reminder says it won't sound, with the fix. Settings lists it under Setup. | OK at the moment of creating one. A small dot on the Settings button shows while anything under Setup needs doing. |
| **Exact alarms off** | Same as notifications. | OK (same path). |
| **No free time found** | "No free time found", the reason, and Look further if there is more to search. | OK. |
| **Widget mic tapped without mic permission** | The app opens with the same "Microphone is off" message. | The app opens and shows it (a flag on the intent). |
| **Calendar file unreadable** | "I couldn't read that file." | OK. |
| **Calendar file has nothing new** | The preview says 0 new events and offers nothing to confirm. | OK. |
| **Unexpected error** (database, anything) | "Something went wrong. Please try again." | Caught in one place (the ViewModel's `run` and `refresh`); the screen stays. |
| **Reboot, time zone or clock change** | Reminders and the widget rebuild themselves. | OK. |
| **Rotation, theme change, process death** | Nothing lost that matters; an open form keeps its draft. | Improved (saved state, form draft). Process death still returns to Now. Needs a device check. |
| **Large font, TalkBack, right-to-left, landscape** | Everything readable and reachable. | **Not checked.** |

## Settings, planned
Guideline used: Android's own: important first, brief titles, show the value, group by topic, no repeating of phone-level settings, no actions disguised as settings, few of them.

**Order and content**
1. **Setup** (only while something needs doing): Microphone, Speech service, Notifications, Exact alarms. Each row: what is wrong, one tap to the fix.
2. **Planning**
   - **Sleep hours** — row, shows "22:00 – 07:00", opens the two time pickers. Nothing is planned inside it.
   - **Spacing** — row, shows the current choice, opens a short list of choices. Space kept free around each item.
3. **Look**
   - **Theme** — row, shows System / Light / Dark, opens a short list of choices. Kept at the owner's request, although the phone has its own setting.
4. **Voice**
   - **Spoken replies** — switch. After you speak a command.
5. **Calendar**
   - **Import a calendar file** — an action, so it reads as one: chevron, no value.
6. Footer: "Everything stays on this phone."

**What changes from today**
| Today | Becomes | Why |
|---|---|---|
| Theme: three buttons inline | Theme: a row that shows its value (kept) | Same pattern as the other rows. Removed for a day, then restored on request. |
| Countdown switch | Removed. Always on. | "Make time visible" is the point of the app, not a preference. |
| Gap between things: three buttons inline | Spacing: a row that shows its value | Same pattern as every other row. |
| Section names Day / Look / Voice / Calendar | Planning / Look / Voice / Calendar | "Day" said nothing; "Look" stays, holding Theme. |
| Spoken replies: switch | unchanged | |
| Import row | unchanged, in Calendar | It is not a preference but nothing else would find it. |

That leaves three choices and one switch (Sleep hours, Spacing, Theme, Spoken replies), which keeps the rule that settings stay few.

## Decisions (settled)
1. The edit form keeps one Save/Add button; the brief says so.
2. Motion stays (slides, sheets, listening veil); the brief says "motion explains where things come from and go".
3. Settings are four settings (Sleep hours, Spacing, Theme, Spoken replies) and one action (Import); the brief says so.
4. Colour is dropped from the brief (not in More options).
5. Hold-to-talk stays; tap-to-toggle only if testing shows the need.

## Order of work (done except the device pass)
1. **Conditions.** Fix every **gap** above: mic denied for good (message and fix), widget mic without permission, the mic's unavailable look, the first-load flash, the quiet cue for Setup on the Settings button, and one catch-all for unexpected errors. Each gets a check where it can be tested without a phone.
2. **Settings restructure.** Rows, Spacing choice list, Countdown removed (Theme kept), section names.
3. **Brief updated** to match what was decided.
4. **Device pass:** font scale, TalkBack, right-to-left, rotation, landscape.
