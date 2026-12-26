#!/usr/bin/env bash
set -euo pipefail

VERSION="9.8.0"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WORK_DIR="$SCRIPT_DIR/.work"
AGENT_DIR="$SCRIPT_DIR/agent"
ARCHIVE="apache-skywalking-java-agent-$VERSION.tgz"
BASE_URL="https://downloads.apache.org/skywalking/java-agent/$VERSION"

if [[ -f "$AGENT_DIR/skywalking-agent.jar" && -f "$AGENT_DIR/VERSION" ]] \
    && [[ "$(< "$AGENT_DIR/VERSION")" == "$VERSION" ]] \
    && [[ -f "$AGENT_DIR/plugins/apm-spring-cloud-gateway-4.x-plugin-$VERSION.jar" ]] \
    && [[ -f "$AGENT_DIR/plugins/apm-spring-webflux-6.x-plugin-$VERSION.jar" ]]; then
    printf 'SkyWalking Java agent %s is ready: %s\n' "$VERSION" "$AGENT_DIR/skywalking-agent.jar"
    exit 0
fi

rm -rf "$WORK_DIR"
mkdir -p "$WORK_DIR"
curl -fL --retry 3 --retry-delay 2 "$BASE_URL/$ARCHIVE" -o "$WORK_DIR/$ARCHIVE"
curl -fL --retry 3 --retry-delay 2 "$BASE_URL/$ARCHIVE.sha512" -o "$WORK_DIR/$ARCHIVE.sha512"

expected=$(awk '{print $1}' "$WORK_DIR/$ARCHIVE.sha512")
actual=$(sha512sum "$WORK_DIR/$ARCHIVE" | awk '{print $1}')
if [[ "$actual" != "$expected" ]]; then
    printf 'SHA-512 verification failed for %s\n' "$ARCHIVE" >&2
    exit 1
fi

tar -xzf "$WORK_DIR/$ARCHIVE" -C "$WORK_DIR"
AGENT_HOME=""
for candidate in "$WORK_DIR"/*/skywalking-agent.jar; do
    if [[ -f "$candidate" ]]; then
        AGENT_HOME="$(dirname "$candidate")"
        break
    fi
done
if [[ -z "$AGENT_HOME" ]]; then
    printf 'skywalking-agent.jar was not found in %s\n' "$ARCHIVE" >&2
    exit 1
fi

rm -rf "$AGENT_DIR"
mkdir -p "$AGENT_DIR"
cp -R "$AGENT_HOME"/. "$AGENT_DIR"/
cp "$AGENT_DIR/optional-plugins/apm-spring-cloud-gateway-4.x-plugin-$VERSION.jar" "$AGENT_DIR/plugins/"
cp "$AGENT_DIR/optional-plugins/apm-spring-webflux-6.x-plugin-$VERSION.jar" "$AGENT_DIR/plugins/"
printf '%s\n' "$VERSION" > "$AGENT_DIR/VERSION"
rm -rf "$WORK_DIR"
printf 'SkyWalking Java agent %s is ready: %s\n' "$VERSION" "$AGENT_DIR/skywalking-agent.jar"
