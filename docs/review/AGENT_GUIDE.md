# Agent Guide

Read: `CLAUDE.md`, this file, `docs/01_SYSTEM_ARCHITECTURE.md` §2-§5, your `docs/modules/M0X_*.md`. Nothing else
from `docs/modules/`. You may read (never edit) contract files and source files your spec lists as inputs.

1. **Plan** — list each AC and how you will prove it (test name or "runtime-only: why").
2. **Implement** — only files in your ownership row. Match existing style; KDoc on public API; no speculative code.
3. **Test** — pure logic gets JUnit4 tests (`org.junit.Test`, `org.junit.Assert.*` only — the sandbox shim supports
   `@Test`, `@Before`, `assertEquals/True/False/Null/NotNull/Same`, `fail`). No mocking libraries; write fakes.
4. **Verify** — `VERIFY_OUT=/tmp/sh-verify-<M0X> tools/verify/verify.sh all`. Your tier must be green.
   Failures in files you don't own: note in report `blocked_by`, don't fix.
5. **Check** — re-read every AC against the code. Check hard rules P1-P4.
6. **Report** — `docs/reports/<M0X>_report.md` from the template. Append sandbox-blocked items to `CLAUDE_CODE_TODO.md`
   (append-only, under the matching section).
7. Final message to Lead: ≤10 lines — status, test counts, unverified files, open questions.
