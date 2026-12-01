---
name: MHealth
description: Self-hosted personal health dashboard for Apple Health data.
colors:
  primary: "#2563eb"
  primary-hover: "#1d4ed8"
  primary-soft: "#eff6ff"
  paper: "#f8fafc"
  card: "#ffffff"
  border: "#e5e7eb"
  rule: "#f1f5f9"
  ink: "#0f172a"
  ink-2: "#475569"
  muted: "#64748b"
  faint: "#94a3b8"
  stage-deep: "#6d28d9"
  stage-core: "#a78bfa"
  stage-rem: "#38bdf8"
  stage-awake: "#fb7185"
  sleep: "#8b5cf6"
  sleep-soft: "#ede9fe"
  sleep-wash: "#f5f3ff"
  steps: "#f59e0b"
  steps-soft: "#fde68a"
  steps-wash: "#fffbeb"
  trend-up: "#059669"
  trend-up-wash: "#ecfdf5"
  trend-down: "#dc2626"
  trend-down-wash: "#fef2f2"
  status-ok: "#10b981"
typography:
  display:
    fontFamily: "Inter, -apple-system, BlinkMacSystemFont, 'Segoe UI', system-ui, sans-serif"
    fontSize: "34px"
    fontWeight: 600
    lineHeight: 1.1
    letterSpacing: "-0.02em"
    fontFeature: "'tnum' 1, 'cv11' 1"
  headline:
    fontFamily: "Inter, -apple-system, BlinkMacSystemFont, 'Segoe UI', system-ui, sans-serif"
    fontSize: "26px"
    fontWeight: 600
    lineHeight: 1.2
    letterSpacing: "-0.015em"
    fontFeature: "'tnum' 1, 'cv11' 1"
  title:
    fontFamily: "Inter, -apple-system, BlinkMacSystemFont, 'Segoe UI', system-ui, sans-serif"
    fontSize: "17px"
    fontWeight: 600
    lineHeight: 1.4
  body:
    fontFamily: "Inter, -apple-system, BlinkMacSystemFont, 'Segoe UI', system-ui, sans-serif"
    fontSize: "14px"
    fontWeight: 400
    lineHeight: 1.4
    fontFeature: "'tnum' 1, 'cv11' 1"
  label:
    fontFamily: "Inter, -apple-system, BlinkMacSystemFont, 'Segoe UI', system-ui, sans-serif"
    fontSize: "12.5px"
    fontWeight: 400
    lineHeight: 1.4
  overline:
    fontFamily: "Inter, -apple-system, BlinkMacSystemFont, 'Segoe UI', system-ui, sans-serif"
    fontSize: "11.5px"
    fontWeight: 500
    letterSpacing: "0.06em"
  mono:
    fontFamily: "ui-monospace, SFMono-Regular, Menlo, monospace"
    fontSize: "12.5px"
    fontWeight: 400
rounded:
  xs: "3px"
  sm: "6px"
  md: "10px"
  lg: "12px"
  xl: "16px"
  full: "999px"
spacing:
  xs: "4px"
  sm: "8px"
  md: "12px"
  lg: "16px"
  xl: "20px"
  2xl: "24px"
  3xl: "32px"
components:
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.card}"
    rounded: "{rounded.md}"
    padding: "0 16px"
    height: "38px"
  button-primary-hover:
    backgroundColor: "{colors.primary-hover}"
  select:
    backgroundColor: "{colors.card}"
    textColor: "{colors.ink}"
    rounded: "{rounded.md}"
    padding: "0 36px 0 14px"
    height: "38px"
  card:
    backgroundColor: "{colors.card}"
    rounded: "{rounded.xl}"
    padding: "22px 24px"
  chip:
    backgroundColor: "{colors.rule}"
    textColor: "{colors.ink-2}"
    rounded: "{rounded.full}"
    padding: "3px 10px"
  chip-trend-up:
    backgroundColor: "{colors.trend-up-wash}"
    textColor: "{colors.trend-up}"
    rounded: "{rounded.full}"
    padding: "3px 10px"
  chip-trend-down:
    backgroundColor: "{colors.trend-down-wash}"
    textColor: "{colors.trend-down}"
    rounded: "{rounded.full}"
    padding: "3px 10px"
  nav-item:
    textColor: "{colors.ink-2}"
    rounded: "{rounded.md}"
    padding: "9px 12px"
  nav-item-active:
    backgroundColor: "{colors.rule}"
    textColor: "{colors.ink}"
  segmented-toggle:
    backgroundColor: "{colors.rule}"
    rounded: "{rounded.md}"
    padding: "3px"
  avatar:
    backgroundColor: "{colors.primary-soft}"
    textColor: "{colors.primary}"
    rounded: "{rounded.full}"
    size: "34px"
---

# Design System: MHealth

## Overview

**Creative North Star: "The Personal Lab Notebook"**

MHealth reads like a well-kept notebook of your own measurements: calm, clinical and friendly. Pages are white sheets on a cool paper ground, each card one honest entry: a number, what it's measured against, and how it moved since last time. The tone is descriptive, never diagnostic. The interface states what the data shows and labels where it came from (Apple Watch, iPhone), the way a careful lab entry notes its instrument.

