# CountdownWidget - Project Definition

Authoritative project definition. Changes to scope, the data model, or the
business rules below must go through an OpenSpec change (`/opsx:propose`).

## 1. Project Goal

Deliver a home screen countdown widget for Android 11+ that answers one question
at a glance, without the user opening an app: **how long until the date I care
about?**

The widget is the product. The in-app UI exists only to create, edit, and
theme countdown entries. Success means a user can pin a countdown to their home
screen in under 30 seconds and never open the app again.

Design principles:

- **Glanceable.** The remaining-days figure is the largest element on the widget.
- **Offline-first.** No account, no network, no sync. All state is local.
- **Cheap.** No polling; the widget updates on date rollover and on data change,
  nothing more.

## 2. Target Users

| Segment | Need |
| --- | --- |
| Students and exam candidates | Days remaining until an exam or submission deadline |
| Travellers | Days until a trip departs |
| People tracking personal milestones | Anniversaries, birthdays, due dates, sobriety counts |
| Project and event planners | Days until a launch or ship date |

Shared characteristics: they track a small number of dates (typically 1-5), they
want them visible passively, and they are unwilling to configure a complex tool.
The app is single-user and assumes no technical knowledge.

## 3. MVP Scope

### In scope

1. **Create a countdown** - title and target date, chosen through a date picker.
2. **List countdowns** - in-app list ordered by soonest target date first.
3. **Edit and delete a countdown.**
4. **Theme selection** - the user picks one of a fixed, built-in set of visual
   themes per countdown (`themeId`).
5. **Custom background photo** - the user may optionally pick an image from their
   gallery as a countdown's background, and clear it again. A scrim keeps the
   foreground text legible over any photo.
