# ADR-007: Payments

- **Status:** Accepted; provider chosen in Sprint 4
- **Date:** 2026-11-27

## Context
FleetPulse offers tiered SaaS plans (e.g., retention and Business AI features) and needs a safe way to handle subscriptions and payment confirmation in a student/course environment without storing card data.

## Options
1. **Stripe or PayPal in sandbox mode**, using the provider's hosted checkout and webhook confirmation.
2. **Custom payment form** collecting card details in our frontend and forwarding them through `core-api`.

## Decision
Use Stripe or PayPal in sandbox mode, relying on the gateway's own hosted checkout and its webhook to confirm subscription state. The specific provider will be chosen in Sprint 4.

## Consequences
- **Good:** No PCI-DSS scope or sensitive card handling in FleetPulse, and reliable async payment state via webhooks.
- **Bad:** The provider (Stripe vs PayPal) is still open until Sprint 4, and webhook signature verification and local tunnel testing are required during development.
