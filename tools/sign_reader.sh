#!/usr/bin/env bash
# Sign and optionally publish an already tested Folio Reader CI artifact.
# Requires an authenticated gh CLI and the ORIGINAL Reader PKCS#12 key.
set -euo pipefail
if [[ $# -lt 3 ]]; then
  echo "Usage: bash tools/sign_reader.sh BUILD_RUN SMOKE_RUN /secure/reader.p12 [--publish]" >&2
  exit 2
fi
build=$1
smoke=$2
key=$3
publish=${4:-}
repo=Cuby2000/Folio
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
signer="$sdk/build-tools/35.0.0/apksigner"
aapt="$sdk/build-tools/35.0.0/aapt"
expected=86b79fe05d0c6de4143be127c7634a6e704264ebb20d0840391d7f97e7c7fd9f
[[ -f "$key" && -x "$signer" && -x "$aapt" ]]
sha=$(gh run view "$build" -R "$repo" --json headSha --jq .headSha)
for run in "$build" "$smoke"; do
  [[ "$(gh run view "$run" -R "$repo" --json headSha,conclusion --jq '.headSha + " " + .conclusion')" == "$sha success" ]]
done
attempt=$(gh api "repos/$repo/actions/runs/$build" --jq .run_attempt)
tag="reader-preview-$build-$attempt"
[[ "$(gh release view "$tag" -R "$repo" --json isDraft,targetCommitish --jq '.targetCommitish + " " + (.isDraft|tostring)')" == "$sha true" ]]
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
gh run download "$build" -R "$repo" -n Folio-Reader -D "$work"
"$signer" sign --ks "$key" --ks-key-alias reader --out "$work/signed.apk" "$work/Folio-Reader.apk"
"$signer" verify --verbose --print-certs "$work/signed.apk" | grep -F "Signer #1 certificate SHA-256 digest: $expected"
"$aapt" dump badging "$work/signed.apk" | grep -F "package: name='app.folio.preview.studio.reader'"
cp "$work/signed.apk" Folio-Reader.apk
sha256sum Folio-Reader.apk > sha256.txt
if [[ "$publish" == "--publish" ]]; then
  gh release upload "$tag" -R "$repo" Folio-Reader.apk sha256.txt --clobber
  gh release edit "$tag" -R "$repo" --draft=false --prerelease --title "Folio Reader · verified update with bundled Qwen" --notes "Signed with the existing Reader certificate. CI build and emulator smoke test passed. Qwen is bundled; local preparation required. Real-device playback and background recovery still require verification. Do not uninstall the old app."
fi
echo "Verified signed APK: Folio-Reader.apk"
