#!/usr/bin/env bash
set -euo pipefail

BACKEND="${SEARCH_BACKEND:-elasticsearch}"
JAR_PATH="${1:-catalog-service/target/catalog-service-0.0.1-SNAPSHOT.jar}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -W 2>/dev/null || pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd -W 2>/dev/null || pwd)"
cd "$PROJECT_ROOT"

case "$BACKEND" in
    mysql)
        docker compose --profile search stop elasticsearch
        ;;
    elasticsearch)
        docker compose --profile search up -d --wait elasticsearch
        ;;
    *)
        printf 'SEARCH_BACKEND must be mysql or elasticsearch.\n' >&2
        exit 1
        ;;
esac

if [[ ! -f "$JAR_PATH" ]]; then
    printf 'Application JAR was not found: %s\n' "$JAR_PATH" >&2
    exit 1
fi
if [[ -n "${JAVA_HOME:-}" ]]; then
    JAVA_BIN="$JAVA_HOME/bin/java"
else
    JAVA_BIN="java"
fi

export SEARCH_BACKEND="$BACKEND"
exec "$JAVA_BIN" -jar "$JAR_PATH"
