# 4499 — Run the Apple silicon work on MASON's Macs, not on GitHub

GitHub's Apple silicon runners are short on capacity: waits of 5 to 13 minutes
are common and jobs have gone without a machine for longer. MASON's own Macs
run the same tests before a change lands, so they also build the app.

`test.yml` and `package.yml` take an `apple_silicon` input, true by default,
and build their matrix with an expression over two literal lists. CI passes
`false` to both, so a push runs the tests on Ubuntu and Windows, packages the
Intel Mac, Windows and Linux installers, and asks no Apple silicon machine for
anything. Release passes neither, so a release still tests and packages on
Apple silicon.

The gradle suite is pinned to MASON's Macs (`github = false` in
`.mason/mason.toml`): CI no longer runs those tests on a Mac, and a GitHub
Linux machine would not build the app the launcher checks. On every Mac the
launcher selects a full JDK 21, runs the tests and `createDistributable`, then
checks the app it built — never a disk image and never the app itself, since
both would open a window.

The architecture of the built launcher is compared with the architecture of
the hardware, asked from the kernel (`hw.optional.arm64`), not with `uname -m`.
MASON's coordinator runs under Rosetta, where `uname -m` answers `x86_64` on an
Apple silicon Mac while Gradle builds an `arm64` app; comparing with `uname -m`
there would fail every run.
