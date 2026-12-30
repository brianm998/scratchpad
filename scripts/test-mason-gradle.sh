#!/bin/sh
# Run the MASON launcher against a fake check script, without starting Gradle.
set -eu
launcher="$PWD/.mason/gradle.sh"
tmp=$(mktemp -d)
trap 'rm -r "$tmp"' EXIT
cd "$tmp"
app=desktopApp/build/compose/binaries/main/app/ScratchPad.app
export app
mkdir -p bin scripts "full jdk/bin"
export PATH="$tmp/bin:$PATH" JAVA_HOME="$tmp/full jdk"

# The launcher asks uname and sysctl what host it is on, so both are fake here.
# The default is a step of MASON's coordinator, which runs under Rosetta: uname
# -m says x86_64 on an Apple silicon Mac and only the kernel query is right.
printf '#!/bin/sh\ncase "$1" in -s) echo "$FAKE_OS" ;; *) echo "$FAKE_MACHINE" ;; esac\n' > bin/uname
printf '#!/bin/sh\necho "${FAKE_ARM64:-0}"\n' > bin/sysctl
chmod +x bin/uname bin/sysctl
export FAKE_OS=Darwin FAKE_MACHINE=x86_64 FAKE_ARM64=1

printf '#!/bin/sh\necho '\''openjdk version "21.0.2"'\'' >&2\n' > "$JAVA_HOME/bin/java"
printf '#!/bin/sh\necho 21.0.2\n' > "$JAVA_HOME/bin/jpackage"
touch "$JAVA_HOME/bin/javac"

# The fake Gradle records its arguments, stages a fixture app when FAKE_APP says
# what its license says, and exits with FAKE_STATUS.
cat > scripts/check.sh <<'SH'
#!/bin/sh
set -eu
printf '%s\n' "$JAVA_HOME" "$(command -v java)" "$@" > actual
if [ -n "${FAKE_APP:-}" ]; then
    mkdir -p "$app/Contents/app/resources" "$app/Contents/MacOS"
    printf '%s\n' "$FAKE_APP" > "$app/Contents/app/resources/LICENSE"
    cp "$fixture_bin" "$app/Contents/MacOS/ScratchPad"
fi
exit "${FAKE_STATUS:-17}"
SH
chmod +x scripts/check.sh "$JAVA_HOME"/bin/*
printf 'fixture license\n' > LICENSE

# run_launcher <the status the fake Gradle exits with>: run the launcher, keep
# its status in $status and its output in out.log and error.log.
run_launcher() {
    FAKE_STATUS=$1
    export FAKE_STATUS
    status=0
    sh "$launcher" --offline "two words" >out.log 2>error.log || status=$?
}

# check <the JAVA_HOME the launcher picks> <the java it picks> [goals...]: the
# fake script records those two, the goals and the launcher's own arguments.
check() {
    home=$1
    java=$2
    shift 2
    run_launcher 17
    [ "$status" = 17 ]
    printf '%s\n' "$home" "$java" "$@" --offline "two words" > expected
    diff -u expected actual
}

export HOME="$tmp"
check "$JAVA_HOME" "$JAVA_HOME/bin/java" :desktopApp:checkRuntime :desktopApp:createDistributable
fallback="$HOME/Library/Java/JavaVirtualMachines/other.jdk/Contents/Home"
mkdir -p "$fallback"
cp -R "$JAVA_HOME/bin" "$fallback/"
# Homebrew has jpackage but Compose rejects its vendor on macOS.
echo "echo OpenJDK Runtime Environment Homebrew >&2" >> "$JAVA_HOME/bin/java"
check "$fallback" "$fallback/bin/java" :desktopApp:checkRuntime :desktopApp:createDistributable
cp "$fallback/bin/java" "$JAVA_HOME/bin/java"
chmod -x "$JAVA_HOME/bin/jpackage"
check "$fallback" "$fallback/bin/java" :desktopApp:checkRuntime :desktopApp:createDistributable

# Every other system keeps the plain test run.
export FAKE_OS=Linux
check "$JAVA_HOME" "$(command -v java)"
export FAKE_OS=Darwin

# The app the build leaves behind must ship the repository's license and this
# Mac's architecture. Build a fixture launcher of whatever this compiler
# produces and read its architecture back, so the fixture works on either kind
# of Mac; FAKE_ARM64 then says whether the host is Apple silicon.
printf 'int main(void) { return 0; }\n' > main.c
if ! cc -o launcher "$tmp/main.c" 2>compiler.log; then
    echo 'no compiler: not checking the built app'
    exit 0
fi
built=$(/usr/bin/lipo -archs "$tmp/launcher")
case "$built" in
    arm64) FAKE_ARM64=1 ;; # An Apple silicon Mac, which the fake uname lies about.
    *) FAKE_ARM64=0; FAKE_MACHINE=$built ;;
esac
export FAKE_ARM64 FAKE_MACHINE fixture_bin="$tmp/launcher"

# No app at all: the license is the first thing the launcher looks for.
rm -rf "$app"
unset FAKE_APP
run_launcher 0
[ "$status" != 0 ]
grep -q 'is missing from the built app' error.log

# The license it ships is not the repository's.
export FAKE_APP='a different license'
run_launcher 0
[ "$status" != 0 ]
grep -q 'differs from the repository LICENSE' error.log

# The license is right but the launcher is of another architecture.
export FAKE_APP='fixture license'
FAKE_ARM64=0
FAKE_MACHINE=not-this-machine
run_launcher 0
[ "$status" != 0 ]
grep -q "is $built, expected not-this-machine" error.log

# Both right: the launcher succeeds after the build.
case "$built" in
    arm64) FAKE_ARM64=1 ;;
    *) FAKE_ARM64=0; FAKE_MACHINE=$built ;;
esac
export FAKE_ARM64 FAKE_MACHINE
run_launcher 0
[ "$status" = 0 ]
grep -q "^ok: the built app ships the repository license and is $built$" out.log
