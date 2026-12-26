#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 2 ]]; then
    printf 'Usage: %s <service-name> <application-jar>\n' "$0" >&2
    exit 1
fi

SERVICE_NAME="$1"
JAR_PATH="$2"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -W 2>/dev/null || pwd)"
AGENT_JAR="$SCRIPT_DIR/agent/skywalking-agent.jar"

if [[ ! -f "$AGENT_JAR" ]]; then
    printf 'Run deploy/skywalking/prepare-agent.sh first.\n' >&2
    exit 1
fi
if [[ ! -f "$JAR_PATH" ]]; then
    printf 'Application JAR was not found: %s\n' "$JAR_PATH" >&2
    exit 1
fi

export SW_AGENT_NAME="${SW_AGENT_NAME:-$SERVICE_NAME}"
export SW_AGENT_COLLECTOR_BACKEND_SERVICES="${SW_AGENT_COLLECTOR_BACKEND_SERVICES:-127.0.0.1:11800}"
export SW_LOGGING_OUTPUT="${SW_LOGGING_OUTPUT:-CONSOLE}"

if [[ -n "${JAVA_HOME:-}" ]]; then
    JAVA_BIN="$JAVA_HOME/bin/java"
else
    JAVA_BIN="java"
fi

exec "$JAVA_BIN" -javaagent:"$AGENT_JAR" -jar "$JAR_PATH"
