# countdown-management

## Purpose

Defines the countdown entity that the whole product is built around: how a
countdown is described, validated, ordered, and turned into a remaining-day
figure. Both the in-app UI and the home screen widget derive what they display
from the rules in this capability, so that the two surfaces can never disagree
about what a countdown means.

## Requirements

### Requirement: Countdown data model

The system SHALL persist each countdown as a `CountdownItem` with exactly these
fields: `id` (auto-generated primary key), `title` (user-facing label),
`targetDate` (a calendar date with no time-of-day), `themeId` (identifier of a
built-in theme), `backgroundImageUri` (optional background photo, nullable), and
`createdAt` (immutable creation instant).

`targetDate` SHALL be stored as a date rather than a timestamp, so that no
timezone interpretation is baked into stored data.

#### Scenario: Countdown is persisted with a date-only target

- **WHEN** a countdown is saved with a target of 2027-01-01
- **THEN** the stored `targetDate` is the calendar date 2027-01-01 with no
  time-of-day component, and `createdAt` records the instant it was created

#### Scenario: createdAt is never mutated

- **WHEN** an existing countdown's title, target date, or theme is edited
- **THEN** its `createdAt` value is unchanged

#### Scenario: Existing rows survive the background-image upgrade

- **WHEN** a database created before `backgroundImageUri` existed is opened by a
  build that declares it
- **THEN** every stored countdown is still present with its title, target date,
  theme, and creation instant intact, and its `backgroundImageUri` is null

### Requirement: Countdown validation

The system SHALL reject a countdown whose `title` is blank after trimming, and
SHALL cap `title` at 50 characters. The system SHALL accept a `targetDate` in the
past, today, or the future.

#### Scenario: Blank title is rejected

- **WHEN** the user attempts to save a countdown whose title is empty or only whitespace
- **THEN** the save is refused with an inline validation error and nothing is persisted

#### Scenario: Past target date is accepted

- **WHEN** the user saves a countdown whose target date is earlier than today
- **THEN** the countdown is persisted normally

#### Scenario: Unknown theme falls back rather than failing

- **WHEN** a countdown carries a `themeId` that matches no built-in theme
- **THEN** it is rendered using the default theme instead of raising an error

### Requirement: Remaining-days calculation

The system SHALL compute remaining days as the number of whole calendar days
from the current date to `targetDate`, evaluated in the device's current
timezone, at render time. The system SHALL NOT persist the computed count.

#### Scenario: Future date shows days remaining

- **WHEN** `targetDate` is 10 calendar days after today
- **THEN** the countdown reports 10 days remaining

#### Scenario: Target date is today

- **WHEN** `targetDate` equals today's date
- **THEN** the countdown is presented as "today" rather than as "0 days"

#### Scenario: Past date shows elapsed days

- **WHEN** `targetDate` is 3 calendar days before today
- **THEN** the countdown is presented as 3 days elapsed since that date, and the
  stored `targetDate` is unchanged

#### Scenario: Count is correct after date rollover

- **WHEN** the device date advances past midnight while a countdown is displayed
- **THEN** the next render reports a count one day smaller, because the count is
  derived from the current date rather than from a cached number

### Requirement: Countdown ordering

The system SHALL order countdowns by `targetDate` ascending, using `createdAt`
ascending as the tiebreaker.

#### Scenario: Soonest countdown appears first

- **WHEN** the in-app list shows countdowns targeting 2027-03-01 and 2026-12-25
- **THEN** the 2026-12-25 countdown is listed first

#### Scenario: Identical target dates fall back to creation order

- **WHEN** two countdowns share the same `targetDate`
- **THEN** the one created earlier is listed first

### Requirement: Custom background photo

The system SHALL let the user choose an image from their device gallery as a
countdown's background, and clear it again, returning the countdown to its
theme's flat colour.

The system SHALL copy the chosen image into app-internal storage and persist the
URI of that copy, rather than persisting the URI the picker returned, because a
picker grant is temporary and would leave a placed widget unable to read its own
background after a reboot.

The system SHALL render a scrim between the photo and the foreground content in
every surface that draws one, so that the theme's text colour keeps its contrast
over an arbitrarily bright or busy photo.

#### Scenario: Chosen photo becomes the card and widget background

- **WHEN** the user picks a gallery image for a countdown
- **THEN** the in-app card and every widget instance bound to that countdown draw
  the image as their background, beneath a scrim, with the title and day count
  still legible above it

#### Scenario: Background can be cleared

- **WHEN** the user clears a countdown's background image
- **THEN** its `backgroundImageUri` becomes null and the countdown renders its
  theme's flat colour again

#### Scenario: Picked image outlives the picker grant

- **WHEN** a countdown with a background photo is rendered after the process that
  picked it has died
- **THEN** the image still renders, because what was persisted is the app's own
  copy rather than the picker's temporary URI

#### Scenario: Unreadable image degrades to the theme colour

- **WHEN** a countdown's stored background image is missing or cannot be decoded
- **THEN** it renders its theme's flat background colour instead of failing

