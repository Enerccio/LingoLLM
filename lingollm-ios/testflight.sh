#!/bin/zsh
# Builds the iOS app for the App Store and uploads it to App Store Connect, where it appears in TestFlight after Apple
# processes it. No Xcode window: xcodebuild signs automatically (certificate and profiles created as needed) with the
# Apple ID signed in to Xcode (Settings -> Accounts), or with an App Store Connect API key when ASC_KEY_PATH is set (CI;
# the key's role must allow cloud-managed distribution certificates, which the team's notarization key does not).
#
#   ./testflight.sh                 archive, export and upload
#   ./testflight.sh --no-upload     archive and export an .ipa into target/export only
#
# Environment (defaults in brackets):
#   LINGOLLM_TEAM            the Apple team [UN7458WJ4G]
#   ASC_KEY_PATH         an API key (.p8) instead of the Xcode account [none]
#   ASC_KEY_ID           its key id
#   ASC_ISSUER           its issuer id
#   BUILD_NUMBER         the build number, which must grow with every upload [the commit count of HEAD]
#   MARKETING_VERSION    the version shown [LingoLLM's, from the root pom.xml]
# The app record (bundle id io.github.enerccio.lingollm) must exist in App Store Connect before the first upload.
set -euo pipefail
cd "${0:A:h}"

upload=true
[[ "${1:-}" == "--no-upload" ]] && upload=false

team=${LINGOLLM_TEAM:-UN7458WJ4G}
key=${ASC_KEY_PATH:-}
build=${BUILD_NUMBER:-$(git rev-list --count HEAD)}
auth=()
if [[ -n "$key" ]]; then
  auth=(-authenticationKeyPath "$key" -authenticationKeyID "$ASC_KEY_ID"
        -authenticationKeyIssuerID "$ASC_ISSUER")
fi
marketing=${MARKETING_VERSION:-$(python3 -c 'import sys, xml.etree.ElementTree as t; print(t.parse(sys.argv[1]).getroot().findtext("{http://maven.apache.org/POM/4.0.0}version"))' ../pom.xml)}
version=(MARKETING_VERSION="${marketing%-SNAPSHOT}")

xcodegen generate --spec project.yml --quiet
rm -rf target/LingoLLM.xcarchive target/export
mkdir -p target

echo "Archiving version ${marketing%-SNAPSHOT} build $build for team $team"
xcodebuild -project LingoLLM.xcodeproj -scheme LingoLLM -configuration Release -destination generic/platform=iOS \
  -archivePath target/LingoLLM.xcarchive -allowProvisioningUpdates "${auth[@]}" \
  DEVELOPMENT_TEAM="$team" CURRENT_PROJECT_VERSION="$build" "${version[@]}" archive > target/archive.log 2>&1 || {
  grep -E "error:|BUILD FAILED" target/archive.log | head -20; echo "Archive failed: target/archive.log"; exit 1; }

plist=ExportOptions.plist
if ! $upload; then
  plist=target/ExportOptions.local.plist
  sed 's#<string>upload</string>#<string>export</string>#' ExportOptions.plist > "$plist"
fi
echo "Exporting$($upload && echo ' and uploading')"
xcodebuild -exportArchive -archivePath target/LingoLLM.xcarchive -exportPath target/export \
  -exportOptionsPlist "$plist" -allowProvisioningUpdates "${auth[@]}"
echo "Done: build $build$($upload && echo ' is in App Store Connect (TestFlight after processing)' || echo ' in target/export')"
