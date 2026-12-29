#!/bin/sh
set -eu

case "$(hostname -s | tr '[:upper:]' '[:lower:]')" in
    marmot) ;;
    *) exec scripts/check.sh "$@" ;;
esac

# java_home can return a runtime without packaging tools. Try other
# installations of the same major version before giving up.
for home in "${JAVA_HOME:-}" \
    "$HOME"/Library/Java/JavaVirtualMachines/*/Contents/Home \
    "$(/usr/libexec/java_home -F -v 21 2>/dev/null || true)" \
    /Library/Java/JavaVirtualMachines/*/Contents/Home
do
    [ -n "$home" ] && [ -x "$home/bin/javac" ] && [ -x "$home/bin/jpackage" ] || continue
    java_version=$("$home/bin/java" -version 2>&1) || continue
    case "$java_version" in
        *Homebrew*) continue ;; # Compose rejects this vendor on macOS.
        *'version "21.'*|*'version "21"'*) ;;
        *) continue ;;
    esac
    package_version=$("$home/bin/jpackage" --version) || continue
    case "$package_version" in
        21|21.*) ;;
        *) continue ;;
    esac

    export JAVA_HOME="$home" PATH="$home/bin:$PATH"
    printf 'JAVA_HOME=%s\n%s\njpackage %s\n' "$JAVA_HOME" "$java_version" "$package_version"
    exec scripts/check.sh :desktopApp:checkRuntime "$@"
done

echo 'Install a full arm64 JDK 21 (e.g. Temurin, non-Homebrew) with jpackage on marmot or set JAVA_HOME to one.' >&2
exit 1
