---
name: work-issue
description: Implement a GitHub issue of this repo end to end — read it, plan, implement, test, commit with issue reference, push to master, tick acceptance criteria. Use when the user says "do #N", "work on issue N", "next issue", or similar.
---

# Work an issue

1. **Read the issue and its epic**
   - `gh issue view <N> --comments`
   - Find the epic of the same milestone (`gh issue list --milestone "<milestone>" --label type:epic`) for context.
   - If the user said "next issue", pick the lowest-numbered open non-epic issue of the lowest open milestone
     (`gh issue list --state open --json number,title,milestone,labels`) and confirm the choice in one line.

   - Move it to **In Progress** on the project board: `.claude/skills/work-issue/board.sh <N> "In Progress"`.

2. **Check the rules in CLAUDE.md before designing.** In particular:
   - Milestone is not Phase 6 → no LLM/AI calls. Use forms and rule-based logic.
   - No new infrastructure services.
   - Tenant-owned data → `tenant_id` + RLS (use the `db-migration` skill).

3. **Plan briefly**: list the acceptance criteria and map each to concrete changes (migration, entity, service,
   endpoint, UI, test). If a criterion is ambiguous, pick a sensible option (the owner delegated product
   decisions), note it under "Implementation notes" in the issue body and record bigger ones in an ADR. Ask the
   user only when it conflicts with CLAUDE.md.

4. **Implement in small, verifiable steps.** For each step:
   - Backend: `make backend-test`.
   - Frontend: `make frontend-check`.
   - Commit + push each logical step:
     ```
     git add -A && git commit -m "<type>(<scope>): <summary>

     refs #<N>

     Co-Authored-By: ..." && git push origin master
     ```
     Types: `feat`, `fix`, `refactor`, `test`, `docs`, `chore`, `build`.
     There is no CI (GitHub is only used to host the repo) — local verification is the only gate.

5. **Review**: for changes touching persistence, queries or auth, run the `tenant-isolation-reviewer` agent and fix
   what it finds.

6. **Close out**
   - Tick the acceptance criteria that are done by editing the issue body (`gh issue edit <N> --body-file ...`).
   - When all criteria are done, the final commit uses `closes #<N>` (or `gh issue close <N> --comment "..."`),
     then `.claude/skills/work-issue/board.sh <N> Done`. Close the milestone's epic (and move it to Done) once all
     its child issues are closed.
   - Report to the user: what changed, what was verified (test output), anything left open.
