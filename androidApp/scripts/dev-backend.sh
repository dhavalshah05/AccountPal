#!/bin/sh
set -eu

cd "$(dirname "$0")/../../.."
server="$PWD/accountPal-server"
env_file="$PWD/accountpal/.env"
tls="$server/build/android-trial"
resources="$PWD/accountPal-kmp/androidApp/src/debug/res/raw"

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

"$server/scripts/react-native-trial" cert
mkdir -p "$resources"
if ! cmp -s "$tls/localhost.pem" "$resources/accountpal_local.pem"; then
    cp "$tls/localhost.pem" "$resources/accountpal_local.pem"
    echo 'The local certificate changed. Rebuild the debug APK before testing.'
fi

case "${INBOX_MODE:-off}" in
    off) set -- --accountpal.sms.enabled=false ;;
    fixture) set -- --accountpal.sms.enabled=true --spring.profiles.include=inbox-fixture ;;
    live) set -- --accountpal.sms.enabled=true ;;
    *) echo "INBOX_MODE must be off, fixture or live" >&2; exit 1 ;;
esac

"$server/gradlew" -p "$server" bootJar
export SERVER_SSL_KEY_STORE_PASSWORD
SERVER_SSL_KEY_STORE_PASSWORD=$(cat "$tls/tls-password")
exec java -jar "$server/build/libs/accountpal.jar" \
    "--spring.config.additional-location=file:$env_file[.properties]" \
    --server.address=127.0.0.1 --server.port=8443 --server.ssl.enabled=true \
    "--server.ssl.key-store=file:$tls/localhost.p12" --server.ssl.key-store-type=PKCS12 \
    "$@"