#### Scenario: Blank URI means no image

- **WHEN** a countdown is saved with a blank background image URI
- **THEN** the stored value is null, so "no background" has a single representation

#### Scenario: Deleting a countdown reclaims its image

- **WHEN** a countdown that has a background photo is deleted
- **THEN** the app's stored copy of that image is deleted too

### Requirement: Single source of truth

The system SHALL treat the local Room database as the only source of truth for
countdown data, and SHALL expose reads as observable streams so that every
surface reflects the same data. The app SHALL declare no `INTERNET` permission
and SHALL perform no network I/O.

#### Scenario: Edit propagates to every surface

- **WHEN** a countdown's title is edited in the app
- **THEN** every surface displaying that countdown reflects the new title without
  holding an independent copy of the data

#### Scenario: Deleted countdown leaves a defined empty state

- **WHEN** a countdown that a placed widget is bound to is deleted
- **THEN** that widget shows a defined empty state rather than crashing or
  displaying a stale value

### Requirement: Widget size variants

The system SHALL offer the home screen widget in exactly four grid sizes -
compact (2 columns x 2 rows), standard (3 x 2), wide (4 x 2), and large (3 x 3) -
each declared as its own `appwidget-provider` so that all four appear as distinct
entries in the system widget picker.

Each provider SHALL declare both `targetCellWidth`/`targetCellHeight` for API 31+
and `minWidth`/`minHeight` for the API 30 baseline, with the dp values following
the launcher grid formula `70 * cells - 30` so that the two declarations agree.

Every variant SHALL render the remaining-day figure as its largest text element
and the title as its second largest, and SHALL bind to exactly one countdown. No
variant SHALL shrink the figure to make room for a title; the title truncates
instead.

#### Scenario: All four sizes are offered in the widget picker

- **WHEN** the user opens the system widget picker
- **THEN** compact, standard, wide, and large countdown widgets are listed as four
  separate entries

#### Scenario: Cell and dp declarations agree

- **WHEN** a provider declares a width of 4 cells
- **THEN** its `minWidth` is 250dp, matching `70 * 4 - 30`

#### Scenario: Android 11 falls back to dp sizing

- **WHEN** the widget is placed on a device running API 30, which ignores
  `targetCellWidth` and `targetCellHeight`
- **THEN** the widget is sized from `minWidth` and `minHeight` and remains usable

#### Scenario: Compact variant shows only high-frequency information

- **WHEN** the compact 2x2 variant is rendered
- **THEN** it shows the remaining-day count and a title truncated as needed, and
  omits the target date line and any interactive controls

#### Scenario: Day count is never sacrificed to fit the title

- **WHEN** a long title cannot fit alongside the day count in the compact variant
- **THEN** the title is truncated and the day count keeps its full size

#### Scenario: Larger variants show full detail

- **WHEN** the standard 3x2, wide 4x2, or large 3x3 variant is rendered
- **THEN** it shows the untruncated title, the formatted target date, and has
  room for interactive controls

#### Scenario: The square variant spends its extra row on legibility

- **WHEN** the large 3x3 variant is rendered
- **THEN** it shows the same content as standard at the largest type size in the
  range, rather than adding content standard does not have

#### Scenario: The title is sized for reading at arm's length

- **WHEN** any variant is rendered
- **THEN** its title is larger than a caption but smaller than the day figure, so
  the figure remains the visual focus

#### Scenario: Presentation rules hold across every size

- **WHEN** a countdown whose target date is today is rendered in any of the four
  variants
- **THEN** each one presents it as "today", and applies the countdown's theme and
  any background photo, consistently with the other variants

### Requirement: Widget paging

The system SHALL let a widget instance change which countdown it displays, and
SHALL store that choice as a countdown id rather than a list index, so that a
reorder or a deletion cannot silently repoint the instance at a different
countdown.

Whenever more than one countdown exists, both the previous and next controls SHALL
be present and enabled on every variant that declares controls; neither SHALL be
hidden or disabled on the basis of the current position. Paging SHALL therefore
wrap at both ends.

With exactly one countdown, the controls SHALL be omitted entirely.

#### Scenario: Both controls stay available at the list ends

- **WHEN** a widget showing the first of several countdowns is rendered
- **THEN** both the previous and next controls are shown and enabled, exactly as
  they are in the middle of the list

#### Scenario: Next wraps past the last countdown

- **WHEN** the user taps next on a widget showing the last countdown
- **THEN** the widget shows the first countdown

#### Scenario: Previous wraps before the first countdown

- **WHEN** the user taps previous on a widget showing the first countdown
- **THEN** the widget shows the last countdown

#### Scenario: A single countdown offers no controls

- **WHEN** only one countdown exists
- **THEN** the paging controls are not rendered and claim no space

#### Scenario: Paging survives a reorder

- **WHEN** the countdown a widget is showing moves position because another
  countdown was added, edited, or deleted
- **THEN** the widget still shows the same countdown, because the instance stored
  its id rather than its index
