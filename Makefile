# ScratchPad developer shortcuts.
#
# Both targets pass --no-build-cache. Gradle's build cache (enabled in
# gradle.properties) can hand back a stale compiled jar, which shows up as
# "Unresolved reference" errors for code that is plainly in the source. Normal
# up-to-date checking still applies, so repeat runs stay fast.

GRADLE := ./gradlew --no-build-cache

.PHONY: run clean

# Build whatever changed and start the desktop app.
run:
	$(GRADLE) :desktopApp:run

# Delete all build output, so the next `make run` compiles everything fresh.
clean:
	$(GRADLE) clean
