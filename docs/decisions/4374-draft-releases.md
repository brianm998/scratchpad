# 4374 — Stage tagged builds as drafts

A release tag identifies a commit reachable from main. Use canonical decimal
components without leading zeros so filenames and numeric installer versions
agree. The shared range is 1–255, 0–255 and 0–65535. A manual run supplies
the same version without the first v and has read access only.

Serialize draft updates per tag. Keep the draft's notes on retry and replace
the four named installers and checksum file. Fail on a lookup error, multiple
matches or a published release. Publication stays with the owner.

**Superseded in part, 2027-01-01:** the version range above no longer applies; see the
end of `docs/decisions/4671-release-tag-build-suffix.md`.
