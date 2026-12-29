#!/bin/sh
set -eu
cd "$(dirname "$0")"

case "${1:-deploy}" in
    deploy|check) action=${1:-deploy} ;;
    *) echo "Usage: ./deploy.sh [check]" >&2; exit 1 ;;
esac

file=.deploy-credentials
if [ ! -f "$file" ] || [ -L "$file" ] || [ -z "$(find "$file" -user "$(id -un)" -perm 600 -print)" ]; then
    echo "Expected a private .deploy-credentials file owned by you with mode 600." >&2
    exit 1
fi

# Read the username here. Only sshpass reads the password on the second line.
exec 3<"$file"
IFS= read -r user <&3
if [ "$user" != accountpal-deploy ]; then
    echo "Unexpected deployment username." >&2
    exit 1
fi
exec sshpass -d 3 ssh -4 -F /dev/null -nT \
    -o UserKnownHostsFile=scripts/accountpal-known-hosts \
    -o StrictHostKeyChecking=yes -o PreferredAuthentications=password \
    -o NumberOfPasswordPrompts=1 -o ConnectTimeout=10 \
    "$user@accountpal.tail5a5ebd.ts.net" "$action"
