# FTW-54: Shared design system in packages/ui

| Field | Value |
| --- | --- |
| Jira | [FTW-54](https://brunosapedro123.atlassian.net/browse/FTW-54) |
| Owner | Esteban Narváez (UI/UX) |
| Sprint | Sprint 3 |
| Spec status | Implemented |
| Course requirement | #4 Microfrontends and #10 Design principles (DRY) (Confluence 1.3 Scope and technology checklist) |
| Product requirement | NFR-05: every status shows color, icon and text |
| Branch | `feature/FTW-54-design-system` |

## 1. Context

FleetPulse has three frontends: the fleet app and the customer page (React) and the public
landing page (Astro). ADR-014 says they share one design library, `@fleetpulse/ui` in
`packages/ui`.

Today that package only has a `Button` with no styles. The Figma tokens (colors, fonts,
radius, shadows) exist only inside the landing, in
`apps/landing/src/styles/global.css` (FTW-19, FTW-45). The fleet and customer apps
have no styles at all. So the same values would have to be copied into every app, which
breaks DRY (ADR-029).

Depends on: FTW-19 and FTW-20 (Figma), FTW-45 (landing tokens), ADR-014, ADR-029,
Confluence 3. UX/UI.

## 2. Requirement

- **Course requirement:** #4 and #10: one shared library used by the three frontends, so
  each design value is written once.
- **Product requirement:** NFR-05: a status is never shown by color alone; it also has an
  icon and a text.
- **In scope:**
  - The Figma tokens as CSS variables in `packages/ui/src/tokens.css`, moved from
    the landing with the same names, so nothing changes visually.
  - Base component styles in `packages/ui/src/components.css`, using only tokens.
  - Components: `Button` (primary and secondary), `StatusBadge` and `Card`.
  - A showcase page with every component (`pnpm --filter @fleetpulse/ui showcase`).
  - The fleet app, the customer page and the landing use the shared styles. The fleet
    vehicle list shows its status with `StatusBadge`.
- **Out of scope:**
  - `Modal` and `MapPanel`: added when the live map needs them (FTW-61, FTW-65). YAGNI.
  - Font loading: each app keeps loading its fonts; the tokens only name them.
  - Map and alert states design: FTW-65.

## 3. Contract

**UI library (`@fleetpulse/ui`):**

| Export | What it is |
| --- | --- |
| `@fleetpulse/ui/styles.css` | Tokens and component styles. Each app imports it once. |
| `@fleetpulse/ui/tokens.css` | Only the tokens, for apps with their own styles (the landing). |
| `Button` | `<button>` with `variant`: `"primary"` (default) or `"secondary"`. |
| `StatusBadge` | `status`: `"online"`, `"offline"`, `"no-data"` or `"alert"`, and an optional `label`. Shows color, icon and text. |
| `Card` | Box with the card background, border, radius and shadow. Optional `title`. |

**Status badge (NFR-05):**

| Status | Color token | Icon | Default text |
| --- | --- | --- | --- |
| `online` | `--color-status-success` | ● | Online |
| `offline` | `--color-text-muted` | ○ | Offline |
| `no-data` | `--color-text-muted` | – | No data |
| `alert` | `--color-status-danger` | ! | Alert |

The icon is decorative (`aria-hidden`); the text is what screen readers read.

**Infrastructure:** `apps/landing/Dockerfile` also copies `packages/ui`
(and its `Dockerfile.dockerignore` lets it in), because the landing build now reads the
tokens from there.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | The shared tokens | A token value changes in `tokens.css` | The fleet app, the customer page and the landing show the new value with no other change |
| 2 | The component styles | Someone reads `components.css` | It has no fixed color, font or radius: only `var(--...)` tokens |
| 3 | A vehicle with status `online`, `offline` or no data | The fleet vehicle list is shown | The status has a color, an icon and a text |
| 4 | The landing after the change | It is built and opened | It looks the same as before (same token names and values) |
| 5 | The showcase page | It is opened | It shows every component and every status |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | `Button` variants, `StatusBadge` icon and text per status, `Card` title | Vitest and Testing Library | CI on every PR |
| Unit | Fleet vehicle list still renders its rows with the badge | Vitest and Testing Library | CI on every PR |
| Manual | Showcase page, fleet vehicle list and landing look right | Browser (screenshots in the Jira task) | Local and QA |

## 6. Observability (ODD)

Not applicable: no runtime code on the server.

## 7. QA and production impact

- **Validation in QA:** open the landing and the fleet vehicle list in QA; the landing looks
  the same and the list shows colored status badges.
- **Promotion to production:** in the weekly `test` → `main` PR, after the QA check passes
  (Confluence 6.1).
- **Configuration per environment:** none.
- **Rollback:** revert the PR. The landing goes back to its own copy of the tokens.

## 8. Risks and open points

- The tokens come from the landing Figma (*Landing – Web 1440*). If the app Figma
  (*FleetPulse – App*) has different values, they are added to `tokens.css` with new names.

## 9. Links

- Jira: FTW-54 (blocks FTW-67; used by FTW-61 and FTW-65)
- Confluence: 3. UX/UI, ADR-014, ADR-029
- Pull request: <link when opened>
