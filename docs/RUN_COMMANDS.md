# ClassSync চালানোর কমান্ড

Windows PowerShell থেকে project folder-এ এই কমান্ডগুলো paste করলে Docker Compose দিয়ে PostgreSQL, Spring Boot API এবং frontend একসাথে চালু হবে। Docker Desktop আগে চালু থাকতে হবে।

```powershell
Set-Location 'D:\Codes\KUET PROJECTS\3 2 Software Proj'

# প্রথমবার বা code পরিবর্তনের পরে build করে চালান
docker compose up --build
```

Browser-এ খুলুন:

- Frontend: <http://localhost:3000>
- API health: <http://localhost:8080/api/v1/health>
- Swagger: <http://localhost:8080/swagger-ui.html>

টার্মিনালে app বন্ধ করতে `Ctrl+C` চাপুন। Container background-এ চালাতে `docker compose up --build -d` ব্যবহার করুন। পরে বন্ধ করতে:

```powershell
docker compose down
```

## Demo data সহ চালানো

Demo account, KUET CSE 3-2 classroom এবং routine seed করতে `.env`-এ `DEMO_DATA=true` রাখুন, তারপর চালান:

```powershell
Set-Location 'D:\Codes\KUET PROJECTS\3 2 Software Proj'
docker compose up --build
```

## Docker ছাড়া backend চালানো

এটি ব্যবহার করতে PostgreSQL চালু এবং backend-এর প্রয়োজনীয় environment variables সেট থাকতে হবে।

```powershell
Set-Location 'D:\Codes\KUET PROJECTS\3 2 Software Proj\backend'
mvn spring-boot:run
```

আলাদা terminal-এ frontend চালান:

```powershell
Set-Location 'D:\Codes\KUET PROJECTS\3 2 Software Proj'
npx serve -l 3000 frontend
```
