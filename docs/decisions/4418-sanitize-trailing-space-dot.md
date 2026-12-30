# 4418 — A shortened name never ends in a space or a dot

A file name produced by `FileNames.sanitize` may be cut to `maxLength`, and
Windows forbids a file name that ends in a space or a dot. The rule: the
result never ends in a space or a dot, is never blank, never exceeds
`maxLength`, and when a short extension is kept the part before it ends in
neither. The cut trims the kept stem again, so a run of spaces or dots that
the cut exposes is removed in full.

Trade-off: the result may be shorter than `maxLength`. Trimmed characters are
dropped rather than refilled from the tail of the original name, which keeps
the rule simple and leaves names that need no shortening exactly as they were.