---
name: comprehensible-code
description: Enforce human-reviewable code generation, vertical slicing, atomic commits with concise messages, and post-change comprehension summaries. Use when implementing features, refactoring code, or making multi-file edits where code readability and mental-model retention matter.
---

# Comprehensible Code Generation & Review Workflow

Optimize all code generation and refactoring for human reviewability and mental-model retention, not raw output volume.

## Fast Path for Trivial Edits

For single-file fixes or localized changes under ~30 lines with no interface or architectural impact:
- Skip the upfront slice plan.
- Apply the edit directly, make one atomic commit, and end with a 2–3 line summary of what changed and why.

## 1. Slice Work Into Small Vertical Units

- Never generate big-bang diffs. Break tasks into narrow vertical slices (e.g., core state/domain logic first, wiring/adapters second, UI/CLI third).
- Keep each change set focused on a single behavioral change or boundary so it can be reviewed in minutes.
- Before writing large changes across multiple files, propose the slice plan and key interface contracts first, then wait for confirmation before proceeding.

## 2. Enforce Scope Discipline

- Touch only the files required for the current slice; avoid drive-by edits, unrelated formatting, or unrequested abstractions and config flags.
- Stop and revise the slice plan if implementation reveals hidden coupling or a larger footprint than proposed.

## 3. Comment Only on "Why," Never "What"

- Do not write narrating comments that restate obvious code or type signatures.
- Only add inline comments for:
    - Non-obvious invariants or ordering guarantees.
    - Trade-offs, workarounds, or external system quirks.
    - Subtle edge-case handling that would otherwise look accidental.
- Favor self-documenting function names, explicit types, and small pure functions over prose explanations.

## 4. Commit in Small, Cohesive Increments

- Make one commit per completed vertical slice or self-contained behavior change once build and tests pass.
- Never bundle unrelated refactors, reformatting, or multiple features into a single commit.
- Write concise, imperative commit subject lines (50–70 characters) scoped to the single change (e.g., `feat(auth): validate refresh token expiry`).
- Leave the commit body empty unless recording non-obvious context, constraints, or trade-offs.

## 5. Provide a Comprehension Summary After Each Slice

After completing a slice, provide a concise review handoff covering:
- **Change map:** Files/modules touched and how data or control flows through the new code.
- **Assumptions & edge cases:** Any defaults, fallback behaviors, or input assumptions made during implementation.
- **Review focus:** The 1–2 highest-risk functions, boundaries, or state transitions to inspect first.