6. **Home screen widget** - a Glance widget bound to one countdown, showing its
   title, the remaining day count, and its theme styling, in four grid sizes
   (see [section 6, App Widget Specs](#6-app-widget-specs)).
7. **Widget refresh** - the displayed remaining days stay correct across date
   rollover and reflect edits to the underlying countdown.
8. **Widget paging** - when more than one countdown exists, a widget instance
   offers previous/next controls to change which countdown it shows.

### Out of scope for MVP

Explicitly deferred, listed so they are not designed for prematurely:

- Cloud sync, accounts, or backup/restore
- Notifications, alarms, or reminders
- Recurring or repeating countdowns
- Count-up (elapsed time since a past date) as a distinct feature
- Hour/minute/second precision on the widget
- User-authored custom themes or custom fonts
- Image editing: cropping, filters, rotation, or repositioning a chosen photo
- Multiple countdowns rendered inside a single widget instance
- Grid sizes beyond the four declared in section 6 (for example 1x1)
- Localization beyond the default locale
- Wear OS, tablet-specific, or lock screen surfaces

## 4. Data Model

One entity for the MVP. It is the single persisted aggregate; the widget derives
everything it renders from it.

### CountdownItem

| Field | Type | Notes |
| --- | --- | --- |
| `id` | `Long` | Primary key, Room auto-generated. `0L` means "not yet persisted". |
| `title` | `String` | User-facing label shown on the widget. Non-blank, trimmed. |
| `targetDate` | `LocalDate` | The date being counted toward. Date only, no time-of-day. |
| `themeId` | `String` | Identifier of a built-in theme. Stable across releases. |
| `backgroundImageUri` | `String?` | Optional user-chosen background photo. `null` means the theme's flat colour is used. |
| `createdAt` | `Instant` | Creation timestamp, set once, never mutated. Used as a tiebreaker in ordering. |

Notes on representation:

- `targetDate` is a **date**, not a timestamp. The countdown is a whole-day
  count, so storing an instant would introduce a timezone ambiguity that has no
  correct answer. Persisted as an ISO-8601 `yyyy-MM-dd` string via a Room
  `TypeConverter`.
- `createdAt` is an absolute instant, persisted as epoch milliseconds.
- `themeId` is a `String` rather than an enum ordinal so that adding or
  reordering themes cannot silently repoint existing rows at a different theme.
- `backgroundImageUri` points at a **copy of the photo inside app-internal
  storage**, not at the `content://` URI the photo picker returned. A picker URI
  is a temporary grant: it dies with the process and does not survive reboot, so
  a widget rendered from one would lose its background. The app copies the chosen
  image on save and stores the resulting `file://` URI, which it owns outright.

## 5. Business Rules

**Validation**

- `title` must be non-blank after trimming. Blank titles are rejected at save
  time with an inline error; they are never persisted.
- `title` is capped at 50 characters to keep widget layout predictable.
- `targetDate` may be in the past, today, or the future. All three are valid.
- `themeId` must match a known built-in theme. An unrecognized `themeId` falls
  back to the default theme at render time rather than failing.
- `backgroundImageUri` is optional. Blank strings are normalized to `null` on
  write, so "no image" has exactly one representation.

**Background photo**

- A countdown with no `backgroundImageUri` renders its theme's flat background
  colour. This is the default and remains the common case.
- When a photo is set, it fills the card or widget behind the content, cropped to
  fill rather than letterboxed, with a scrim between photo and text.
- The scrim is mandatory, not styling: an arbitrary user photo can be any
  brightness, and without it the theme's text colour has no guaranteed contrast.
- A photo whose file is missing or undecodable falls back to the theme colour
  rather than failing to render. Deleting a countdown deletes its stored copy.

**Remaining-days calculation**

- Remaining days = whole calendar days from *today* to `targetDate`, evaluated
  in the device's current timezone.
- `targetDate == today` is **0 days remaining** and is presented as "today", not
  as "0 days".
- `targetDate` in the past yields a negative difference and is presented as days
  *elapsed since* that date. The stored data is unchanged; this is a
  presentation rule only.
- The count is computed from the current date at render time, never cached as a
  number. This is what makes rollover correctness possible.

**Ordering**

- The in-app list is ordered by `targetDate` ascending (soonest first), with
  `createdAt` ascending as the tiebreaker for identical dates.

**Deletion**

- Deleting a countdown that a placed widget is bound to must leave that widget
  in a defined empty state, not a crash or a stale value.

**Widget behaviour**

- A widget instance is bound to exactly one `CountdownItem`.
- The widget re-renders on date change and whenever its bound item is edited or
  deleted.
- Room is the only source of truth. The widget holds no independent copy of the
  countdown data.

**Widget paging**

- A widget instance stores which countdown it shows as an **id**, not an index.
  An index silently points at a different countdown after a reorder or a
  deletion; an id either still exists or clearly does not.
- Whenever more than one countdown exists, both the previous and next controls
  are present and enabled on every variant that declares controls. Neither is
  ever hidden or disabled on the basis of position.
- Paging therefore **wraps**: next from the last countdown returns to the first,
  and previous from the first goes to the last. This is what makes the controls
  stable - a control that disappears at a boundary reads as the widget losing its
  paging ability, which is worse on a glanceable surface than a wrap.
- With exactly one countdown there is nowhere to page, so the controls are
  omitted entirely and claim no space.

## 6. App Widget Specs

The widget ships in four home screen grid sizes. All four bind to a single
`CountdownItem` and share one data path; they differ only in how much of that
item they render.

| Variant | Grid (cols x rows) | `targetCellWidth` / `Height` | `minWidth` / `minHeight` | Provider config |
| --- | --- | --- | --- | --- |
| Compact | 2 x 2 | 2 / 2 | 110dp / 110dp | `res/xml/widget_info_compact.xml` |
| Standard | 3 x 2 | 3 / 2 | 180dp / 110dp | `res/xml/widget_info_standard.xml` |
| Wide | 4 x 2 | 4 / 2 | 250dp / 110dp | `res/xml/widget_info_wide.xml` |
| Large | 3 x 3 | 3 / 3 | 180dp / 180dp | `res/xml/widget_info_3x3.xml` |

Standard (3x2) is the reference size the visual design is built around; the other
three are adaptations of it. Large (3x3) is the only variant taller than 2 rows:
the extra row buys vertical breathing room and the largest type in the range, not
extra content beyond what standard shows.

**Sizing rules**

- `targetCellWidth` / `targetCellHeight` declare the size in grid cells and are
  honoured on API 31+. They are the preferred expression of intent.
- `minWidth` / `minHeight` are the API 30 fallback and are required, because
  minSdk is 30 and Android 11 ignores the cell attributes entirely. They follow
  the launcher grid formula `70 * cells - 30` dp, so a declared dp value and its
  cell count never disagree.
- Each variant is a separate `appwidget-provider` with its own receiver, so all
  four appear as distinct entries in the system widget picker rather than as one
  resizable entry.
- No variant is taller than it is wide. Large is square (3x3); the other three are
  2 rows tall and vary only in width.

**UI adaptation principles**

The remaining-day figure is the primary element in every variant. What changes
is how much supporting content earns its place.

- **Compact (2x2) - minimal, high-frequency information only.** The
  remaining-day count and a truncated title. No date line, no interactive
  controls, no secondary text. If content does not fit, the title is truncated
  before the day count is ever shrunk. This variant is read at a glance, from
  across a room.
- **Standard (3x2) and Wide (4x2) - full layout and interactive controls.**
  Complete untruncated title, the formatted target date, and room for
  interactive controls. Standard stacks this vertically; wide uses the extra
  width for a horizontal arrangement, giving the day count and the detail block
  side by side rather than simply stretching the standard layout.
- **Large (3x3) - the standard layout with room to breathe.** Same content as
  standard, stacked vertically, with the largest type in the range and a title
  allowed three lines. The extra row is spent on legibility, not on new content.

**Type scale**

The remaining-day figure is the largest text in every variant, and the title is
second. The title is sized for readability at arm's length rather than minimised
to protect the figure - but the figure is never shrunk to make room for a title.
When both cannot fit, the title truncates.

| Variant | Figure | Title | Title lines |
| --- | --- | --- | --- |
| Compact | 40sp | 16sp | 1 |
| Standard | 44sp | 18sp | 2 |
| Wide | 48sp | 18sp | 2 |
| Large | 56sp | 20sp | 3 |

Cross-cutting: theme styling from `themeId` and any `backgroundImageUri` apply
identically in all four; the "today" and elapsed-days presentation rules from
section 5 apply identically in all four; and no variant renders more than one
countdown.

## 7. Technical Architecture

**Layering** - unidirectional dependencies, UI depends on data and never the reverse:

```
  ┌─────────────────────┐     ┌─────────────────────┐
  │  App UI (Compose)   │     │  Widget (Glance)    │
  │  list / add / edit  │     │  glanceable render  │
  └──────────┬──────────┘     └──────────┬──────────┘
             │                            │
             └────────────┬───────────────┘
                          ▼
                 ┌──────────────────┐
                 │    Repository    │  domain models, day-count logic
                 └────────┬─────────┘
                          ▼
                 ┌──────────────────┐
                 │  Room (DAO + DB) │  local persistence, Flow-based reads
                 └──────────────────┘
```

- **Data layer.** Room database exposing DAO reads as `Flow` so both the Compose
  UI and the Glance widget observe the same source and stay consistent.
- **Repository.** Owns the mapping between Room entities and domain models and
  owns the remaining-days calculation, so the two UI surfaces cannot disagree
  about what a countdown means.
- **App UI.** Jetpack Compose with Material3, single-Activity
  (`MainActivity`), state hoisted into ViewModels.
- **Widget.** Jetpack Glance `GlanceAppWidget` + `GlanceAppWidgetReceiver`.
  Glance is used exclusively; no hand-written `RemoteViews`.

**Toolchain** - pinned and verified building:

| Component | Version |
| --- | --- |
| Gradle | 8.14.5 (wrapper) |
| Android Gradle Plugin | 8.13.2 |
| Kotlin | 2.2.20 |
| KSP | 2.2.20-2.0.4 |
| Compose BOM | 2025.09.00 |
| Glance | 1.1.1 |
| Room | 2.8.1 |
| JDK | 21 (toolchain), Java/Kotlin target 17 |
| minSdk / targetSdk / compileSdk | 30 / 36 / 36 |

**Conventions**

- Kotlin sources in `app/src/main/kotlin`; no `java/` source tree.
- All dependency versions declared in `gradle/libs.versions.toml`. A version
  literal in a `build.gradle.kts` file is a defect.
- Room schema changes ship with an explicit migration; destructive migration is
  not used once a release exists.
- The app declares no `INTERNET` permission. Note that Glance depends on
  WorkManager, which transitively contributes `ACCESS_NETWORK_STATE`,
  `FOREGROUND_SERVICE`, `RECEIVE_BOOT_COMPLETED`, and `WAKE_LOCK` to the merged
  manifest. These come from the library, not from app code, and the app performs
  no network I/O.