Density is moderate. Each card answers one question, leads with one large tabular number, and backs it with a goal, a comparison and, when needed, a small chart. Color is reserved for data: every hue on screen stands for a metric or a sleep stage, so the chrome stays neutral slate and the one interactive accent is a confident blue.

Depth is quiet. Entries sit flat on the page, separated by a hairline border and an almost invisible ambient shadow. Elevation appears only when something responds to the reader: a hover, a tooltip, a popover.

**Key Characteristics:**
- Neutral slate chrome, with color used only for data meaning
- One large tabular number per card, then goal and comparison
- Instrument/source labels on every measurement
- Flat entries at rest, lifted only on interaction
- Descriptive copy; never medical advice

## Colors

The palette is cool neutral paper and slate ink, plus one fixed hue per metric family.

### Primary
- **Notebook Blue** (primary): the only interactive accent. Sync Now, avatar initials, focus. Its hover deepens to **Pressed Blue** (primary-hover); **Blue Wash** (primary-soft) backs the avatar.

### Secondary: Sleep family
- **Night Violet** (sleep): the sleep metric. Duration progress, the goal ring, the current night's bar.
- **Lavender Haze** (sleep-soft) and **Violet Wash** (sleep-wash): past nights' bars, and sleep icon tiles.
- **Stage colors**: **Deep Indigo** (stage-deep), **Core Lilac** (stage-core), **REM Sky** (stage-rem), **Awake Coral** (stage-awake). These are fixed to Apple Health's four sleep stages, and the same stage always gets the same color on every chart, legend and swatch.

### Tertiary: Activity family
- **Stride Amber** (steps): the steps metric. Today's bar, progress, goal-reached dots.
- **Pale Amber** (steps-soft) and **Amber Wash** (steps-wash): previous days' bars, and step icon tiles.

### Neutral
- **Cool Paper** (paper): app background.
- **Sheet White** (card): cards, topbar, sidebar.
- **Hairline** (border): card, control and sidebar borders.
- **Rule** (rule): gridlines, inner dividers, neutral chips, the active nav fill.
- **Ink** (ink): primary numbers and headings. **Slate** (ink-2): labels and body. **Muted** (muted): secondary captions and axes. **Faint** (faint): tertiary sub-captions and y-axis ticks.
- **Trend Green / Trend Red** (trend-up, trend-down) on their washes: only inside comparison chips. **Status Green** (status-ok): connection and sync dots.

### Named Rules
**The Data-Only Color Rule.** Chroma means data. A new metric gets its own fixed hue family (strong, soft, wash) and never borrows another metric's hue. Decorative color is not allowed.

**The Current-Period Rule.** In any series, the current day or night uses the strong hue and every earlier point uses the soft hue. The eye should land on "now" first.

**The Trend Chip Rule.** Green and red appear only as the direction of a comparison, always with an arrow icon and a signed value, never as standalone good/bad judgment.

## Typography

**Display Font:** Inter (with -apple-system, system-ui fallback)
**Body Font:** Inter
**Label Font:** Inter
**Mono Font:** system monospace (ui-monospace, SFMono-Regular, Menlo)

**Character:** one neutral grotesk throughout, with tabular figures (`tnum`) on so numbers align across cards and columns like a ledger. This is binding: it matches the Figma reference.

### Hierarchy
- **Display** (600, 34px, 1.1, -0.02em): the hero number of a stat card, followed inline by a 15px muted unit ("/ 8h goal").
- **Headline** (600, 26px, 1.2, -0.015em): the greeting. The same weight at 25px is used for metric values in card footers and the ring's center number. The page title in the topbar is 22px.
- **Title** (600, 17px): card titles. Stat-card titles drop to 500 weight at 15px.
- **Body** (400, 14px, 1.4): labels, legends, subtitles (muted) and the greeting sentence (15px).
- **Label** (400, 12.5px): sub-captions under metrics, axis ticks, chart value labels.
- **Overline** (500, 11.5px, 0.06em, uppercase): the sidebar "Menu" label only.
- **Mono** (400, 12.5px, system monospace): technical strings only, such as env var names, endpoints and JSON payloads in Settings. Never used for metric numbers.

### Named Rules
**The Tabular Ledger Rule.** Every number is tabular. Never turn off `tnum`, and never mix proportional figures into metric displays.

**The One-Hero Rule.** Each card has exactly one Display or Headline number per metric. Supporting numbers stay at Body or Label size.

## Layout

The shell is a fixed 248px white sidebar on the left, a sticky white topbar, and a content column on Cool Paper (padding 28px 32px, max width 1480px). Content stacks vertically with a 20px gap:

- **Stat row:** four equal columns. Drops to two at 1280px or below, and one at 900px or below.
- **Paired row:** two equal columns. Collapses to one at 1100px or below.
- **Detail + aside:** 2fr / minmax(300px, 1fr), for example sleep stages next to stage distribution. Collapses at 1100px.
- **Full-width:** used for summaries and histories.

