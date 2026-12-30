#!/bin/bash
set -euo pipefail

cd "$(dirname "$0")"
token_file="$PWD/.env"
cd ../server
unset GH_TOKEN GITHUB_TOKEN
repository=dhavalshah05/AccountPal
output="$PWD/build/packages"
web="$PWD/../kmp/webApp"

fail() {
    echo "$1" >&2
    exit 1
}

load_release_token() {
    [[ -r "$token_file" ]] || fail "Copy scripts/.env.example to scripts/.env and set GH_TOKEN."
    # Read the token as data. Never execute the contents of the file.
    release_token=$(sed -n 's/^GH_TOKEN=//p' "$token_file")
    [[ "$release_token" =~ ^[A-Za-z0-9_-]+$ ]] || fail "Set one unquoted GH_TOKEN in scripts/.env."
}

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
    if git show-ref --verify --quiet "refs/tags/$tag"; then
        fail "Local tag $tag already exists."
    fi
    remote_tag=$(git ls-remote --tags origin "refs/tags/$tag")
    [[ -z "$remote_tag" ]] || fail "Remote tag $tag already exists."

    releases=$(github api --paginate "repos/$repository/releases" --jq '.[].tag_name')
    if grep -Fxq "$tag" <<< "$releases"; then
        fail "A release or draft for $tag already exists."
    fi
}

check_publishing() {
    load_release_token
    case "$(git remote get-url --push origin)" in
        git@github-personal:"$repository.git"|git@github.com:"$repository.git"|https://github.com/"$repository.git"|https://github.com/"$repository") ;;
        *) fail "Expected origin to point to $repository." ;;
    esac
    check_checkout
    command -v gh >/dev/null || fail "Install GitHub CLI before publishing."
    access=$(github api "repos/$repository" --jq '.permissions.push')
    [[ "$access" == true ]] || fail "GitHub CLI needs write access to $repository."
    check_version
}

build_web() (
    cd "$web"
    npm ci
    npm test
    ../gradlew -p .. jsBrowserTest --rerun
)

build_server() {
    ./gradlew test --rerun bootJar -PwebDist="$web/dist" \
        -PserverRevision="$revision" -PwebRevision="$revision"
}

build_and_test() (
    if [[ -n ${JAVA_21_HOME:-} ]]; then
        export JAVA_HOME="$JAVA_21_HOME"
    elif [[ -x "/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/java" ]]; then
        export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
    fi
    docker info >/dev/null
    docker compose version
    build_web
    build_server
)

create_zip() {
    mkdir "$stage/deploy"
    cp build/release/accountpal.jar "$stage/deploy/"
    cp compose.yaml start-docker.sh .env.example "$stage/"
    printf '%s\n' "$tag" > "$stage/VERSION"

    # Include only the five public runtime files, even if a local .env exists.
    (
        cd "$stage"
        zip -q "$archive" compose.yaml start-docker.sh .env.example VERSION deploy/accountpal.jar
        shasum -a 256 "$archive" > "$archive.sha256"
    )
}

verify_zip() {
    unzip -q "$stage/$archive" -d "$stage/extracted"
    cmp build/release/accountpal.jar "$stage/extracted/deploy/accountpal.jar"
    (
        cd "$stage/extracted"
        test -x start-docker.sh
        sh -n start-docker.sh
        test "$(cat VERSION)" = "$tag"
        cp .env.example .env
        docker compose --env-file /dev/null config --quiet
    )
}

package_server() {
    mkdir -p "$output"
    stage=$(mktemp -d "$output/stage.XXXXXX")
    trap 'rm -rf "$stage"' EXIT
    create_zip
    verify_zip
    mv "$stage/$archive" "$stage/$archive.sha256" "$output/"
    (cd "$output" && shasum -a 256 -c "$archive.sha256")
    echo "Verified ZIP ready at $output/$archive"
}

publish_release() {
    check_checkout
    git tag -a "$tag" "$revision" -m "AccountPal Server $version"
    git -c push.followTags=false push origin "refs/tags/$tag:refs/tags/$tag"
    github release create "$tag" "$output/$archive" "$output/$archive.sha256" \
        --repo "$repository" --verify-tag --generate-notes \
        --title "AccountPal Server $version"
}

publish=true
if [[ ${1:-} == --build-only ]]; then
    publish=false
    shift
fi
[[ $# == 1 ]] || fail "Usage: ./scripts/release-server.sh [--build-only] 1.2.3"
version=$1
[[ "$version" =~ ^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]] || fail "Expected a version like 1.2.3."
tag="server-v$version"
archive="accountpal-$tag.zip"
revision=$(git rev-parse HEAD)

if [[ "$publish" == true ]]; then
    check_publishing
fi
build_and_test
package_server
if [[ "$publish" == true ]]; then
    publish_release
fi
