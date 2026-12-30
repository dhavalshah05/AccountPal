#!/bin/bash
set -euo pipefail

cd "$(dirname "$0")"
unset GH_TOKEN GITHUB_TOKEN DEPLOY_PASSWORD SSHPASS

fail() {
    echo "$1" >&2
    exit 1
}

setting() {
    sed -n "s/^$1=//p" .env
}

digest() {
    shasum -a 256 "$1" | awk '{print $1}'
}

usage="Usage: ./scripts/deploy-server.sh check | status | rollback | 1.2.3"
[[ $# == 1 ]] || fail "$usage"
action=$1
case "$action" in
    check|status|rollback) ;;
    *) [[ "$action" =~ ^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]] || fail "$usage" ;;
esac

[[ -f .env ]] || fail "Copy scripts/.env.example to scripts/.env and configure deployment."
[[ -O .env && ! -L .env && $(stat -f '%Lp' .env) =~ ^[46]00$ ]] ||
    fail "Use a private scripts/.env owned by you. Run chmod 600 scripts/.env."
host=$(setting DEPLOY_HOST)
port=$(setting DEPLOY_PORT)
user=$(setting DEPLOY_USER)
directory=$(setting DEPLOY_DIRECTORY)
keep=$(setting DEPLOY_KEEP_RELEASES)

# OpenSSH passes the remote command through a shell. Only send simple arguments.
[[ "$host" =~ ^[a-zA-Z0-9][a-zA-Z0-9.:-]*$ ]] || fail "Set DEPLOY_HOST to a hostname or IP."
[[ "$user" =~ ^[a-zA-Z_][a-zA-Z0-9_.-]*$ ]] || fail "Set DEPLOY_USER to an SSH user with shell and Docker access."
[[ "$port" =~ ^[1-9][0-9]{0,4}$ && "$port" -le 65535 ]] || fail "Invalid DEPLOY_PORT."
[[ "$directory" =~ ^(/[a-zA-Z0-9_.-]+)+$ && ! "$directory/" =~ /\.\.?/ ]] || fail "Use an absolute DEPLOY_DIRECTORY without spaces or traversal."
[[ "$keep" =~ ^[1-9][0-9]*$ && "$keep" != 1 ]] || fail "DEPLOY_KEEP_RELEASES must be at least 2."

[[ $(grep -c '^DEPLOY_PASSWORD=' .env) == 1 ]] && grep -q '^DEPLOY_PASSWORD=.' .env ||
    fail "Set one non-empty DEPLOY_PASSWORD in scripts/.env."
command -v sshpass >/dev/null || fail "Install sshpass on your Mac before deploying."

options=(-F /dev/null -T -p "$port" -l "$user" -o ConnectTimeout=10
         -o PreferredAuthentications=password -o NumberOfPasswordPrompts=1
         -o StrictHostKeyChecking=yes -o ForwardAgent=no)

startup=$(digest ../server/start-docker.sh)
compose=$(digest ../server/compose.yaml)
# Keep the password off the command line and reserve stdin for the remote script.
exec 3< <(setting DEPLOY_PASSWORD)
exec sshpass -d 3 ssh "${options[@]}" "$host" bash -s -- "$action" "$directory" "$keep" "$startup" "$compose" <<'REMOTE'
set -euo pipefail
export LC_ALL=C COMPOSE_PROJECT_NAME=accountpal COMPOSE_FILE=compose.yaml
unset UNZIP UNZIPOPT ZIPINFO ZIPINFOOPT
action=$1
cd -P "$2"
root=$PWD
keep=$3
startup_hash=$4
compose_hash=$5
jar=deploy/accountpal.jar
version_pattern='^v[0-9]+\.[0-9]+\.[0-9]+$'
compose=(docker compose --env-file /dev/null -p accountpal)

fail() {
    echo "Deployment error: $*" >&2
    exit 1
}

