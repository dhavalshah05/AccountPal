#!/bin/sh
set -eu

cd "$(dirname "$0")/.."
project=$PWD
testdir=$(mktemp -d)
trap 'rm -rf "$testdir"' EXIT
cd "$testdir"

# Keep the tests offline and use only synthetic credentials.
cp "$project/deploy.sh" .
mkdir scripts
cp "$project/scripts/accountpal-known-hosts" scripts/
export PATH="$testdir:$PATH"
cat > sshpass <<'STUB'
#!/bin/sh
set -eu
[ "$1" = -d ] && [ "$2" = 3 ]
IFS= read -r password <&3
[ "$password" = 'fake password $! # sample' ]
for last do :; done
echo "$last"
STUB
chmod +x sshpass

expect_failure() {
    if "$@" >/dev/null 2>&1; then
        echo "Expected failure for $*" >&2
        exit 1
    fi
}

expect_failure ./deploy.sh check
printf '%s\n' accountpal-deploy 'fake password $! # sample' > .deploy-credentials
chmod 644 .deploy-credentials
expect_failure ./deploy.sh check
chmod 600 .deploy-credentials
[ "$(./deploy.sh check)" = check ]
[ "$(./deploy.sh)" = deploy ]
expect_failure ./deploy.sh shell
expect_failure env SSH_ORIGINAL_COMMAND=shell python3 -I "$project/scripts/deployment/accountpal-ssh.py"
echo "Deployment client checks passed."

# Simulate the container's production checkout without touching Git, Docker or the network.
cat > git <<'STUB'
#!/bin/sh
case "$1" in
    branch) echo releases/production ;;
    status) exit 0 ;;
    rev-parse)
        if [ "$2" = HEAD ]; then echo previous; else echo "$NEXT"; fi ;;
    fetch) exit 0 ;;
    diff) test "$NEXT" != changed-startup ;;
    merge) echo "$4" > revision ;;
    switch) echo "$3" > revision ;;
    *) exit 1 ;;
esac
STUB
cat > curl <<'STUB'
#!/bin/sh
if [ "$(cat revision)" = broken ]; then exit 1; fi
for last do :; done
case "$last" in
    */profile) echo 401 ;;
    *) echo /assets/index-tested.js ;;
esac
STUB
printf '#!/bin/sh\necho restart >> restarts\n' > start-docker.sh
printf '#!/bin/sh\nexit 0\n' > sleep
chmod +x git curl start-docker.sh sleep
release="$project/scripts/deployment/accountpal-release"
echo previous > revision
NEXT=previous "$release" | grep -q 'OK already running'
test ! -e restarts
expect_failure env NEXT=changed-startup "$release"
test ! -e restarts
NEXT=updated "$release" | grep -q 'OK deployed updated'
test "$(cat revision)" = updated
expect_failure env NEXT=broken "$release"
test "$(cat revision)" = previous
test "$(grep -c restart restarts)" = 3
echo "Deployment and rollback checks passed."
