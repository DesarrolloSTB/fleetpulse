# FTW-65: "UI/UX" Live map and alert states, and accessibility review (code part)

| Field | Value |
| --- | --- |
| Jira | `FTW-65` |
| Owner | UI/UX |
| Sprint | Sprint 3 |
| Spec status | Implemented |
| Course requirement | #10 UI/UX, #11 Accessibility |
| Product requirement | US-12 (live map), US-14 (driver view), US-15 (customer view) |
| Branch | `feature/FTW-65-map-states` |

## 1. Context

This task creates the UI components for vehicle map states (no-signal, speeding, engine-on, SOS, normal) and a map legend, to be used by FTW-61 (live map) and FTW-62 (driver/customer view). The components live in `@fleetpulse/ui` so they can be shared across the fleet and customer apps.

The alert types from the database schema (`SOS`, `OFF_ROUTE`, `OVER_SPEED`, `LOW_BATTERY`, `NO_SIGNAL`, `ENGINE_ON`) map to the map states needed. This task covers the four states explicitly requested: no-signal, speeding (OVER_SPEED), engine-on (ENGINE_ON), SOS, plus a normal state.

ADR-016: backend services follow hexagonal architecture; React apps follow MVVM.
NFR-05: a status is never shown by color alone (icon + text). Follow the same pattern as `StatusBadge`.

