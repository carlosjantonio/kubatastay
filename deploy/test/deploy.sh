#!/usr/bin/env bash
# Updates the test server to the latest main and restarts what changed. Run on the server from anywhere.
set -euo pipefail
cd "$(dirname "$0")"

if [[ ! -f .env ]]; then
	echo "Missing deploy/test/.env: copy .env.example to .env and fill it in." >&2
	exit 1
fi

git -C ../.. pull --ff-only
docker compose build --pull
docker compose up -d --remove-orphans

echo "Waiting for the API..."
for _ in $(seq 1 60); do
	if [[ "$(docker inspect -f '{{.State.Health.Status}}' "$(docker compose ps -q backend)")" == healthy ]]; then
		docker image prune -f >/dev/null
		docker compose ps
		echo "Deployed $(git -C ../.. rev-parse --short HEAD)."
		exit 0
	fi
	sleep 5
done

echo "The API did not become healthy. Last log lines:" >&2
docker compose logs --tail 80 backend >&2
exit 1
