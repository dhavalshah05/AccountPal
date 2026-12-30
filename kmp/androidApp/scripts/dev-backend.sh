#!/bin/sh
set -eu

case "${INBOX_MODE:-off}" in
    off) imports_enabled=false ;;
    live) imports_enabled=true ;;
    *) echo "INBOX_MODE must be off or live. Fixture extraction is available only in server tests." >&2; exit 1 ;;
esac

cd "$(dirname "$0")/../../.."
server="$PWD/server"
env_file="$server/.env"

if [ ! -r "$env_file" ]; then
    echo "Missing development configuration at $env_file" >&2
    exit 1
fi

if [ -n "${JAVA_21_HOME:-}" ]; then
    export JAVA_HOME="$JAVA_21_HOME"
elif [ -x "/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/java" ]; then
    export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
fi
if [ -n "${JAVA_HOME:-}" ]; then
    export PATH="$JAVA_HOME/bin:$PATH"
fi

"$server/gradlew" -p "$server" bootJar
exec java -jar "$server/build/libs/accountpal.jar" \
    "--spring.config.additional-location=file:$env_file[.properties]" \
    --server.address=127.0.0.1 --server.port=8080 --server.ssl.enabled=false \
    "--accountpal.sms.enabled=$imports_enabled"
