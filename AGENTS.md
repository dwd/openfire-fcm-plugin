# Repository working instructions

- Always commit completed work. Multiple commits for a single user instruction
  are fine; use coherent commits and include all changes made for that work.
- Give every commit a short, descriptive headline followed by a detailed body.
  The body must explain the code changes and their purpose, and describe testing:
  tests added or changed, commands run, results, and any verification limitations.
  Do not claim checks that were not performed.
- Always add useful tests for the work. Cover expected behavior, failure cases,
  and relevant security or policy boundaries. Refactor existing code when needed
  to make behavior testable rather than leaving it untested.
- Run the relevant tests and build checks before committing. For plugin changes,
  use `mvn verify`, including JSP compilation and plugin packaging. Check relevant
  dependency compatibility when changing integration or dependency behavior.
- Never call real Firebase Cloud Messaging endpoints from automated tests; mock
  the FCM HTTP client/credentials instead.
- Maintain the overall design in `doc/design.md`, including decisions,
  assumptions, scope, test coverage, and known limitations.
- Stop and ask questions when requirements or design choices need clarification.
  Record the resulting decisions in the design document.
- Do not introduce backwards compatibility cases (legacy fallbacks, deprecated
  overloads, dual code paths for old and new data formats, etc.) without a
  direct, stated need. Prefer changing call sites and stored data over
  preserving old shapes "just in case".

## Project context

This plugin implements an Openfire "App Server" relay for XEP-0357 Push
Notifications: it advertises `urn:xmpp:push:0`, handles the client-facing
`<enable/>`/`<disable/>` registration IQs, stores the resulting push-node to
FCM-token mapping, and forwards offline-message wake-up notifications to
Google Firebase Cloud Messaging using an admin-configured service account.
No other Openfire plugin in this ecosystem currently separates XEP-0357's
client-facing registration from backend delivery, so this plugin owns both
roles; see `README.md` for the integration rationale. The minimum runtime is
Java 17. The test suite uses fake/injected adapters for persistence, the
Openfire runtime, and the FCM HTTP client, so it does not require a running
Openfire server or real Firebase credentials.