Figma: the file FleetPulse · Live map states · FTW-65 (https://www.figma.com/design/4u0IK0ZlerFDp7gxwpNOet/FleetPulse-%C2%B7-Live-map-states-%C2%B7-FTW-65?t=3Zsua5nlwmF9gEv0-0) holds the Map state, Map legend and Map alert components, the live map screens (web 1440 and mobile web 390, light and dark) and the accessibility page. It uses the same variables and text styles as the other FleetPulse files. Light colors match the --color-map-* tokens; dark colors are #4ade80, #a3afbf, #fb923c, #7aa7f7 and #f87171 (Figma only, not yet in tokens.css).

## 2. Requirement

- **Course requirement:** #10 UI/UX – design the map states with proper visual hierarchy and legend. #11 Accessibility – WCAG 2.1 AA compliance.
- **Product requirement:** US-12 (live map shows vehicle states), US-14 (driver sees their vehicle state), US-15 (customer sees tracked vehicle state).
- **In scope:**
  - Vehicle map-state marker/badge component for: normal, no-signal, speeding, engine-on, SOS (icon + text/aria-label)
  - MapLegend component listing every state with icon and text
  - Color tokens in `tokens.css` for all states, verified against WCAG 2.1 AA (4.5:1 text, 3:1 non-text)
  - SOS pulse animation respecting `prefers-reduced-motion`
  - Export from `index.ts`
  - Vitest tests (labels, aria, all states rendered in legend)
- **Out of scope:**
  - Map library integration (Leaflet, Mapbox, etc.) – no map library dependency in `packages/ui`
  - Actual live map view (FTW-61)
  - Driver/customer view pages (FTW-62)

## 3. Contract

### UI

**Components:**

1. `VehicleMapState` – displays a single vehicle state on the map
   - Props: `state: MapState` (`"normal" | "no-signal" | "speeding" | "engine-on" | "sos"`), `label?: string`, `showLabel?: boolean` (defaults to `true`)
   - Renders icon (`aria-hidden="true"`) + text; when a custom `label` is passed, keeps the state name in a visually hidden `.fp-sr-only` span so screen readers still announce it (e.g. `"Speeding: 115 km/h"`). When `showLabel={false}`, renders `role="img"` and `aria-label` with the state name (and custom label if given).
   - SOS state includes a bounded pulse animation (`animation-iteration-count: 3`, using `currentColor`) that respects `prefers-reduced-motion`

2. `MapLegend` – displays all possible states with their icons and labels
   - Props: `title?: string` (defaults to `"Map legend"`), `headingLevel?: "h2" | "h3" | "h4" | "h5" | "h6"` (defaults to `"h2"`)
   - Renders a `<div>` with `aria-labelledby` pointing to the heading (`useId`) and a `<ul role="list">` of all 5 states using `VehicleMapState`

**Tokens (tokens.css):**

New color tokens for map states (all verified >= 4.5:1 WCAG 2.1 AA on `--color-bg-page` `#ffffff`, `--color-surface-card` `#ffffff`, and `--color-bg-subtle` `#f4f6ff`):
- `--color-map-normal`: `#15803d` (normal state)
- `--color-map-no-signal`: `#475569` (no-signal state)
- `--color-map-speeding`: `#c2410c` (speeding state)
- `--color-map-engine-on`: `#2563eb` (engine-on state)
- `--color-map-sos`: `#b91c1c` (SOS state)

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | The `VehicleMapState` component is imported | Rendered with any valid `MapState` | Shows the correct icon and text/aria-label for that state |
| 2 | The `VehicleMapState` component is rendered with `state="sos"` | User has `prefers-reduced-motion: reduce` | The pulse animation is disabled |
| 3 | The `MapLegend` component is rendered | Page loads | All 5 states are listed with correct icon and label |
| 4 | Color tokens are added to `tokens.css` | Checked against WCAG 2.1 AA | All text colors meet 4.5:1 on `--color-bg-page` and `--color-surface-card`; all non-text meet 3:1 |
| 5 | Components are exported from `index.ts` | Another package imports `@fleetpulse/ui` | `VehicleMapState`, `MapLegend`, `MapState` type are available |
| 6 | Tests run with `pnpm turbo run test` | In the ui package | All tests pass (labels, aria, legend rendering) |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | VehicleMapState renders icon/text/aria for each state and preserves state name with custom label; MapLegend renders heading, aria-labelledby, role="list", and all states | Vitest + Testing Library | CI on every PR |
| Integration | N/A | | |
| API contract | N/A | | |
| End to end | N/A (FTW-61/62) | | |
| Load | N/A | | |
| Manual | Visual check of states and legend in browser; keyboard navigation; screen reader announces state | Browser, NVDA/VoiceOver | Web, desktop, Android, phone browser |

## 6. Observability (ODD)

Not applicable – these are pure UI components with no runtime side effects.

## 7. QA and production impact

- **Validation in QA:** Import components in a showcase page (or fleet/customer app) and verify visual appearance, contrast, and reduced-motion behavior.
- **Promotion to production:** Goes to `main` via weekly `test` → `main` PR after QA validation.
- **Configuration per environment:** None.
- **Rollback:** Revert the commit; no database migration.

## 8. Risks and open points

- Color contrast must be verified with actual values. If chosen colors fail, adjust.
- The pulse animation for SOS must be implemented in CSS with `prefers-reduced-motion` media query.
- Icons: use Unicode characters or inline SVGs. StatusBadge uses Unicode (●, ○, –, !). Follow similar pattern.

## 9. Links

- Jira: FTW-65
- Figma: https://www.figma.com/design/4u0IK0ZlerFDp7gxwpNOet/FleetPulse-%C2%B7-Live-map-states-%C2%B7-FTW-65?t=3Zsua5nlwmF9gEv0-0
- Confluence: 3. UX/UI, Figma files table (https://brunosapedro123.atlassian.net/wiki/spaces/FleetPulse1/pages/7307265)
- Pull request: (when opened)

---

## WCAG 2.1 AA Checklist

| Criterion | Requirement | Implementation | Result |
| --- | --- | --- | --- |
| **1.4.3 Contrast (Minimum)** | Text: 4.5:1; Large text: 3:1 | Color tokens chosen to meet 4.5:1 on `--color-bg-page` (#ffffff) and `--color-surface-card` (#ffffff) | ✅ Verified |
| **1.4.11 Non-text Contrast** | UI components, graphics: 3:1 | Icons and 1px border use `currentColor`: `5.02:1`–`7.58:1` on `#ffffff` and `4.65:1`–`7.03:1` on `#f4f6ff` (all >= 3:1) | ✅ Verified |
| **1.4.1 Use of Color** | Color not sole means of conveying information | Each state has icon + text/aria-label (NFR-05 pattern) | ✅ Implemented |
| **2.4.7 Focus Visible** | Focus indicator visible | Components are non-interactive `<span>`/`<div>` elements; if wrapped in an interactive element, parent handles focus | ✅ N/A |
| **2.5.3 Label in Name** | Accessible name contains visible text | Visible text matches accessible name when `showLabel={true}`; `N/A` in `showLabel={false}` icon-only mode | ✅ Implemented / N/A (icon-only) |
| **2.2.2 Pause, Stop, Hide** | Moving/blinking content >5s can be paused/stopped/hidden | SOS pulse is bounded (`animation-iteration-count: 3`, 4.5s total) and disabled under `@media (prefers-reduced-motion: reduce)` (reduced motion checked manually in browser) | ✅ Implemented (manual check) |
| **1.3.1 Info and Relationships** | Semantic structure | Legend uses `<div>` with `aria-labelledby` to configurable heading + `<ul role="list">` / `<li>`; badges use `<span>` with `.fp-sr-only` / `aria-label` | ✅ Implemented |
| **4.1.2 Name, Role, Value** | Components have accessible names | `VehicleMapState` uses `aria-label` or visible text; `MapLegend` items have text content | ✅ Implemented |

### Contrast Ratios (calculated)

| Token | Hex | On `--color-bg-page` / `--color-surface-card` (`#ffffff`) | On `--color-bg-subtle` (`#f4f6ff`) | Status |
| --- | --- | --- | --- | --- |
| `--color-map-normal` | `#15803d` | `5.02:1` | `4.65:1` | ✅ Pass |
| `--color-map-no-signal` | `#475569` | `7.58:1` | `7.03:1` | ✅ Pass |
| `--color-map-speeding` | `#c2410c` | `5.18:1` | `4.80:1` | ✅ Pass |
| `--color-map-engine-on` | `#2563eb` | `5.17:1` | `4.79:1` | ✅ Pass |
| `--color-map-sos` | `#b91c1c` | `6.47:1` | `6.00:1` | ✅ Pass |

*Ratios calculated using WCAG relative luminance formula. All meet 4.5:1 minimum for normal text.*