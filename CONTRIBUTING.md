# Contributing

## Purpose and License

Thank you for contributing to Artisan Brewing. All contributions are licensed under the GNU General Public License v3.0, the same license as the project. By submitting a contribution, you agree that your work will be licensed under GPL-3.0.

## Design Principles

Artisan Brewing is vanilla-first and server-side. The plugin requires no client mod, resource pack, or NMS. It answers with sound, particles, and liquid colour; during play text appears only in the Action Bar, never in chat (only administrator commands use chat). Every behavioral rule is defined in `openspec/specs/`; the spec wins over the narrative docs on conflict.

## Prerequisites and Setup

- JDK 25, git, and a PaperMC 26.1+ server for manual testing
- The OpenSpec CLI for spec work

1. Clone `https://github.com/Pashinoh/Artisan-Brewing`.
2. Run `.\gradlew.bat build --no-daemon` to compile and run tests.
3. Run `.\gradlew.bat runServer` to start a local Paper 26.1.2 server with the plugin installed.

## The Spec-Driven Workflow

The `openspec/specs/` directory is the normative source. Each change lives in a folder under
`openspec/changes/<change-id>/` containing `proposal.md`, `design.md`, `tasks.md`, and any delta
specs under `specs/<capability>/spec.md`. Every requirement must have a scenario with a `WHEN` and a `THEN`.

1. Create a change folder with your changes.
2. Write requirements with scenarios in spec.md files.
3. Validate with `openspec validate --all --strict`.
4. Update `docs/DESIGN.md` and `docs/ROADMAP.md` when behavior changes.
5. Update the changelog.

## Branching and Pull Requests

- Branch from `main` (e.g., `fix/v0.8.5-stabilization`, `feat/<topic>`).
- One topic per branch.
- Use Conventional Commits (`fix(scope): …`, `feat(scope): …`, `docs: …`, `chore: …`, `refactor: …`, `test: …`).
- Open one pull request into `main` describing the behavior change.
- Never push directly to `main`.
- Include the gate results in the pull request description.

## Code Quality

- `allWarningsAsErrors = true` in the Kotlin compiler
- The `checkUnusedImports` Gradle task
- Zero `!!` (non-null assertion operator)
- No deprecated Paper 26.1+ APIs (build fails on them)
- No NMS and no shaded libraries
- No `java.util.List`/`Map`/`Set` imports (use Kotlin collections)
- Comments explain the why, not the what
- Keep changes as small as the behavior allows

## The Four Gates

| Gate | Command | What it proves |
| :--- | :--- | :--- |
| Build | `.\gradlew.bat clean build --no-daemon` | Compiles with warnings as errors, runs the unused-import check and the JUnit 5 suite, packages the jar |
| Jar audit | `powershell -ExecutionPolicy Bypass -File scripts\audit-jar.ps1` | No shaded libraries, no `net/minecraft` references, all resources present |
| Cross-version load | `powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1` | Paper 26.1.2, 26.2, 26.3 all load without errors |
| Spec validation | `openspec validate --all --strict` | All specs valid |

Run `.\gradlew.bat clean build --no-daemon` first, then the other gates in order. Do not run `gradlew clean` while a smoke test is in flight. The smoke test requires a free port range starting at 25566.

## Reporting Bugs

A good bug report includes: the Paper version, the Java version, the plugin version, the exact
steps to reproduce, and the relevant server log lines showing any error or exception. File issues
at the [GitHub issue tracker](https://github.com/Pashinoh/Artisan-Brewing/issues).