log() {
    echo "$*"
    printf '%s %s\n' "$(date -u +%FT%TZ)" "$*" >> deployment.log
}

read_settings() {
    local key
    [[ -f .env && -r .env ]] || fail "Missing readable $PWD/.env"
    for key in DB_URL DB_USERNAME DB_PASSWORD GOOGLE_CLIENT_ID GOOGLE_CLIENT_SECRET; do
        grep -q "^ACCOUNTPAL_$key=[^[:space:]]" .env || fail "Missing ACCOUNTPAL_$key in server .env"
    done
    port=$(sed -n 's/^ACCOUNTPAL_PORT=//p' .env | tr -d '\r')
    port=${port:-8080}
    [[ $port =~ ^[0-9]{1,5}$ ]] && (( 10#$port >= 1 && 10#$port <= 65535 )) || fail "Invalid ACCOUNTPAL_PORT"
    export ACCOUNTPAL_PORT="$port"
    base_url="http://127.0.0.1:$port"
}

release_link() {
    local name=$1 target version
    if [[ ! -L $name ]]; then
        [[ ! -e $name ]] || fail "$name must be a release link"
        return
    fi
    target=$(readlink "$name") || fail "Cannot read $name"
    version=${target#releases/}
    [[ $target == "releases/$version" && ( $version == legacy || $version =~ $version_pattern ) ]] ||
        fail "Unexpected $name link"
    [[ -d $target && ! -L $target ]] || fail "Missing or invalid $name directory"
    echo "$version"
}

mounted_jar() {
    local container source
    container=$(docker ps -aq --filter label=com.docker.compose.project=accountpal \
        --filter label=com.docker.compose.service=accountpal) || return 1
    [[ -n $container ]] || return 0
    [[ $container != *$'\n'* ]] || fail "Found multiple AccountPal containers"
    source=$(docker inspect --format '{{range .Mounts}}{{if eq .Destination "/app/accountpal.jar"}}{{.Source}}{{end}}{{end}}' "$container") || return 1
    [[ -n $source ]] || fail "Unrecognized AccountPal container. Check its JAR mount."
    echo "$source"
}

healthy() {
    local page asset result
    local request=(curl --disable --silent --noproxy '*' --max-time 3)
    page=$("${request[@]}" --write-out '%{http_code}' "$base_url/") || return 1
    [[ $page == *200 && $page =~ src=\"(/assets/index-[A-Za-z0-9_-]+\.js)\" ]] || return 1
    asset=${BASH_REMATCH[1]}
    result=$("${request[@]}" -o /dev/null -w '%{http_code} %{size_download}' "$base_url$asset") || return 1
    [[ $result =~ ^200\ [1-9][0-9]*$ ]] || return 1
    result=$("${request[@]}" -o /dev/null -w '%{http_code}' "$base_url/api/mobile/profile") || return 1
    [[ $result == 401 ]]
}

status() {
    local state=unhealthy
    healthy && state=healthy
    echo "current: ${current:-none}"
    echo "previous: ${previous:-none}"
    echo "Mounted JAR: ${mounted:-none}"
    echo "Health on port $port: $state"
}

preflight() {
    local tool version available expected="$PWD/$jar"
    [[ -w . ]] || fail "Deployment directory must be writable"
    for tool in curl unzip sha256sum flock timeout docker; do
        command -v "$tool" >/dev/null || fail "Install $tool on the server"
    done
    if [[ $action != rollback ]]; then
        available=$(df -Pk . | awk 'END {print $4}')
        (( available >= 262144 )) || fail "Need at least 256 MiB free"
    fi
    docker info --format '{{.ServerVersion}}' >/dev/null
    version=$(docker compose version --short)
    [[ $version =~ ^v?([0-9]+)\.([0-9]+) ]] || fail "Unknown Docker Compose version"
    (( BASH_REMATCH[1] > 2 || (BASH_REMATCH[1] == 2 && BASH_REMATCH[2] >= 30) )) ||
        fail "Docker Compose 2.30+ required"
    if [[ -n $current ]]; then
        expected="$PWD/releases/$current/$jar"
        validate_release "$current"
    fi
    [[ -z $mounted || $mounted == "$expected" ]] || fail "Existing container uses an unexpected JAR. Review migration first."
    if [[ -n $mounted && -z $current ]]; then
        healthy || fail "Existing service must be healthy before migration"
        echo "Found existing checkout. First deployment will preserve its JAR for rollback."
    fi
}

download() {
    curl --disable --fail --silent --show-error --location --proto '=https' \
        --max-time 180 --max-filesize "$3" --output "$2" "$1"
}

fetch_zip() {
    local tag="server-$1" archive="accountpal-server-$1.zip"
    local url="https://github.com/dhavalshah05/AccountPal/releases/download/$tag/$archive"
    download "$url.sha256" "$work/checksum" 1024
    download "$url" "$work/$archive" 134217728
    (cd "$work" && sha256sum "$archive" > actual)
    cmp -s "$work/checksum" "$work/actual" || fail "ZIP checksum mismatch"
}

unpack() {
    local archive="$work/accountpal-server-$1.zip" folder="$work/$1" file summary
    local files=(.env.example VERSION compose.yaml "$jar" start-docker.sh)
    unzip -Z1 "$archive" | sort > "$work/contents"
    printf '%s\n' "${files[@]}" | cmp -s - "$work/contents" || fail "Unexpected ZIP contents"
    summary=$(unzip -Z -t "$archive")
    [[ $summary =~ ^5\ files,\ ([0-9]+)\ bytes\ uncompressed ]] || fail "Invalid ZIP summary"
    (( BASH_REMATCH[1] <= 134217728 )) || fail "ZIP too large"

    # Stream approved entries to regular files, ignoring ZIP paths and symlinks.
    mkdir -p "$folder/deploy"
    for file in "${files[@]}"; do
        unzip -p "$archive" "$file" > "$folder/$file"
    done
}

release_hashes() {
    sha256sum start-docker.sh compose.yaml "$jar"
}

record_release() (
    cd "$work/$1"
    [[ $(<VERSION) == "server-$1" ]] || fail "Wrong release version"
    unzip -tq "$jar" >/dev/null || fail "Invalid server JAR"
    printf '%s  start-docker.sh\n%s  compose.yaml\n' "$startup_hash" "$compose_hash" |
        sha256sum --check - || fail "Review startup files. They differ from the Mac checkout."
    chmod 755 start-docker.sh
    chmod 644 "$jar"
    release_hashes > .verified
    ln -s ../../.env .env
    mv -T "$PWD" "$root/releases/$1"
)

validate_release() (
    cd "releases/$1"
    [[ -L .env && .env -ef ../../.env ]] || fail "Wrong release .env link"
    [[ $(<VERSION) == "server-$1" ]] || fail "Version mismatch"
    release_hashes | cmp -s - .verified || fail "Release files changed"
    "${compose[@]}" config --quiet
)

prepare_release() {
    local folder="releases/$1"
    [[ ! -L $folder ]] || fail "Unexpected release symlink"
    if [[ -e $folder ]]; then
        [[ -f $folder/.verified ]] || fail "Unmanaged folder: $folder"
        return
    fi
    fetch_zip "$1"
    unpack "$1"
    record_release "$1"
}

backup_legacy() {
    local folder="$work/legacy"
    [[ ! -e releases/legacy && ! -L releases/legacy ]] || fail "Review existing legacy backup"
    mkdir -p "$folder/deploy"
    cp "$jar" "$folder/$jar"
    cp start-docker.sh "$folder/"
    # Older Compose files inferred the project name from the checkout directory.
    if [[ $(head -n 1 compose.yaml) == services:* ]]; then
        echo 'name: accountpal' > "$folder/compose.yaml"
    fi
    cat compose.yaml >> "$folder/compose.yaml"
    echo server-legacy > "$folder/VERSION"
    record_release legacy
    validate_release legacy
    current=legacy
}

start() {
    local version=$1 source deadline
    echo "Starting $version"
    timeout 180 "releases/$version/start-docker.sh" || return 1
    source=$(mounted_jar) || return 1
    [[ $source == "$PWD/releases/$version/$jar" ]] || return 1
    deadline=$((SECONDS + 120))
    while (( SECONDS < deadline )); do
        healthy && return 0
        sleep 2
    done
    echo "Health checks failed on port $port" >&2
    return 1
}

set_link() {
    ln -s "releases/$2" "$work/$1" && mv -Tf "$work/$1" "$1"
}

recover() {
    local source
    if [[ -n $current && $current != "$candidate" ]]; then
        start "$current" || fail "Failed $candidate and could not restore $current"
        set_link current "$current"
        log "Failed $candidate, restored $current"
    elif [[ -z $current ]]; then
        source=$(mounted_jar)
        if [[ $source == "$PWD/releases/$candidate/$jar" ]]; then
            (cd "releases/$candidate" && "${compose[@]}" rm --stop --force accountpal)
        fi
    fi
    fail "Could not activate $candidate"
}

activate() {
    log "Starting deployment of $candidate"
    start "$candidate" || recover
    touch "releases/$candidate/.successful" || recover
    if [[ -n $current && $current != "$candidate" ]]; then
        set_link previous "$current" || recover
        previous=$current
    fi
    set_link current "$candidate" || recover
    current=$candidate
    log "Running $current on port $port"
}

prune() {
    local folder version marker
    local remaining=$keep
    local older=()
    [[ $current != legacy ]] && remaining=$((remaining - 1))
    [[ -n $previous && $previous != legacy ]] && remaining=$((remaining - 1))

    for folder in releases/v*; do
        version=${folder#releases/}
        [[ $version =~ $version_pattern && ! -L $folder && -f $folder/.verified ]] || continue
        [[ $version != "$current" && $version != "$previous" ]] || continue
        if [[ -f $folder/.successful ]]; then
            older+=("$folder/.successful")
        else
            rm -rf -- "$folder"
        fi
    done
    (( ${#older[@]} > 0 )) || return 0
    ls -1t -- "${older[@]}" > "$work/by-time"
    while read -r marker; do
        folder=${marker%/.successful}
        [[ ${folder#releases/} =~ $version_pattern && ! -L $folder ]] || fail "Invalid cleanup path"
        if (( remaining > 0 )); then
            remaining=$((remaining - 1))
        else
            rm -rf -- "$folder"
        fi
    done < "$work/by-time"
}

select_rollback() {
    [[ -n $current && -n $previous && $previous != "$current" ]] || fail "No previous release for rollback"
    candidate=$previous
}

select_version() {
    candidate="v$action"
    prepare_release "$candidate"
}

deploy() {
    preflight
    mkdir -p releases
    work=$(mktemp -d releases/.deploy.XXXXXXXX)
    trap 'rm -rf -- "$work"' EXIT
    case "$action" in
        rollback) select_rollback ;;
        *) select_version ;;
    esac
    validate_release "$candidate"
    if [[ -n $mounted && -z $current ]]; then
        backup_legacy
    fi
    activate
    prune
}

check() {
    preflight
    echo "Server prerequisites OK. Port $port. Mounted JAR: ${mounted:-none}"
}

main() {
    if [[ $action != check && $action != status ]]; then
        exec 9<.
        flock -n 9 || fail "Cannot lock the deployment directory. Check for another deployment."
    fi
    [[ ! -L releases && ( ! -e releases || -d releases ) ]] || fail "Invalid releases directory"
    read_settings
    current=$(release_link current)
    previous=$(release_link previous)
    mounted=$(mounted_jar)
    case "$action" in
        check) check ;;
        status) status ;;
        *) deploy ;;
    esac
}

main </dev/null
REMOTE
