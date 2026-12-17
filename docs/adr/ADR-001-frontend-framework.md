# ADR-001: Frontend framework (React with Vite, not Next.js)

- **Status:** Accepted
- **Date:** 2026-11-27

## Context
The course asks for React; the prototype already uses React 18 with Vite and React Router; the fleet app is behind a login and the landing page is a separate site.

## Options
1. React with Vite and React Router.
2. Next.js.

## Decision
Option 1: React with React Router, packaged with Tauri. Next.js is not used: the course asks for React, and React with Tauri is simpler for desktop and Android. The optional SSR, SSG, ISR and CSR item is covered without Next.js: SSG with Astro for the landing page and CSR with React for the app (see 4.1).

## Consequences
- **Good:** The prototype code is reused and the app is simple to package with Tauri.
- **Bad:** There is no server rendering in the fleet app.
