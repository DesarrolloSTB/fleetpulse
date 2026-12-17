# ADR-008: Notifications

- **Status:** Accepted
- **Date:** 2026-11-27

## Context
FleetPulse must deliver real-time alerts inside the app (geofence events, stop requests, SOS) and trigger external workflows (customer emails, SOS escalation, daily reports, optional push).

## Options
1. **Build all notification channels inside `core-api`** (SMTP, escalation timers, report scheduling).
2. **Split in-app vs external:** WebSocket and system notifications inside the apps (web, desktop, Android), and **n8n** outside the app for customer emails, SOS escalation, daily reports, and optional push.

## Decision
Use WebSocket and system notifications in the app (web, desktop, Android) and n8n outside the app for customer emails, SOS escalation, the daily report, and optional push.

## Consequences
- **Good:** Keeps `core-api` focused on domain logic while allowing visual, fast iteration on external workflows in `automation/n8n`.
- **Bad:** Adds n8n as another service to deploy, secure, and keep in sync with `core-api` webhook contracts.
