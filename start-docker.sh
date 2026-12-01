#!/bin/sh
set -eu

cd "$(dirname "$0")"

is_valid_port() {
    case "$1" in
        *[!0-9]*) return 1 ;;
    esac
    [ "${#1}" -le 5 ] && [ "$1" -ge 1 ] && [ "$1" -le 65535 ]
}

if [ ! -f .env ]; then
    printf '%s\n' 'Create .env from .env.example and fill in your Supabase settings.' >&2
    exit 1
fi

# Read only the port so Compose can load the database credentials as literal values.
ACCOUNTPAL_PORT=$(awk '
    /^ACCOUNTPAL_PORT=/ {
        sub(/^ACCOUNTPAL_PORT=/, "")
        sub(/\r$/, "")
        port = $0
    }
    END { print port }
' .env)
ACCOUNTPAL_PORT=${ACCOUNTPAL_PORT:-8080}

if ! is_valid_port "$ACCOUNTPAL_PORT"; then
    printf '%s\n' 'ACCOUNTPAL_PORT must be a port number from 1 to 65535.' >&2
    exit 1
fi
export ACCOUNTPAL_PORT

case "${1:-}" in
    "")
        exec docker compose --env-file /dev/null up -d --build
        ;;
    --engine-only)
        docker build -t accountpal .
        exec docker run -d --name accountpal --restart unless-stopped --env-file .env \
            -p "127.0.0.1:$ACCOUNTPAL_PORT:8080" accountpal
        ;;
    *)
        printf '%s\n' 'Usage: ./start-docker.sh [--engine-only]' >&2
        exit 1
        ;;
esac
