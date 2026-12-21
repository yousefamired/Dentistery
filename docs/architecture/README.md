# Architecture guide

Everything you need to understand, explain and extend the clinic system without help.
Diagrams are written in **Mermaid** (diagrams as text), so they live in git next to the code and
change with it.

**How to view them:** open any file in VS Code and press `Ctrl+Shift+V` (install the extension
"Markdown Preview Mermaid Support" once), or push the repo to GitHub, which renders them.

| # | File | Diagram type (UML name) | Answers the question |
|---|---|---|---|
| 1 | [01-use-cases.md](01-use-cases.md) | Use case diagram | Who uses the system and for what? |
| 2 | [02-modules.md](02-modules.md) | Component / dependency diagram | What are the parts and who may depend on whom? |
| 3 | [03-domain-model.md](03-domain-model.md) | Class diagram | What are the main things and how do they relate? |
| 4 | [04-database.md](04-database.md) | Entity-relationship diagram | How is it stored? |
| 5 | [05-states.md](05-states.md) | State machine diagrams | What life does a booking / receipt / instrument have? |
| 6 | [06-sequences.md](06-sequences.md) | Sequence diagrams | What happens, step by step, in the key flows? |
| 7 | [07-activities.md](07-activities.md) | Activity diagrams | How are the tricky calculations decided? |
| 8 | [08-layers-and-deployment.md](08-layers-and-deployment.md) | Layer + deployment diagrams | How is code organized inside a module, and where does it run? |
| 9 | [09-concepts.md](09-concepts.md) | — | The engineering concepts this project teaches, and where each one appears |

**Status legend used in every file:**
- **Stage 1 (exact)** — matches the approved plan `docs/superpowers/plans/2026-12-21-stage-1-foundation.md`.
- **Proposed** — a starting point for later stages; each module's model is agreed at its checkpoint
  before it is built (spec §9), and these diagrams are updated then.

Source of truth for *what* the system does: `docs/superpowers/specs/2026-12-21-dentistry-design.md`.
Decisions and their reasons: `docs/decisions/`.

**Generated diagrams:** once the backend exists, `ModularityTests` writes real module diagrams
(generated from the code itself) to `backend/target/spring-modulith-docs/`. Compare them with
[02-modules.md](02-modules.md): if they differ, the code has drifted from the design.
