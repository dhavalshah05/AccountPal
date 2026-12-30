#!/bin/sh
set -eu

cd "$(dirname "$0")/.."
version=${1:?Provide a server version}
case "$version" in
    *[!a-z0-9.-]*) echo "Invalid version: $version" >&2; exit 1 ;;
esac
archive="accountpal-$version.zip"
output="$PWD/build/packages"
mkdir -p "$output"
stage=$(mktemp -d "$output/stage.XXXXXX")
trap 'rm -rf "$stage"' EXIT

mkdir "$stage/deploy"
cp build/release/accountpal.jar "$stage/deploy/"
cp compose.yaml start-docker.sh .env.example "$stage/"
printf '%s\n' "$version" > "$stage/VERSION"

# Only these five files belong in the public download.
(
    cd "$stage"
    zip -q "$archive" compose.yaml start-docker.sh .env.example VERSION deploy/accountpal.jar
    unzip -q "$archive" -d extracted
    shasum -a 256 "$archive" > "$archive.sha256"
    shasum -a 256 -c "$archive.sha256"
)

cmp build/release/accountpal.jar "$stage/extracted/deploy/accountpal.jar"
(
    cd "$stage/extracted"
    test -x start-docker.sh
    sh -n start-docker.sh
    test "$(cat VERSION)" = "$version"
    cp .env.example .env
    docker compose --env-file /dev/null config --quiet
)

mv "$stage/$archive" "$stage/$archive.sha256" "$output/"
echo "Verified server ZIP ready in $output/$archive"
