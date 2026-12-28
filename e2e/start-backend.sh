#!/usr/bin/env bash
# Starts an empty database, a mail catcher and the real backend for the tests. Playwright runs this.
set -euo pipefail
cd "$(dirname "$0")"

docker compose down --volumes --remove-orphans >/dev/null 2>&1 || true
docker compose up --detach --wait
rm -rf .work/data
mkdir -p .work

(cd ../backend && ./mvnw -q -DskipTests package)
cp "$(ls -t ../backend/target/*.jar | head -1)" .work/backend.jar

# APP_ENV=e2e keeps backend/.env.dev and .env.prod out, so no real database or mail server is ever used.
export APP_ENV=e2e
export SERVER_PORT=18080
export DB_URL=jdbc:postgresql://127.0.0.1:15432/kubatastay DB_USERNAME=kubatastay DB_PASSWORD=kubatastay
export MAIL_HOST=127.0.0.1 MAIL_PORT=11025 MAIL_USERNAME= MAIL_PASSWORD=
export MAIL_FROM="Kubata Stay <reservas@kubatastay.test>"
export FRONTEND_URL=http://localhost:15173
export MESSAGE_EMAIL_DELAY=1s
export PHOTO_DIR=.work/data/photos DOCUMENT_DIR=.work/data/documents
export JWT_SECRET=e2e-only-secret-0123456789-abcdefghij SETTINGS_SECRET=e2e-only-settings-secret JWT_TTL=1d
# The admin of support/env.ts
export ADMIN_EMAIL=admin@kubata.test ADMIN_PHONE=+244911000000 ADMIN_PASSWORD=e2e-admin-password

# The tests read the SMS codes from this log.
exec java ${E2E_JAVA_OPTS:-} -jar .work/backend.jar > .work/backend.log 2>&1
