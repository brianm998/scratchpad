# 4627 — The CI watch gates on the whole ci.yml, and does not freeze on it

`.mason/mason.toml` now carries

```toml
[watch.ci]
enabled = true
gate = "ci.yml"
freeze_on_gate = false
```

Two choices are in it, and both were the owner's.

**The gate is the whole `ci.yml` workflow**, chosen by the owner on
2026-12-31. `gate` takes a workflow, so a red `test` job, a red `package` job
or a failure of the workflow itself all make the gate red; nothing narrows it
to one job. A narrower gate was not taken: `ci.yml` is two jobs behind one
concurrency group (`test`, then `package` with `needs: test`), so splitting it
would let a change land on a broken packaging step while still calling the
watch green, and it would need a per-job name that renames with the workflow.

**`freeze_on_gate = false`.** A red gate does not block a landing on a red
base. The alternative — freezing, so a red CI holds every landing until the
workflow is green again — was not taken, because a base that is already red for
reasons of its own would stop unrelated work from landing at all; the cost of
the choice is carried by the test step and by `on_red = "develop"`, not by a
gate.

The gate needs no workflow change: `.github/workflows/ci.yml` already runs on
pushes to `main` and on pull requests, and passes `apple_silicon: false` to the
`test` and `package` reusable workflows (see
`4499-apple-silicon-work-on-mason-macs.md`). The gradle suite stays pinned to
MASON's Macs with `github = false`, so this watch does not move those tests to
GitHub.