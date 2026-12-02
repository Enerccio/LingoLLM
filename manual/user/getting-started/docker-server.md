---
label: Server (Docker)
order: 90
---

# Server (Docker)

Run LingoLLM as a server when several people use it, or when you want to open it from other devices. Every user
gets their own language profiles and inference providers.

## Requirements

- [Docker](https://docs.docker.com/get-docker/) with Docker Compose
- About 512 MB of memory for LingoLLM
- For access over the internet: a domain and a reverse proxy with HTTPS (see [below](#https-and-reverse-proxy))

## Install

```sh
git clone --recurse-submodules https://github.com/Enerccio/LingoLLM.git
cd LingoLLM
docker compose up -d
```

The first `docker compose up` builds the image from source, which takes a few minutes. LingoLLM then listens on port
**8080**. Open `http://<server>:8080` and create the administrator account (see [First start](first-start.md)).

### Prebuilt image

Instead of building from source you can use the image published with each release (`linux/amd64` and `linux/arm64`).
In `docker-compose.yml`, replace the `build:` block with `image:`:

```yaml
services:
  lingollm:
    image: ghcr.io/enerccio/lingollm:latest
```

`latest` is the newest release, `edge` the development version, and `1.1.0` (or `1.1`) pins a release. The rest of
the file stays the same.

## Configuration

Everything is set in `docker-compose.yml`:

```yaml
services:
  lingollm:
    build:
      context: .
      dockerfile: Dockerfile
    container_name: lingollm-app
    restart: unless-stopped
    ports:
      - "8080:8080"
    volumes:
      - ./data:/var/lingollm/.lingollm
    environment:
      - JAVA_TOOL_OPTIONS=-Duser.home=/var/lingollm -Xms256m -Xmx512m -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/var/lingollm/.lingollm/heapdump.hprof
```

| Setting | What it does |
|---|---|
| `ports` | `"8080:8080"` publishes LingoLLM on port 8080 of the host. Use `"127.0.0.1:8080:8080"` when only a reverse proxy on the same host should reach it. |
| `volumes` | `./data` holds the database, backups and extensions. Keep it, and include it in your server backups. It is created on the first start if it doesn't exist; on start the container makes it owned by the user LingoLLM runs as inside the container (`jetty`), so the files in it belong to that user's ID on the host. |
| `-Xmx512m` | Maximum memory. Raise it (for example `-Xmx1g`) for many users or many large chats. |

After changing the file, apply it with `docker compose up -d`.

## HTTPS and reverse proxy

!!!danger Don't use plain HTTP over the internet
Passwords and login cookies are sent with every request. Over plain HTTP anyone on the way can read them.
Put LingoLLM behind a reverse proxy with HTTPS.
!!!

The *Save login* option on the login screen also needs HTTPS: its cookies are marked secure, so browsers keep them
only on HTTPS connections.

LingoLLM updates the page over a WebSocket connection, so the proxy must forward WebSocket upgrades. Examples
for `lingollm.example.com`:

+++ Caddy
Caddy gets the certificate and forwards WebSockets automatically.

```
lingollm.example.com {
    reverse_proxy localhost:8080
}
```
+++ nginx
```nginx
server {
    listen 443 ssl;
    server_name lingollm.example.com;

    ssl_certificate     /etc/letsencrypt/live/lingollm.example.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/lingollm.example.com/privkey.pem;

    client_max_body_size 100m;   # uploads of backups and extensions

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_read_timeout 1h;   # long requests keep the connection open
    }
}
```
+++

Failed logins are throttled per user and per client address (after 30 failures from one address, logins from it are
refused for a growing time, up to 15 minutes). LingoLLM only believes the `X-Forwarded-For` header of a proxy you
name: without it, all users appear to come from the proxy's address and 30 failures from anyone block everybody for a
while. Keep the header in the proxy configuration (as above) and add `-DtrustedProxies=<address or range of the proxy>`
to `JAVA_TOOL_OPTIONS` in `docker-compose.yml`. A proxy on the Docker host reaches the container from the Docker
network, normally `172.16.0.0/12`; several entries are separated by commas. The throttling is kept in memory,
restarting LingoLLM clears it.

## Models on the same machine

Inside the container, `localhost` is the container itself, not the server. To use a model server that runs on the
Docker host (llama.cpp, Ollama, LM Studio...), use the address `http://host.docker.internal:<port>/v1` in the
[inference provider](../inference-providers.md). On Linux, add this to the service in `docker-compose.yml`:

```yaml
    extra_hosts:
      - "host.docker.internal:host-gateway"
```

The model server must also listen on an address the container can reach, not only on `127.0.0.1`.

## Updating

```sh
git pull
git submodule update --init
docker compose up -d --build
```

With the [prebuilt image](#prebuilt-image) use `docker compose pull` and `docker compose up -d` instead.

The database is upgraded automatically when the new version starts. LingoLLM saves a
[copy of the database](../administration/database-backups.md#copy-before-an-upgrade) before it changes its structure,
but make a [database backup](../administration/database-backups.md) of your own first as well.

### Automatic updates

`rebuild.sh` (Linux, macOS) and `rebuild.bat` (Windows) in the repository root do the update for you, for example from
a cron job or a scheduled task. They fetch the remote of the branch the checkout is on and do nothing when there is
nothing new (`--force` rebuilds and restarts anyway, for example after changing `docker-compose.yml`). Otherwise they:

1. `git pull` and update the submodules;
2. build the extensions that come with LingoLLM (the model providers Anthropic Claude, Google Gemini and xAI Grok, and
   the prompt history) in a container (`docker-compose.extensions.yml`, the JARs land in `build/extensions`) and the
   image - **the old container keeps running** meanwhile;
3. stop it, put the extensions into `data/extensions` (their older versions are removed, extensions you added yourself
   stay) and start the new container.

If any step fails, the script stops with a message and the old version stays up; the next run builds again, also when
there is nothing new to pull (`.rebuild-deployed` keeps the commit that runs). On a server without the memory for
LingoLLM and the build together, add `--stop-first`: the container is then stopped before the build, as older versions
of the scripts did. Run as root in a checkout of another user, `rebuild.sh` runs Git as the owner of the checkout.

With the [update watcher](../administration/updates.md#setting-up-the-watcher) an administrator starts the same
update from **Admin → Update**.

## Plugins

The Docker image doesn't contain the [extensions](../extensions/index.md). The update scripts build and install the
ones that come with LingoLLM (see [Automatic updates](#automatic-updates)); by hand:

```sh
docker compose -f docker-compose.extensions.yml build
docker compose -f docker-compose.extensions.yml run --rm extensions
```

then copy `build/extensions/*.jar` into `data/extensions` and restart LingoLLM. All the extensions are in the folder
`llm-vaadin-commons-extensions` of the repository and are built with Maven. You don't need Java or Maven for that, a
Maven container does it (from the repository root; on Windows use `%cd%` instead of `$PWD`):

```sh
docker run --rm -v "$PWD":/build -w /build maven:3.9-eclipse-temurin-25 mvn -B -DskipTests -Dvaadin.skip=true package
```

The first build takes several minutes. The JARs are then in `llm-vaadin-commons-extensions/<name>/target/`
(`gemma4toolsfix-2.0.0.jar`...). Copy the ones you want into `data/extensions` and restart LingoLLM, or load them in
*Admin → Extensions* (see [Extensions](../administration/extensions.md)). Build them again after an update that
changed the `llm-vaadin-commons-extensions` folder.

## Health

The image has a Docker health check: `docker ps` shows `(health: starting)` while LingoLLM starts (up to two
minutes), then `(healthy)`. It is `unhealthy` when port 8080 stops answering with a page. Docker does not restart an
unhealthy container by itself; use the status for your monitoring or an auto-heal tool.

## Logs

```sh
docker compose logs -f lingollm
```
