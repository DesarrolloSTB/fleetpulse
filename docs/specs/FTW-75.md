# FTW-75: Route history

| Field | Value |
| --- | --- |
| Jira | FTW-75 |
| Spec status | Draft |
| Product requirement | US-07 |

## 1. Context

Owners and admins can review one vehicle's movements for a day.

## 2. Requirement

Open Route history from the menu or History from a vehicle panel. Drivers have no history tab.

## 3. Contract

Use FTW-74 with consecutive Guayaquil midnights. Split ranges above 10,000 points.
Leave out alerts because GET /v1/alerts returns only the newest 200 with no date range.
The route package simplifies coordinates and measures distance to a route. It has no total length operation.
The web image compiles the WebAssembly module, and the page policy allows it with `wasm-unsafe-eval`. Without the module the page uses the JavaScript version.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | Personal, Fleet or Business plan | Choose a date | Allow 7, 30 or 90 local days including today. |
| 2 | A route | Open history | Fit the simplified line and label its ends. |
| 3 | Recorded positions | Play, pause or seek | Show the current time and speed. At 1x one minute of the trip lasts one second; 4x and 16x are faster. |
| 4 | An expired day | Load positions | Show “This data is no longer available” and offer a retry. |
| 5 | A vehicle panel | Open History and press Back | Show that vehicle's history and return to the map. |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | Local dates, requests, playback and view states | Vitest | Web workspace |
| Manual | Map bounds, labels, phone controls and Back | Browser | Desktop and phone |
