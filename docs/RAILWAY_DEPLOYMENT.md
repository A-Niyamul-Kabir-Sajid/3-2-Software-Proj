# Deploy ClassSync on Railway

Use this walkthrough to run a second copy of ClassSync alongside Render. At the end you will have a public frontend URL to share, a public API URL for the browser and classroom chat, and a PostgreSQL database reachable through Railway’s private network. The Railway database starts empty, so existing Render accounts and classrooms belong to the Render deployment.

## 1. Create the project and database

1. Sign in to [Railway](https://railway.com/) with GitHub. Choose **New Project → Empty Project** and name it `ClassSync`.
2. On the project canvas, choose **New → Database → PostgreSQL**. Name the service `Postgres` so the references below resolve. Wait for its deployment to become active.
3. Add two **Empty Services** named `api` and `web`. You will connect both to the same GitHub repository and release branch. Pick a branch that already contains the ClassSync features you want to demonstrate. Railway builds the pushed commit.

**Free-plan storage decision.** Railway Free currently allows three services and one volume. These three services fit, and PostgreSQL uses the volume. For a free demo, treat files stored locally by the API as temporary. If local assignment uploads must survive redeployments, use a plan with a second volume and follow step 5. The monthly $5 usage credit is shared by the services. [Railway Free plan](https://docs.railway.com/pricing/free-plan)

## 2. Deploy the Spring Boot API

Open **api → Settings → Source → Connect Repo**. Select `A-Niyamul-Kabir-Sajid/3-2-Software-Proj` and your release branch. Set **Root Directory** to `/backend`. Railway can now build the existing Java 17 Dockerfile with access to its `pom.xml` and `src/` (a reference config-as-code template is also checked in at [`deploy/railway/railway.json`](../deploy/railway/railway.json)). Leave the build and start command overrides empty. In **Settings → Deploy**, set **Healthcheck Path** to `/api/v1/health`. [Railway monorepo setup](https://docs.railway.com/deployments/monorepo)

In **api → Variables → Raw Editor**, enter the following. Replace both password placeholders and the email before deploying. Keep the Railway references exactly as written if your database service is named `Postgres`.

```dotenv
SPRING_PROFILES_ACTIVE=prod
PORT=8080
DB_URL=jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}
DB_USERNAME=${{Postgres.PGUSER}}
DB_PASSWORD=${{Postgres.PGPASSWORD}}
JWT_SECRET=<generate-a-unique-random-secret-of-at-least-32-ASCII-characters>
ADMIN_EMAIL=<your-admin-email>
ADMIN_PASSWORD=<generate-a-unique-admin-password>
```

Store the generated secrets in your password manager. Spring uses the JDBC URL to connect and creates its mapped tables on startup. ClassSync creates the initial admin when that email is absent and an admin password is set. Changing the variable later does not reset an existing account’s password. [Railway variable references](https://docs.railway.com/variables/reference)

Click **Deploy** to apply the staged changes. When the API is active, open **api → Settings → Networking → Public Networking → Generate Domain** and select target port **8080**. Open `https://YOUR-API-DOMAIN/api/v1/health`. Continue when you see `{"status":"UP"}`. Save the domain for the next step. [Railway public domains](https://docs.railway.com/networking/domains/working-with-domains)

## 3. Deploy the frontend and point it at Railway

The frontend is plain HTML, CSS, and JavaScript. Its checked-in [configuration](../frontend/js/config.js) sends hosted browsers to the Render API. The following frontend Dockerfile writes a Railway-specific copy of that file inside the running web container. The public API address is the only setting it puts in the browser.

1. On your chosen GitHub deployment branch, add a file named **`frontend/Dockerfile`** containing the block below. Commit the file to that branch. This walkthrough assumes the branch has the current repository layout.

   ```dockerfile
   FROM nginx:stable-alpine
   COPY . /usr/share/nginx/html/
   CMD ["sh", "-ec", "printf 'window.APP_CONFIG = { API_BASE: \"%s/api/v1\" };\n' \"${API_ORIGIN:?Set API_ORIGIN}\" > /usr/share/nginx/html/js/config.js && exec nginx -g 'daemon off;'"]
   ```

2. In **web → Settings → Source**, connect the same GitHub repository and branch. Set **Root Directory** to `/frontend`. Leave build and start command overrides empty.
3. In **web → Variables**, set `PORT=80` and `API_ORIGIN=https://${{api.RAILWAY_PUBLIC_DOMAIN}}`. The generated API domain from step 2 supplies the hostname. The Dockerfile adds `/api/v1`.
4. Click **Deploy**. Once active, choose **web → Settings → Networking → Generate Domain** and select target port **80**. Save the resulting HTTPS URL. This is the link to give users.
5. Open `https://YOUR-WEB-DOMAIN/js/config.js`. Confirm its `API_BASE` contains your **Railway API hostname** and ends in `/api/v1`. [Railway Dockerfile detection](https://docs.railway.com/builds/dockerfiles)

## 4. Allow the frontend to sign in and connect to chat

In **api → Variables**, add the following and deploy the staged change. The value is the frontend’s HTTPS origin, with no path or trailing slash.

```dotenv
CORS_ALLOWED_ORIGIN=https://${{web.RAILWAY_PUBLIC_DOMAIN}}
```

ClassSync uses this setting for both browser API calls and the SockJS handshake. The chat client derives `/ws` from the API URL. Both the REST API and chat use the API domain you generated in step 2.

## 5. Choose how to store uploaded files

- **Temporary demo files on Free.** The API’s default uploads directory is inside its container. Replacing the container can remove those files even while PostgreSQL retains their records. Use disposable attachments for this setup.
- **Persistent local uploads.** On a plan with another volume, attach it to **api** at `/app/uploads`, set `UPLOAD_DIR=/app/uploads`, and redeploy. The backend Dockerfile runs as the `app` user. If uploads fail with a permission error on Railway’s root-owned mount, Railway documents `RAILWAY_RUN_UID=0` as a workaround. That runs the API as root, so apply it only if you accept that tradeoff. Verify persistence with the test below. [Railway volumes and permissions](https://docs.railway.com/volumes)

## 6. Verify the deployment before sharing it

| Check | How to test | Expected result |
| --- | --- | --- |
| API | Open the API domain at `/api/v1/health`. | The response contains `"status":"UP"`. |
| Login and database | Open the **web** URL in a private window and sign in with the Railway admin credentials. Inspect the login request in the browser’s Network tab. | The request goes to the Railway API, succeeds, and opens the signed-in interface. |
| Classroom chat | Use two separate browser sessions with accounts that belong to the same Railway classroom. Send a message from one session. | The second session receives it without refreshing. |
| File persistence | With the API volume configured, upload a small attachment, redeploy **api**, then download it. | The downloaded file opens and has the original contents. |

## Troubleshooting

| Symptom | First check |
| --- | --- |
| API build cannot find `pom.xml`, or web builds Java | Check each service’s source branch and root directory. The API uses `/backend` and web uses `/frontend`. |
| API fails during startup | Read **api → Deployments → Deploy Logs**. For JDBC errors, verify the three database references resolve and `DB_URL` begins with `jdbc:postgresql://`. For a JWT length error, replace the secret with at least 32 random ASCII characters. |
| Domain returns 502 | Confirm the deployment is active. Check the public domain targets port 8080 for **api** or 80 for **web**. |
| Page loads, but login calls Render | Open the deployed `/js/config.js` directly. Check the web service built the frontend Dockerfile from the intended commit and received `API_ORIGIN`. Retest in a private window. |
| Health works, but the browser reports CORS or chat handshake errors | Compare the exact frontend origin in the address bar with the resolved `CORS_ALLOWED_ORIGIN`. Deploy any staged variable changes. Check the browser’s Network tab for `/ws/info` on the API domain. |
| Render credentials fail on Railway | Use the Railway admin or register an account on Railway. Each deployment has its own users and data. |
