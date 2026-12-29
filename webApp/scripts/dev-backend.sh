#!/bin/sh
set -eu

cd "$(dirname "$0")/../../.."
jar=accountPal-server/build/libs/accountpal.jar
env_file=accountpal/.env

if [ ! -r "$env_file" ]; then
    echo "Expected the development $env_file under $PWD" >&2
    exit 1
fi

if [ -n "${JAVA_21_HOME:-}" ]; then
    export JAVA_HOME="$JAVA_21_HOME"
elif [ -x "/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/java" ]; then
    export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
fi

./accountPal-server/gradlew -p accountPal-server bootJar

exec "${JAVA_HOME:+$JAVA_HOME/bin/}java" -jar "$jar" \
    "--spring.config.additional-location=file:./$env_file[.properties]" \
    --server.address=127.0.0.1 --server.port=18082 \
    --accountpal.sms.enabled=false
