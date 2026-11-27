#!/usr/bin/env bash
# Starts the Retail Management app (needs JDK 17+, Maven and a running MySQL with db/schema.sql loaded).
set -euo pipefail
cd "$(dirname "$0")"
[ -f .env ] || { echo ".env not found. Copy .env.example to .env and edit it first."; exit 1; }
exec mvn spring-boot:run
