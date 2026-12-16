# ShiftPlan changelog

## v1.0.1

- Lock ended shifts with confirmations, preserve historical minutes after deactivation and block reassignment of inactive workers through shift edits.
- Reject malformed JSON, unknown fields and timestamps outside UTC years 0000 through 9999. Check existing databases for extended years before upgrading.
- Add server logging and client regression tests for suspended HTTP calls and invalid IDs.
- Include a loadable Linux server image (shiftplan-server:1.0.1) alongside both application ZIP and TAR distributions.

## v1.0.0

Initial ShiftPlan server and CLI distribution. Both applications require Java 21.

- Manage employees, availability and shifts through 22 CLI operations backed by the v1 HTTP API. Use `--json` for scripts. Shared DTOs and UTC validation came from #17, server persistence and routes from #19, and the client from #20.
- Rank eligible employees by weekly minutes and ID. Check qualifications, gap-free availability, overlap, headcount and weekly limits before confirming or replacing an assignment (#18, #19).
- View weekly schedules, employee hours and unfilled shifts in the configured business zone. SQLite retains confirmed assignments between starts.
- Return structured API errors, reject invalid server ports and test packaged workflows including simultaneous confirmations and offline handling (#21).
- Group recommendation inputs by employee and enforce per-module coverage thresholds (#22).
- Provide TAR and ZIP launchers, SHA-256 checksums and a non-root Compose deployment with a health check and persistent storage.

Run `bin/server` followed by `bin/client` from the corresponding extracted directories. Windows launchers end in `.bat`. The default address is http://localhost:8080. Keep the service on a trusted network. Version 1 has no authentication and supports one server per database. See `docs/DEPLOYMENT.md` in the matching source revision.
