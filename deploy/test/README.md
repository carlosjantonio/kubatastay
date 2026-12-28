# Test server

Runs the app on one Linux machine with Docker, using the PostgreSQL 18 already installed there: Caddy serves the web app and passes `/api` to the backend, and Mailpit catches every email (nothing reaches real inboxes).

The containers use the host's network, so the backend reaches PostgreSQL on `localhost` and its configuration stays as it is. Only Caddy listens publicly (ports 80 and 443); the API (8080) and Mailpit (1025, 8025) listen on 127.0.0.1 only.

| Address | What |
| --- | --- |
| `PUBLIC_URL/` | Web app |
| `PUBLIC_URL/api/...` | API |
| `PUBLIC_URL/mail/` | Mailpit inbox (user `MAIL_UI_USER`, password `MAIL_UI_PASSWORD`) |

## Server requirements

- Linux with Docker Engine and the Compose plugin, git, 2 GB RAM or more (the first build compiles the backend and the frontend on the server).
- PostgreSQL 18 running on the server and accepting password logins on 127.0.0.1 (the default on Debian and Ubuntu).
- Ports 80 and 443 open and free. If nginx or Apache already uses them, set `SITE_ADDRESS=:8081` (any free port) and proxy to it from that server.
- For HTTPS, a domain whose DNS points at the server.

## Database

Once, as the `postgres` superuser. The migrations need the `btree_gist` and `unaccent` extensions, which come with PostgreSQL's contrib modules (included in the `postgresql-18` package on Debian and Ubuntu):

```bash
sudo -u postgres psql <<'SQL'
CREATE ROLE kubatastay LOGIN PASSWORD 'the DB_PASSWORD from .env';
CREATE DATABASE kubatastay OWNER kubatastay;
\c kubatastay
CREATE EXTENSION IF NOT EXISTS btree_gist;
CREATE EXTENSION IF NOT EXISTS unaccent;
SQL
```

Check the login works: `psql -h localhost -U kubatastay -d kubatastay -c 'select 1'`. Flyway creates the tables when the backend first starts.

## First deploy

```bash
git clone https://github.com/carlosjantonio/kubatastay.git
cd kubatastay/deploy/test
cp .env.example .env
nano .env        # fill in every empty value; see the comments
# create the database (above), then:
./deploy.sh
```

With `SITE_ADDRESS` set to a domain, Caddy gets a Let's Encrypt certificate on its own. Without one, use `SITE_ADDRESS=:80` and `PUBLIC_URL=http://<server IP>`.

The admin from `ADMIN_EMAIL` / `ADMIN_PHONE` / `ADMIN_PASSWORD` is created on the first start.

### Or upload the folders instead of cloning

The server only needs `backend/`, `frontend/` and `deploy/`. From the repository folder on your computer:

```bash
rsync -az --delete --include='.env.example' --exclude='.env*' \
  --exclude=node_modules --exclude=target --exclude=dist --exclude=data --exclude=.DS_Store \
  backend frontend deploy user@server:kubatastay/
```

Local build output and your `.env.dev` / `.env.prod` stay behind. `--delete` never removes the server's `deploy/test/.env`, because rsync leaves excluded files alone. Without a git checkout, `deploy.sh` skips `git pull` and builds what you uploaded. To update, upload again and run `./deploy.sh`.

## Update

```bash
cd kubatastay/deploy/test && ./deploy.sh
```

In a git checkout it pulls `main` first. Then it rebuilds the images, restarts what changed and waits until the API is healthy. Flyway runs new migrations on start.

## Sample data

Fills the server with 24 owners (8 hotel, 8 home and 8 guesthouse owners) and 128 live listings with prices and photos. It needs Python 3 and internet access, and works through the API, so deploy first:

```bash
cd kubatastay/deploy/test && python3 seed.py
```

It logs in as the admin from `.env`; if that password was changed in the app, use `ADMIN_PASSWORD='the current one' python3 seed.py`. If a real email provider is set in Admin > Email, email goes to Mailpit while the script runs and the provider is put back at the end; other emails the app sends in those moments land in Mailpit too. At the end it prints every owner's login. Running it again only adds what is missing. All owners share one password that is in this repository, so never run it against the real site.

The photos come from [Pexels](https://www.pexels.com/license/) and take about 100 MB in the `photos` volume. There is no undo: make a database backup first (below) if you want to go back.

## Useful commands

Run from `deploy/test`:

```bash
docker compose ps                                  # status
docker compose logs -f backend                     # API log
docker compose logs backend | grep "SMS not sent"  # phone codes (no SMS provider yet)
psql -h localhost -U kubatastay kubatastay         # database shell
docker compose down                                # stop (data stays)
```

Backup and restore of the database:

```bash
pg_dump -h localhost -U kubatastay -Fc kubatastay > kubatastay-$(date +%F).dump
pg_restore -h localhost -U kubatastay -d kubatastay --clean kubatastay-2026-12-17.dump
```

The database lives in the server's PostgreSQL. Uploaded files live in Docker volumes: `photos`, `documents` (owners' ID documents, never served publicly) and `caddy_data` (certificates). `docker compose down -v` deletes those volumes, not the database.
