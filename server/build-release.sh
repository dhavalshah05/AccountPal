#!/bin/sh
set -eu

cd "$(dirname "$0")"
if [ -n "${JAVA_21_HOME:-}" ]; then
    export JAVA_HOME="$JAVA_21_HOME"
elif [ -x "/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/java" ]; then
    export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
fi

if [ "$#" -gt 1 ]; then
    echo "Usage: ./build-release.sh [server-v1.2.3]" >&2
    exit 1
fi

web=$(cd "${ACCOUNTPAL_WEB_DIR:-../kmp/webApp}" && pwd)

(
    cd "$web"
    npm ci
    npm test
    ../gradlew -p .. jsBrowserTest
)

./gradlew test bootJar -PwebDist="$web/dist" \
    -PserverRevision="$(git rev-parse HEAD)" \
    -PwebRevision="$(git -C "$web" rev-parse HEAD)"

if [ "$#" -eq 1 ]; then
    exec ./scripts/package-release.sh "$1"
fi

mkdir -p deploy
temporary=$(mktemp deploy/accountpal.jar.XXXXXX)
trap 'rm -f "$temporary"' EXIT
cp build/release/accountpal.jar "$temporary"
chmod 644 "$temporary"
mv -f "$temporary" deploy/accountpal.jar
echo "Verified release ready in deploy/accountpal.jar"
