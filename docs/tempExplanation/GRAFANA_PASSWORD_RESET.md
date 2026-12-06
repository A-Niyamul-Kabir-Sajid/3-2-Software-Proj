# Grafana admin password reset

## Why login failed after changing .env

Grafana uses GRAFANA_ADMIN_USER and GRAFANA_ADMIN_PASSWORD from the Compose configuration to initialize its admin account on the first startup. After that, the account and password are stored in Grafana's database in the grafana_data Docker volume. Editing .env does not update the existing account's password.

## How the password was reset

From the project root, run this command with your chosen password in place of YOUR_NEW_PASSWORD.

```powershell
docker compose exec -T grafana grafana cli admin reset-admin-password YOUR_NEW_PASSWORD
```

| Part | Meaning |
|---|---|
| docker compose exec | Execute a command inside an existing service container |
| -T | Disable allocation of an interactive terminal |
| grafana | Select the Compose service named grafana |
| grafana cli | Run Grafana's command-line tool inside the container |
| admin reset-admin-password | Update the admin password in Grafana's database |
| YOUR_NEW_PASSWORD | The password you want to use for login |

The command requires Docker Desktop's engine and the Grafana container to be running. A successful reset prints “Admin password changed successfully.”

## Open the dashboard

1. Open http://localhost:3001.
2. Log in with the existing admin username, which is admin in this setup, and the newly set password.
3. Open Dashboards, then ClassSync.

The updated password survives container restarts because the database lives in the grafana_data volume. The reset applies to this local Grafana instance. Render's PROMETHEUS_USER and PROMETHEUS_PASSWORD control access to the backend metrics endpoint separately.

## Viva explanation

> Grafana initialized its admin account during the first startup and stored it in its database. Changing the environment variable afterward did not change the stored password. I used docker compose exec to run Grafana's admin password-reset command inside the running container. The command updated the database, and the Docker volume preserves that update across restarts.
