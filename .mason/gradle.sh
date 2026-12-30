#!/bin/sh
set -eu

# Every Mac runs the tests and builds the app; GitHub's Apple silicon machines
# are only used for releases now, so this is where that work happens. Other
# systems keep the plain test run. Run this from the project root, as MASON
# does: scripts/check.sh and the built app are both found below it.
case "$(uname -s)" in
    Darwin) ;;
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
    scripts/check.sh :desktopApp:checkRuntime :desktopApp:createDistributable "$@"

    # Only the app on disk: a disk image opens a Finder window and the app
    # itself opens a window, so nothing here starts either.
    app=desktopApp/build/compose/binaries/main/app/ScratchPad.app
    license="$app/Contents/app/resources/LICENSE"
    if [ ! -f "$license" ]; then
        echo "error: $license is missing from the built app" >&2
        exit 1
    fi
    if ! cmp -s LICENSE "$license"; then
        echo "error: $license differs from the repository LICENSE" >&2
        exit 1
    fi
    # A step of MASON's coordinator can run under Rosetta, where uname -m says
    # x86_64 on an Apple silicon Mac; ask the kernel for the real architecture.
    if [ "$(sysctl -n hw.optional.arm64 2>/dev/null)" = 1 ]; then
        expected=arm64
    else
        expected=$(uname -m)
    fi
    # Another lipo can come first on PATH and refuse -archs: call this one by
    # its full path.
    built=$(/usr/bin/lipo -archs "$app/Contents/MacOS/ScratchPad")
    if [ "$built" != "$expected" ]; then
        echo "error: $app/Contents/MacOS/ScratchPad is $built, expected $expected" >&2
        exit 1
    fi
    printf 'ok: the built app ships the repository license and is %s\n' "$built"
    exit 0
done

echo 'Install a full arm64 JDK 21 (e.g. Temurin, non-Homebrew) with jpackage on this Mac, or set JAVA_HOME to one.' >&2
exit 1
