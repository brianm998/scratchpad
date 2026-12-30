#!/bin/sh
# Run the MASON launcher against a fake check script, without starting Gradle.
set -eu
launcher="$PWD/.mason/gradle.sh"
tmp=$(mktemp -d)
trap 'rm -r "$tmp"' EXIT
cd "$tmp"
mkdir -p scripts "full jdk/bin"
export PATH="$tmp:$PATH" JAVA_HOME="$tmp/full jdk"
printf '#!/bin/sh\necho "$RUNNER"\n' > hostname
printf '#!/bin/sh\necho '\''openjdk version "21.0.2"'\'' >&2\n' > "$JAVA_HOME/bin/java"
printf '#!/bin/sh\necho 21.0.2\n' > "$JAVA_HOME/bin/jpackage"
touch "$JAVA_HOME/bin/javac"
cat > scripts/check.sh <<'SH'
#!/bin/sh
set -eu
printf '%s\n' "$JAVA_HOME" "$(command -v java)" "$@" > actual
exit 17
SH
chmod +x hostname scripts/check.sh "$JAVA_HOME"/bin/*

check() {
    status=0
    sh "$launcher" --offline "two words" || status=$?
    [ "$status" = 17 ]
    printf '%s\n' "$@" --offline "two words" > expected
    diff -u expected actual
}

export RUNNER=Marmot
check "$JAVA_HOME" "$JAVA_HOME/bin/java" :desktopApp:checkRuntime
export HOME="$tmp"
fallback="$HOME/Library/Java/JavaVirtualMachines/other.jdk/Contents/Home"
mkdir -p "$fallback"
cp -R "$JAVA_HOME/bin" "$fallback/"
# Homebrew has jpackage but Compose rejects its vendor on macOS.
echo "echo OpenJDK Runtime Environment Homebrew >&2" >> "$JAVA_HOME/bin/java"
check "$fallback" "$fallback/bin/java" :desktopApp:checkRuntime
cp "$fallback/bin/java" "$JAVA_HOME/bin/java"
chmod -x "$JAVA_HOME/bin/jpackage"
check "$fallback" "$fallback/bin/java" :desktopApp:checkRuntime
export RUNNER=elsewhere
check "$JAVA_HOME" "$(command -v java)"
