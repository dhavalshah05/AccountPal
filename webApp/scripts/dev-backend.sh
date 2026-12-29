#!/bin/sh
set -eu

cd "$(dirname "$0")/../../.."
jar=accountpal-learning/deploy/accountpal.jar
env_file=accountpal/.env

if [ ! -f "$jar" ] || [ ! -r "$env_file" ]; then
    echo "Expected $jar and the development $env_file under $PWD" >&2
    exit 1
fi

java=java
if [ -n "${JAVA_21_HOME:-}" ]; then
    java="$JAVA_21_HOME/bin/java"
elif [ -x "/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/java" ]; then
    java="/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/java"
fi

exec "$java" -jar "$jar" \
    "--spring.config.additional-location=file:./$env_file[.properties]" \
    --server.address=127.0.0.1 --server.port=18082 \
    --vaadin.launch-browser=false --accountpal.sms.enabled=false
