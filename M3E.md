# Material 3 Expressive: where each part stands

Checked 2026-12-09 against Material 3 1.5.0 (API listing 1.5.0-beta01, androidx commit a19763013c) with `tools/apicheck.py`, which reads every stock call in `app/` against the real API listings (names, parameters, arity). Material 3 Expressive is still evolving, so each part lives behind one kit function and is changed in one place.

| Part | Kit function | State |
|---|---|---|
| Theme, spring motion scheme | `SchedTheme` (`MaterialExpressiveTheme`, `MotionScheme.expressive()`) | in |
| Emphasized type (focal and selected text) | `KitText`, `Timeline` | in: `*Emphasized` styles, no hand weights (scan enforces) |
| Buttons: Medium size, shape morph on press | `ActionButton`, `AppIconButton`, `AppTextButton` | in |
| Button group: pressed button grows, neighbours give way (spring) | `ActionRow` | in, built from the weights; the stock `ButtonGroup` is not used because it hides buttons it cannot fit |
| Large flexible top bar, collapsing | `CollapsingScreen` (Settings) | in |
| Small top bar with title and subtitle (Now) | `AppTopBar` | in: the date title is tapped and dragged inside the stock bar |
| Text fields: rounded shape | `AppTextField` | in (`roundedShape`) |
| Time picker | `AppTimeDialog` (`VibrantTimePickerDialog`) | in |
| Dimming eases with the theme spring | `Modifier.dimmed` | in |
| Press morph on blocks and day cells; open block rounder | `AppSurface` (`settleShape`), `pressDisc` | in |
| One decorative shape (cookie) on the first-run tile | `heroShape` | in |
| Standalone sheet, loading indicator, wavy progress | | not used |
