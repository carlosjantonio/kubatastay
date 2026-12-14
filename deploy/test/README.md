# Test server

Runs the whole app on one Linux machine with Docker: Caddy serves the web app and passes `/api` to the backend, PostgreSQL keeps the data, and Mailpit catches every email (nothing reaches real inboxes). Only ports 80 and 443 are open to the outside.

| Address | What |
| --- | --- |
| `PUBLIC_URL/` | Web app |
| `PUBLIC_URL/api/...` | API |
| `PUBLIC_URL/mail/` | Mailpit inbox (user `MAIL_UI_USER`, password `MAIL_UI_PASSWORD`) |

## Server requirements

- Linux with Docker Engine and the Compose plugin, git, 2 GB RAM or more (the first build compiles the backend and the frontend on the server).
- Ports 80 and 443 open. For HTTPS, a domain whose DNS points at the server.

## First deploy

```bash
git clone https://github.com/carlosjantonio/kubatastay.git
cd kubatastay/deploy/test
cp .env.example .env
nano .env        # fill in every empty value; see the comments
./deploy.sh
```

With `SITE_ADDRESS` set to a domain, Caddy gets a Let's Encrypt certificate on its own. Without one, use `SITE_ADDRESS=:80` and `PUBLIC_URL=http://<server IP>`.

The admin from `ADMIN_EMAIL` / `ADMIN_PHONE` / `ADMIN_PASSWORD` is created on the first start.

## Update

```bash
cd kubatastay/deploy/test && ./deploy.sh
```

It pulls `main`, rebuilds the images, restarts what changed and waits until the API is healthy. Flyway runs new migrations on start.

## Useful commands

Run from `deploy/test`:

```bash
docker compose ps                                  # status
docker compose logs -f backend                     # API log
docker compose logs backend | grep "SMS not sent"  # phone codes (no SMS provider yet)
docker compose exec postgres psql -U kubatastay    # database shell
docker compose down                                # stop (data stays)
```

Backup and restore of the database:

```bash
docker compose exec -T postgres pg_dump -U kubatastay -Fc kubatastay > kubatastay-$(date +%F).dump
docker compose exec -T postgres pg_restore -U kubatastay -d kubatastay --clean < kubatastay-2026-12-14.dump
```

Data lives in Docker volumes: `pgdata` (database), `photos`, `documents` (owners' ID documents, never served publicly) and `caddy_data` (certificates). `docker compose down -v` deletes all of it.
