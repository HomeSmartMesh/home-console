# Home Console agent entry point

Read [WORKFLOW.md](specification/WORKFLOW.md), [project.yaml](specification/project.yaml), and [spec.md](specification/spec.md), then pick up active work from [plans/open.md](plans/open.md).

Home Console owns the Android client, its user flows, and its expectations of backend interfaces. [Electro Context](https://github.com/VectorMind/electro-context) is the central index for firmware, devices, and cross-component integration. Home Automation, the deployed web apps, and device projects own their implementations. Follow the owning repository's instructions before changing an interface and link the two plans when a change crosses repositories.

Record evidence and its date. Keep temporary captures and investigations in the ignored `.cache/` directory. Keep credentials and device-specific access details outside tracked files. Leave commits, pushes, deployment and device writes to explicitly requested work.

Keep durable requirements in `specification/` and dated work packages in `plans/`. Leave planning edits uncommitted unless explicitly requested. Commit verified implementation progress in the owning code repository.

See the [shared specification and deployment record](specification/README.md) for cross-repo ownership and pinned revisions.
