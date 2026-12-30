# Home Console agent entry point

Read [WORKFLOW.md](specification/WORKFLOW.md), [project.yaml](specification/project.yaml), and [spec.md](specification/spec.md), then pick up active work from [plans/open.md](plans/open.md). The state of the app and the next topic are in [Open topics of the Home App](plans/2026-12/27/app-next/plan.md).

Home Console owns the Android client, its user flows, and its expectations of backend interfaces. [Electro Context](https://github.com/VectorMind/electro-context) is the central index for firmware, devices, and cross-component integration. Home Automation, the deployed web apps, and device projects own their implementations. Follow the owning repository's instructions before changing an interface and link the two plans when a change crosses repositories.

Record evidence and its date. Keep temporary captures and investigations in the ignored `.cache/` directory. Keep credentials and device-specific access details outside tracked files. Leave commits, pushes, deployment and device writes to explicitly requested work.

Keep durable requirements in `specification/` and dated work packages in `plans/`. Leave planning edits uncommitted unless explicitly requested. Commit verified implementation progress in the owning code repository.

See the [shared specification and deployment record](specification/README.md) for cross-repo ownership and pinned revisions.

## Independent of machine and agent

Rule of the owner, 2026-12-26. Any computer and any AI agent must be able to continue the work from a fresh clone.

- Knowledge, decisions and the way of working are Markdown files on GitHub. Large originals, such as photos and measurements, are in Google Drive. A chat, an agent's own memory or a single computer is never the only place.
- Merge what an agent learns into this repository's own documentation and knowledge, in the same change. Do not keep it in separate memory files of an agent. They are hard to maintain, and other computers and agents do not see them.
- Rules go into `AGENTS.md` or a file it links to. A file for one tool, such as `CLAUDE.md`, only points there.
- Use paths relative to the repository or the development folder, not the path of one computer.
- Only disposable, generated test files stay uncommitted, in `.cache/`.
- Keys, sign-ins and other secrets are the exception. They stay out of git, and the documentation names where they are kept.
