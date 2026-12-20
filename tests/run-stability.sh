#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
src=app/src/main/java/app/folio
javac -d "$work" "$src/SpeechTiming.java" "$src/SoundScenes.java" "$src/Recording.java" "$src/TranslationJob.java" tests/SpeechTimingTest.java tests/SoundScenesTest.java tests/CompressedRecordingTest.java tests/TranslationResumeTest.java
for test in SpeechTimingTest SoundScenesTest CompressedRecordingTest TranslationResumeTest; do
  java -cp "$work" "app.folio.$test"
done
