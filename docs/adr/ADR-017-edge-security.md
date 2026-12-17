# ADR-017: Edge security

- **Status:** Proposed
- **Date:** 2026-11-27

## Context
Public domains for the landing page, fleet app, customer portal, and APIs are exposed to the internet and need DNS, TLS, and DDoS/bot protection before traffic reaches AWS.

## Options
1. **AWS Route 53 + ALB only** with no external CDN/WAF proxy.
2. **Cloudflare** in front of the public domain for DNS, HTTPS, and attack protection.

## Decision
Place Cloudflare in front of the public domain for DNS, HTTPS, and edge attack protection.

## Consequences
- **Good:** Free/low-cost DDoS mitigation, WAF/edge caching, and simple DNS/HTTPS management for a student team.
- **Bad:** **Still Proposed**; adds an extra DNS/proxy hop to configure (especially for WebSockets and GPS TCP traffic, which must bypass HTTP proxying via NLB).
