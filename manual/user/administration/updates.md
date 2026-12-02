---
label: Updates
order: 75
---

# Updates

The **Update** tab of the Admin page shows the version and the commit of the LingoLLM that is running.

On a server that runs a small program next to it, the *update watcher* (from the platform LingoLLM is built on), the tab
also shows the branch the server follows, whether a newer version exists, and an **Update and restart** button. The
server then pulls the branch, builds, and restarts, and **Log** shows the output. LingoLLM does not ship the watcher yet,
so the tab says the watcher is not running. Update a [Docker server](../getting-started/docker-server.md) by pulling and
rebuilding (`docker compose up --build`), and the [desktop app](../getting-started/desktop-app.md) by installing the new
version. Make a [database backup](database-backups.md) first: the database is upgraded when the new version starts.
