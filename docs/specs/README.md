# Specs (Spec-Driven Development)

This folder holds one specification per Jira task, written **before** the code
(course requirement #23, SDD). Confluence: *FleetPulseWeb > 10. Planning > 10.4
Spec-Driven Development (SDD)*.

In FleetPulse, SDD means that the contract (OpenAPI, GraphQL schema, event or UI) and the
Given / When / Then acceptance criteria are agreed before the code. ODD (observability-driven
development) means that logs, metrics and Sentry errors are defined with each feature
(Confluence *9. Decisions*, open points).

## Files

| File | What it is |
| --- | --- |
| [`_template.md`](_template.md) | The template. Copy it for every task |
| `FTW-<n>.md` | The spec of one task, named with its Jira key |
| [`FTW-16.md`](FTW-16.md) | OpenAPI contract of the REST API (`packages/contracts/`) |
| [`FTW-32.md`](FTW-32.md) | Complete example: the monorepo task |
| [`FTW-36.md`](FTW-36.md) | SDD template task (this folder) |
| [`FTW-41.md`](FTW-41.md) | Keycloak realm for production and Tauri client (retroactive) |
| [`FTW-42.md`](FTW-42.md) | GitHub Actions CI/CD for QA and production (retroactive) |
| [`FTW-44.md`](FTW-44.md) | GraphQL endpoint for the fleet dashboard (core-api and web counters) |
| [`FTW-45.md`](FTW-45.md) | Public landing page with Astro (SSR) reading the Strapi CMS |
| [`FTW-46.md`](FTW-46.md) | Login with Keycloak and the vehicle list in apps/fleet |
| [`FTW-47.md`](FTW-47.md) | Images on Docker Hub and manual deployment runbook for QA and PROD |
| [`FTW-48.md`](FTW-48.md) | Terraform per environment (retroactive) |
| [`FTW-50.md`](FTW-50.md) | API gateway with Spring Cloud Gateway (retroactive) |
| [`FTW-51.md`](FTW-51.md) | Shared Postman workspace with QA and PROD environments |
| [`FTW-55.md`](FTW-55.md) | Backend unit and integration tests with JUnit 5, Testcontainers and a JaCoCo gate |
| [`FTW-56.md`](FTW-56.md) | CORS per environment and Keycloak resource server in core-api |
| [`FTW-57.md`](FTW-57.md) | Hexagonal structure of the backend and ArchUnit rules |
| [`FTW-58.md`](FTW-58.md) | Strapi CMS content models for the landing page (QA and PROD separate) |
| [`FTW-61.md`](FTW-61.md) | Operator live map in the fleet app with WebSocket (STOMP) updates |
| [`FTW-62.md`](FTW-62.md) | Owner/driver screen and customer view with live updates |
| [`FTW-63.md`](FTW-63.md) | Sentry in the Spring services and the fleet app, alerts per environment |
| [`FTW-70.md`](FTW-70.md) | Frontend unit tests with Vitest and Testing Library, and E2E tests with Playwright |
| [`FTW-73.md`](FTW-73.md) | Expiration and revocation of the customer tracking link (410 Gone) |
| [`FTW-78.md`](FTW-78.md) | Fleet assistant with Spring AI (POST /assistant/ask, OpenAI-compatible model) |
| [`FTW-89.md`](FTW-89.md) | apps/fleet packaged with Tauri for desktop and Android (QA and PROD) |
| [`FTW-91.md`](FTW-91.md) | Tauri build pipeline (Windows and Android) per environment |
| [`FTW-101.md`](FTW-101.md) | Dependency-Check, pnpm audit, local ZAP baseline and security headers |
| [`FTW-103.md`](FTW-103.md) | Lighthouse and axe audit of the three web apps, and its corrections |
| [`FTW-121.md`](FTW-121.md) | Site24x7 uptime checks per environment, with gateway health through Caddy |
| [`FTW-125.md`](FTW-125.md) | Docker image versioning |
| [`FTW-126.md`](FTW-126.md) | Publish every QA image to Docker Hub and enable QA web profile |
| [`FTW-130.md`](FTW-130.md) | OsmAnd / Traccar Client positions received in gps-gateway |
| [`FTW-131.md`](FTW-131.md) | SonarCloud quality gate on pull requests to dev, with frontend coverage |
| [`FTW-132.md`](FTW-132.md) | Promote dev to QA |
| [`FTW-134.md`](FTW-134.md) | Shared NVD cache for Dependency-Check |
| [`FTW-135.md`](FTW-135.md) | Fleet app shell, Live map and Vehicles screens from the Figma operator app |
| [`FTW-136.md`](FTW-136.md) | Keycloak login theme from the Figma login card, one-click login |
| [`FTW-170.md`](FTW-170.md) | GT06 device type and TCP login of the GS10G tracker |
| [`FTW-171.md`](FTW-171.md) | GT06 location and engine on/off packets of the GS10G tracker |
| [`FTW-172.md`](FTW-172.md) | Live state in Redis and position history in MongoDB |
| [`FTW-173.md`](FTW-173.md) | GPS port of QA with a fixed address |
| [`FTW-175.md`](FTW-175.md) | Add vehicle form for the account admin (web) |
| [`FTW-177.md`](FTW-177.md) | Users screen for the account admin (web) |
| [`FTW-182.md`](FTW-182.md) | Menu and home page by role and plan from `GET /v1/me` (web) |
| [`FTW-183.md`](FTW-183.md) | Driver "My vehicle" screen (web) |
| [`FTW-185.md`](FTW-185.md) | Sign-up flow: plan, account, GPS, summary and "Complete your payment" (web) |
| [`FTW-188.md`](FTW-188.md) | Vehicle statistics per day |
| [`FTW-282.md`](FTW-282.md) | Download the history as an Excel file |
| [`FTW-189.md`](FTW-189.md) | Statistics in the vehicle panel |
| [`FTW-190.md`](FTW-190.md) | Spike: GT06 packets of the WanWay GS10G tracker |
| [`FTW-278.md`](FTW-278.md) | Use the alarms of the GS10G tracker |
| [`FTW-193.md`](FTW-193.md) | Vehicle form: type, GPS installation pending and edit (web) |
| [`FTW-195.md`](FTW-195.md) | Vehicle status: online, parked and no signal |
| [`FTW-202.md`](FTW-202.md) | Cancel the share links of a person who loses the vehicle |
| [`FTW-200.md`](FTW-200.md) | Screens of trips, saved routes and customers |
| [`FTW-215.md`](FTW-215.md) | Internal endpoint for the pending-account cleanup |
| [`FTW-216.md`](FTW-216.md) | EventBridge starts the cleanup of the unpaid sign-ups |
| [`FTW-237.md`](FTW-237.md) | New landing page |
| [`FTW-239.md`](FTW-239.md) | One FleetPulse icon in every app |
| [`FTW-235.md`](FTW-235.md) | AI assistant screen for the Business account admin |
| [`FTW-240.md`](FTW-240.md) | Liquid glass bottom bar on phones and glass controls on the map |
| [`FTW-241.md`](FTW-241.md) | Account screen for every role, and the phone as GPS in Personal and for the vehicle owner |
| [`FTW-243.md`](FTW-243.md) | Interactive liquid glass on every screen |
| [`FTW-244.md`](FTW-244.md) | Name and logo of FleetPulse in every app |
| [`FTW-245.md`](FTW-245.md) | Lighter icons and specs without links to missing files |
| [`FTW-242.md`](FTW-242.md) | Trips with several routes, one link for each customer |
| [`FTW-246.md`](FTW-246.md) | Simulator of the GT06 hardware tracker |
| [`FTW-247.md`](FTW-247.md) | Trip states with colors, compact cards and old speeds |
| [`FTW-286.md`](FTW-286.md) | One format for the dates and times on every screen |
| [`FTW-248.md`](FTW-248.md) | Vehicle list and side menu that can be closed |
| [`FTW-249.md`](FTW-249.md) | Each trip as a line of stops, also between two routes |
| [`FTW-225.md`](FTW-225.md) | Windows app with a single window that remembers its size |
| [`FTW-251.md`](FTW-251.md) | Off-route alert only after the vehicle was on the road |
| [`FTW-252.md`](FTW-252.md) | Split two of the three longest classes of core-api (move code only) |
| [`FTW-257.md`](FTW-257.md) | Emails of the SOS and the alerts for the admins and the vehicle owner |
| [`FTW-281.md`](FTW-281.md) | Clearer design of the web screens, one PR for each |
| [`FTW-283.md`](FTW-283.md) | Review of the plans and the subscription with the Stripe sandbox |
| [`FTW-284.md`](FTW-284.md) | The price calculator without the data of a plan |
| [`FTW-259.md`](FTW-259.md) | The phone GPS plugin compiles for the Windows app |
| [`FTW-263.md`](FTW-263.md) | Liquid glass and the drop of the bar on the iPhone |
| [`FTW-203.md`](FTW-203.md) | Archive a vehicle instead of deleting it |
| [`FTW-209.md`](FTW-209.md) | Internal listener of the ALB and Caddy routes without the Spring gateway |
| [`FTW-206.md`](FTW-206.md) | Terraform module for the API Gateway HTTP API (QA) |
| [`FTW-207.md`](FTW-207.md) | CORS and the address of the API Gateway (QA) |
| [`FTW-211.md`](FTW-211.md) | Keycloak tokens and core-api CORS for the API Gateway |
| [`FTW-210.md`](FTW-210.md) | Separate addresses for the API and the WebSocket in the apps |
| [`FTW-234.md`](FTW-234.md) | Keep the vehicle limit when a downgrade and a new vehicle happen at the same time |
| [`FTW-232.md`](FTW-232.md) | The same loading, empty and error states on every screen |
| [`FTW-285.md`](FTW-285.md) | One shared window for forms, questions, Share and QR |
| [`FTW-277.md`](FTW-277.md) | Release of the apps (PROD): iOS build and page check on 403 |
| [`FTW-280.md`](FTW-280.md) | Buttons of the vehicle panel, Share and QR windows |
| [`FTW-287.md`](FTW-287.md) | SOS from the notification of the phone GPS |
| [`FTW-288.md`](FTW-288.md) | "Can share links" in the user form |
| [`FTW-291.md`](FTW-291.md) | The map credit does not open by accident on the phone |
| [`FTW-208.md`](FTW-208.md) | API Gateway decision record, proposal and QA check (preparation) |
| [`FTW-296.md`](FTW-296.md) | More positions of the phone GPS on the road, fewer when it is parked |
| [`FTW-300.md`](FTW-300.md) | Buttons in the same place, with space for a finger |
| [`FTW-303.md`](FTW-303.md) | The first sign-in does not ask for the last name |
| [`FTW-304.md`](FTW-304.md) | GPS signal and mobile signal of each vehicle |
| [`FTW-305.md`](FTW-305.md) | The logo starts without a pause after the welcome |
| [`FTW-306.md`](FTW-306.md) | The street and a near place of a position |
| [`FTW-307.md`](FTW-307.md) | Each alert keeps the place where it started |
| [`FTW-308.md`](FTW-308.md) | Driver, kilometers and time of each trip |
| [`FTW-309.md`](FTW-309.md) | Trip and route have one meaning in the app |
| [`FTW-311.md`](FTW-311.md) | Customer page with the steps of the delivery |
| [`FTW-312.md`](FTW-312.md) | Vehicle panel with two tabs, Now and Today |
| [`FTW-313.md`](FTW-313.md) | Watch a parked vehicle with one button |
| [`FTW-314.md`](FTW-314.md) | Moving or Stopped, also when the phone is the GPS |
| [`FTW-310.md`](FTW-310.md) | The Excel file says what each vehicle did in the week |
| [`FTW-315.md`](FTW-315.md) | The app in English or Spanish |
| [`FTW-316.md`](FTW-316.md) | The lint check reads the TypeScript files |
| [`FTW-317.md`](FTW-317.md) | The requests that one person can make in a minute |
| [`FTW-318.md`](FTW-318.md) | Limit of requests per client in gps-gateway and core-api |
| [`FTW-319.md`](FTW-319.md) | The Swagger page in core-api |
| [`FTW-320.md`](FTW-320.md) | Request id in the logs and answers of all the services |
| [`FTW-322.md`](FTW-322.md) | Update Astro (`^7.5.3`) and `@astrojs/node` (`^11.2.2`) in `apps/landing` |
| [`FTW-324.md`](FTW-324.md) | Update Vitest to 5.1.2 |
| [`FTW-325.md`](FTW-325.md) | The Back button closes the open panel first |
| [`FTW-299.md`](FTW-299.md) | Local test of API Gateway with Floci and DynamoDB port fix |
| [`FTW-119.md`](FTW-119.md) | Read-only MCP tools and stateless `/assistant/mcp` endpoint for the Business assistant |
| [`FTW-120.md`](FTW-120.md) | The SOS rings on the phone with the app closed |
| [`FTW-301.md`](FTW-301.md) | From the logo to the live map: sign-in, opening and loading icon |
| [`FTW-231.md`](FTW-231.md) | One style file per feature in the web app |
| [`FTW-253.md`](FTW-253.md) | Split App.tsx and the sign-up page into short files |
| [`FTW-187.md`](FTW-187.md) | Send, see and attend an SOS in the app |
| [`FTW-279.md`](FTW-279.md) | Alerts with the map always visible, and the bell of today |
| [`FTW-298.md`](FTW-298.md) | The bottom bar stays in its place on Android |
| [`FTW-332.md`](FTW-332.md) | Checks that do not fail by chance (core-api tests, landing page, browser test) |
| [`FTW-323.md`](FTW-323.md) | Update Strapi to 5.68.0 |
| [`FTW-326.md`](FTW-326.md) | Back does not start the Android app again |
| [`FTW-327.md`](FTW-327.md) | The live map on the phone works less |
| [`FTW-328.md`](FTW-328.md) | The vehicles slide over the live map on a phone |
| [`FTW-337.md`](FTW-337.md) | The web app and the customer page from Amazon S3 |
| [`FTW-329.md`](FTW-329.md) | Windows installer with the look of FleetPulse |
| [`FTW-330.md`](FTW-330.md) | Each load is a trip, and the trips are on a map |
| [`FTW-331.md`](FTW-331.md) | Saved routes on a map, with the names of their places |
| [`FTW-333.md`](FTW-333.md) | The live map shows the route of the selected vehicle |
| [`FTW-334.md`](FTW-334.md) | A driver can add a trip when the admin allows it |
| [`FTW-335.md`](FTW-335.md) | Save the other ways of a route |
| [`FTW-336.md`](FTW-336.md) | Fields, date and contrast on a phone |
| [`FTW-338.md`](FTW-338.md) | A deploy shows the new sign-in page at once |
| [`FTW-339.md`](FTW-339.md) | The app waits when several people use it on the same network |
| [`FTW-340.md`](FTW-340.md) | The upgrade files run again when the new alerts already exist |
| [`FTW-341.md`](FTW-341.md) | Two clear links, and a page for the customer with the look of the app |
| [`FTW-342.md`](FTW-342.md) | Plan a trip or a route on a big map that finds the places |
| [`FTW-343.md`](FTW-343.md) | Trips section for the driver and the vehicle owner |
| [`FTW-344.md`](FTW-344.md) | Ask before a second phone takes the place of the first one |
| [`FTW-345.md`](FTW-345.md) | Permissions of each driver and vehicle owner |
| [`FTW-346.md`](FTW-346.md) | Private link with the route, the driver and the SOS |
| [`FTW-347.md`](FTW-347.md) | Send the link of a trip to the customer by email |
| [`FTW-348.md`](FTW-348.md) | Slide to mark the arrival, and clearer buttons |
| [`FTW-349.md`](FTW-349.md) | Tracking page in Spanish when the phone is in Spanish |
| [`FTW-351.md`](FTW-351.md) | The detail of an alert in Spanish |
| [`FTW-352.md`](FTW-352.md) | The phone of the driver does not move a parked truck |
| [`FTW-353.md`](FTW-353.md) | Show which devices of a vehicle are on |
| [`FTW-354.md`](FTW-354.md) | The phone rings when somebody can be taking the vehicle |
| [`FTW-355.md`](FTW-355.md) | Opening: one thing after the other, from the F to the live map |
| [`FTW-356.md`](FTW-356.md) | A truck that moves stays online and does not jump on the map |
| [`FTW-357.md`](FTW-357.md) | Start a new trip from the place of the vehicle |
| [`FTW-359.md`](FTW-359.md) | Tell the driver when Android can pause the phone GPS |
| [`FTW-360.md`](FTW-360.md) | Find a saved route by its two cities, and keep the route of a trip |
| [`FTW-361.md`](FTW-361.md) | The admin corrects a trip: its places, its path and its customer |
| [`FTW-362.md`](FTW-362.md) | The admin deletes a user from the Users screen |
| [`FTW-363.md`](FTW-363.md) | Show the speed of each moving vehicle on its marker |
| [`FTW-366.md`](FTW-366.md) | Show where each vehicle is, and say each thing only once |
| [`FTW-367.md`](FTW-367.md) | Keep the session for 30 days with Remember me |
| [`FTW-368.md`](FTW-368.md) | Edit vehicles, users and customers in one side panel |
| [`FTW-369.md`](FTW-369.md) | A vehicle with several owners |
| [`FTW-376.md`](FTW-376.md) | Places with a name, and alerts when a vehicle enters or leaves |
| [`FTW-377.md`](FTW-377.md) | What the driver sees while driving, and when each trip arrives |
| [`FTW-378.md`](FTW-378.md) | Show from where to where with our own mark |
| [`FTW-379.md`](FTW-379.md) | The time with the engine on without moving |

## How to use it

1. Before you move a task to **In progress**, copy the template:
   ```bash
   cp docs/specs/_template.md docs/specs/FTW-<n>.md
   ```
2. Fill every section: context, requirement (#1 to #26 and US / FR), contract, Given / When /
   Then criteria, test plan, observability, and the QA and production impact.
3. Commit the spec as the first commit of the task branch
   (`docs(FTW-<n>): add SDD spec`) and link it in the Jira task.
4. Keep the spec up to date while you work. In the PR, fill the **SDD Spec** line of the PR
   template with `docs/specs/FTW-<n>.md`.

## Rule (Definition of Ready)

From Sprint 2, **no task moves to In progress without its spec linked in Jira**. It is one item
of the Definition of Ready in Confluence *10.5 Documentation and backlog audit*. Reviewers
check that the PR matches its spec, as part of the
[Definition of Done](../definition-of-done.md) ("SDD specs updated").
Spikes and documentation-only tasks may write "not applicable" in the sections that do not
apply, but still need the spec.

## Retroactive specs

A Sprint 2 task that was merged before its spec existed (FTW-41, FTW-42, FTW-48 and FTW-50)
gets a retroactive spec written from the merged code, like `FTW-32.md`. It records the
evidence for each criterion and marks with **To confirm** anything the repository cannot
prove. It never replaces the rule above for the tasks that have not started yet.
