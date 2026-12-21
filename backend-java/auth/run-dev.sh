#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

ENV_FILE="../../.env"
if [ -f "$ENV_FILE" ]; then
  while IFS= read -r line; do
    case "$line" in
      R2_ENDPOINT=*|R2_BUCKET=*|R2_ACCESS_KEY_ID=*|R2_SECRET_ACCESS_KEY=*)
        export "${line%%=*}=${line#*=}"
        ;;
    esac
  done < "$ENV_FILE"
fi

exec ./mvnw spring-boot:run
