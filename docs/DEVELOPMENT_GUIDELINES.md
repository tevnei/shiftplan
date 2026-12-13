# Development and reporting guidelines

## Branch and change practice

- Work in small, reviewable changes with descriptive branch names and commit messages.
- Keep shared API contracts backward-compatible where practical; discuss breaking changes with all module owners first.
- Do not commit generated output, local environment files, credentials, or SQLite runtime files.
- The person implementing a change runs relevant checks and reports exact commands and outcomes.

## Quality checks

- Use JDK 21 and the checked-in Gradle Wrapper.
- Run `./gradlew clean check` (Windows: `gradlew.bat clean check`) before integration when dependencies are available.
- Resolve failing tests, Detekt findings, and coverage gate failures; do not suppress or lower gates solely to obtain a green build.
- If an environmental restriction prevents a check, report the command, observed error, and unverified scope.

## Development log format

Add a dated entry to `DEVELOPMENT_LOG.md` containing:

1. Contributor and modules/files changed.
2. Completed work, stated as outcomes rather than plans.
3. Verification commands actually run and their pass/fail/block status.
4. Open issues or handoffs, if any.

Keep the log factual and concise. Planned work belongs in an issue or plan, not under completed work.
