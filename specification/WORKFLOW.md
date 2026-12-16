# Specification-driven development

1. Start from the deployed behavior and the source repositories in [project.yaml](project.yaml). Record which claims come from Silent, which come from repository documentation, and which are proposals.
2. Open a packet under `plans/YYYY-MM/DD/<topic>/` and add it to [the open index](../plans/open.md). Use `plans/` for the work package history and `specification/` for requirements maintained across changes. Write the outcome, options, unresolved decisions, and observable exit checks in `plan.md`.
3. Record accepted behavior in [spec.md](spec.md). For an interface change, link the supplying service's contract or owning plan and record the clients affected. Keep local checkout paths relative to the `dev` root defined by the [Electro Context path convention](https://github.com/VectorMind/electro-context/blob/main/config/README.md).
4. Create `implementation.md` when opening a plan and put `Status: Open` on its first line. Record completed work and verification there. Set `Status: Closed` on completion or supersession and link any successor. Use `test.md` for durable verification evidence, including device, app build, backend revision where known, and any checks still pending.
5. Move a packet to [the closed index](../plans/closed.md) once its exit checks are met and its accepted decisions are reflected in the spec.