Inside a card, the metric row is an auto-fit grid (min column 105px, 16px gap). A 1px hairline divider with 20px margins separates a chart from its metrics. At 900px or below, the sidebar becomes a horizontal top nav: its status and user blocks are hidden, the topbar is no longer sticky, and the content gutter shrinks to 16px.

## Elevation & Depth

The system is flat at rest and lifted on interaction. Cards and controls are defined by a hairline border plus a barely visible ambient shadow. A stronger shadow is reserved for elements that respond to the reader.

### Shadow Vocabulary
- **Resting entry** (`box-shadow: 0 1px 2px rgba(15,23,42,.04)`): all cards. It is texture, not lift.
- **Selected segment** (`box-shadow: 0 1px 2px rgba(15,23,42,.08)`): the active option in a segmented toggle.
- **Interaction lift** (`box-shadow: 0 8px 24px rgba(15,23,42,.12)`): tooltips, popovers and hover cards. This is the only shadow strong enough to read as height.

### Named Rules
**The Lift-On-Interaction Rule.** Nothing floats unless the reader caused it. Cards never gain a shadow or translate on hover. Only transient layers (tooltip, popover, menu) use Interaction lift.

## Shapes

Shapes are gently rounded, and the radius grows with container size:
- 3px: legend swatches and mini bars
- 6px: chart bars and timeline segments
- 10px: buttons, selects, nav items and tooltips
- 12px: inner panels (insight tiles, the status box)
- 16px: cards

Chips, avatars, status dots and goal-reached dots are fully round. Bar-chart columns round only their top corners (6px 6px 0 0). Missing data is drawn as a dashed 1.5px outline in the same shape it would have had, never as a gap.

## Components

### Buttons
- **Shape:** 10px radius, 38px tall.
- **Primary:** Notebook Blue fill, white 500-weight label, optional leading 18px icon, 0 16px padding.
- **Hover / Focus:** fill deepens to Pressed Blue. While syncing, the leading refresh icon spins (0.8s linear).
- **Icon buttons** (date prev/next): 36px wide, muted icon, no fill. At 35% opacity when disabled.

### Chips
- **Neutral:** Rule fill, Slate text, full round. Used for source labels (Apple Watch) and percent badges.
- **Trend:** green or red wash fill with matching text, 500 weight, a 14px arrow icon and a signed value ("+27m", "−3.2%").

### Cards / Containers
- **Corner Style:** 16px.
- **Background:** Sheet White on Cool Paper.
- **Shadow Strategy:** Resting entry only (see Elevation & Depth).
- **Border:** 1px Hairline.
- **Internal Padding:** 22px 24px.
- **Header:** title (Title) and muted subtitle on the left; a legend, chip or toggle on the right.

### Inputs / Fields
- **Select / date control:** white fill, 1px Hairline, 10px radius, 38px tall, 500-weight value. The select uses a custom chevron. The date control pairs prev/next buttons around a calendar label that opens the native date picker.
- **Segmented toggle:** Rule track (3px padding). The selected option is white with the Selected segment shadow.

### Navigation
- **Sidebar items:** 14.5px Slate with an 18px leading icon, 9px 12px padding, 10px radius. Hover fills with Rule. Active fills with Rule, switches to Ink and 500 weight.
- **Mobile:** the items become a horizontal scrolling row in the top bar.

### Stat Card (signature)
Header row: a 32px wash-tinted icon tile, a 15px/500 title, and the source on the right in Faint. Below it, a Display number with an inline unit, then an 8px progress or composition bar, then a footer with a chip and comparison text.

### Sleep Timeline (signature)
Four lanes (Awake, REM, Core, Deep, top to bottom) on a shared time axis. Each segment is a stage-colored 6px-radius block. The axis shows the in-bed start and end times at the edges and hour ticks in between. The large variant adds hour gridlines and a hover tooltip (Ink fill, white text, time range plus stage and duration).

### Bar Chart (signature)
A y-axis with 0-based ticks, Rule gridlines, and a dashed goal line labeled at the right edge. Past points use the soft hue and the current point the strong hue, with value labels above the bars when there are 14 or fewer.

## Do's and Don'ts

### Do:
- **Do** give every new metric its own strong/soft/wash hue triple and keep it fixed everywhere (The Data-Only Color Rule).
- **Do** lead each card with one tabular hero number, then the goal, then a signed comparison against the previous period.
- **Do** label the measuring device (Apple Watch, iPhone) on every measurement card.
- **Do** draw missing days or nights as dashed outlines, and write empty states as plain statements ("No sleep recorded for this night.").
- **Do** keep insight copy descriptive and keep the "not medical advice" note wherever insights appear.

### Don't:
- **Don't** use color decoratively, or reuse sleep violet or step amber for another metric.
- **Don't** add a shadow or movement to cards on hover; only transient layers lift.
- **Don't** use green or red outside comparison chips and status dots.
- **Don't** replace Inter or disable tabular figures; the Figma reference is binding.
- **Don't** phrase insights as judgments or diagnoses ("unhealthy", "you should").
