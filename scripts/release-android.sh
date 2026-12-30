#!/bin/bash
set -euo pipefail

cd "$(dirname "$0")/../kmp"
unset GH_TOKEN GITHUB_TOKEN
repository=dhavalshah05/AccountPal
output="$PWD/androidApp/build/packages"
signing_directory="$(cd ../.. && pwd)"
keystore="$signing_directory/accountpal-production.p12"
password_file="$signing_directory/accountpal-production-password.txt"

fail() {
    echo "$1" >&2
    exit 1
}

version_code() {
    local major minor patch
    [[ "$1" =~ ^(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]?)\.(0|[1-9][0-9]?)$ ]] ||
        fail "Expected a version like 1.4.0 with minor and patch from 0 to 99."
    IFS=. read -r major minor patch <<< "$1"
    echo $((major * 10000 + minor * 100 + patch))
}

check_build_tools() {
    if [[ -n ${JAVA_21_HOME:-} ]]; then
        export JAVA_HOME="$JAVA_21_HOME"
    elif [[ -x "/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/java" ]]; then
        export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
    fi
    [[ -n ${JAVA_HOME:-} ]] || fail "Set JAVA_21_HOME to JDK 21."
    export PATH="$JAVA_HOME/bin:$PATH"
    [[ -n ${ANDROID_HOME:-} ]] || fail "Set ANDROID_HOME to your Android SDK directory."
    tools="$ANDROID_HOME/build-tools/37.0.0"
    [[ -x "$tools/apksigner" && -x "$tools/aapt2" ]] || fail "Install Android SDK Build Tools 37.0.0."
    [[ -r "$keystore" && -r "$password_file" ]] || fail "Missing production signing files in $signing_directory."
}

build_android() {
    ./gradlew testAndroidHostTest --rerun :androidApp:testDebugUnitTest --rerun \
        :androidApp:lintRelease :androidApp:assembleRelease \
        -PaccountPalSigningDir="$signing_directory" \
        -PaccountPalVersionName="$version" -PaccountPalVersionCode="$code"
}

verify_apk() {
    local certificate apk_certificate metadata
    certificate=$(keytool -exportcert -alias accountpal-production -storetype PKCS12 \
        -keystore "$keystore" -storepass:file "$password_file" | shasum -a 256 | awk '{print $1}')
    apk_certificate=$("$tools/apksigner" verify --print-certs "$1" |
        sed -n 's/^.*certificate SHA-256 digest: //p' | sort -u)
    [[ "$apk_certificate" == "$certificate" ]] ||
        fail "The APK does not match the production signing certificate."

    metadata=$("$tools/aapt2" dump badging "$1")
    [[ "$metadata" == "package: name='dev.cwd.accountpal' versionCode='$code' versionName='$version'"* ]] ||
        fail "Unexpected APK application ID or version."
    [[ "$metadata" != *"application-debuggable"* ]] || fail "Refusing a debuggable APK."
}

package_android() (
    mkdir -p "$output"
    stage=$(mktemp -d "$output/stage.XXXXXX")
    trap 'rm -rf "$stage"' EXIT
    cp androidApp/build/outputs/apk/release/androidApp-release.apk "$stage/$apk"
    cd "$stage"
    verify_apk "$apk"
    shasum -a 256 "$apk" > "$apk.sha256"
    mv "$apk" "$apk.sha256" "$output/"
    cd "$output"
    shasum -a 256 -c "$apk.sha256"
    echo "Verified production APK (version code $code) ready at $output/$apk"
)

github() {
    GH_TOKEN="$release_token" gh "$@"
}

check_checkout() {
    [[ $(git branch --show-current) == main ]] || fail "Switch to main before publishing."
    changes=$(git status --porcelain)
    [[ -z "$changes" ]] || fail "Commit or stash changes before publishing."
    [[ $(git rev-parse HEAD) == "$revision" ]] || fail "HEAD changed during the build."
    git fetch --quiet --no-tags origin main
    [[ $(git rev-parse FETCH_HEAD) == "$revision" ]] || fail "Local main must match origin/main."
}

check_version() {
    local tags previous previous_code releases
    if git show-ref --verify --quiet "refs/tags/$tag"; then
        fail "Local tag $tag already exists."
    fi
    tags=$(git ls-remote --refs --tags origin 'refs/tags/android-v*' | cut -d/ -f3)
    while read -r previous; do
        [[ -n "$previous" ]] || continue
        previous_code=$(version_code "${previous#android-v}")
        (( code > previous_code )) || fail "Choose a newer version than $previous."
    done <<< "$tags"
    releases=$(github api --paginate "repos/$repository/releases" --jq '.[].tag_name')
    if grep -Fxq "$tag" <<< "$releases"; then
        fail "A release or draft for $tag already exists."
    fi
}

check_publishing() {
    command -v gh >/dev/null || fail "Install GitHub CLI before publishing."
    [[ -r ../scripts/.env ]] || fail "Copy scripts/.env.example to scripts/.env and set GH_TOKEN."
    release_token=$(sed -n 's/^GH_TOKEN=//p' ../scripts/.env)
    [[ "$release_token" =~ ^[A-Za-z0-9_-]+$ ]] || fail "Set one unquoted GH_TOKEN in scripts/.env."
    case "$(git remote get-url --push origin)" in
        git@github-personal:"$repository.git"|git@github.com:"$repository.git"|https://github.com/"$repository.git"|https://github.com/"$repository") ;;
        *) fail "Expected origin to point to $repository." ;;
    esac
    check_checkout
    access=$(github api "repos/$repository" --jq '.permissions.push')
    [[ "$access" == true ]] || fail "GitHub CLI needs write access to $repository."
    check_version
}

publish_release() {
    check_checkout
    check_version
    git tag -a "$tag" "$revision" -m "AccountPal Android $version"
    git -c push.followTags=false push origin "refs/tags/$tag:refs/tags/$tag"
    github release create "$tag" "$output/$apk" "$output/$apk.sha256" \
        --repo "$repository" --verify-tag --generate-notes --latest=false \
        --title "AccountPal Android $version"
}

publish=true
if [[ ${1:-} == --build-only ]]; then
    publish=false
    shift
fi
[[ $# == 1 ]] || fail "Usage: ./scripts/release-android.sh [--build-only] 1.4.0"
version=$1
code=$(version_code "$version")
(( code > 8 && code <= 2100000000 )) || fail "Version code must be greater than 8 and at most 2100000000."
tag="android-v$version"
apk="accountpal-$tag.apk"

check_build_tools
if [[ "$publish" == true ]]; then
    revision=$(git rev-parse HEAD)
    check_publishing
fi
build_android
package_android
if [[ "$publish" == true ]]; then
    publish_release
fi
