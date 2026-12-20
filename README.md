# commit

Med commit kan IT-sektionen på Chalmers publicera event, ta emot anmälningar och hantera köer. Java-servern i `server/` sköter reglerna och sparar data i PostgreSQL. Webbappen i `web/` är byggd med SvelteKit.

## Prova med Docker

Med Docker igång räcker det att köra följande från projektets rot. Samma förhandsvisning används för pull requests och innehåller en egen databas med [exempeldata](preview/seed.sql).

```bash
docker build -f preview/Dockerfile -t commit-preview .
docker run --rm -p 127.0.0.1:3000:3000 commit-preview
```

Öppna [startsidan](http://localhost:3000/) när servern har startat. På [inloggningssidan](http://localhost:3000/login) kan du välja en testanvändare utan Gamma-konto. [Prova anmälan och kön](#testa-flödet-manuellt).

Stoppa med `Ctrl+C`. När containern tas bort försvinner dina ändringar. Kör `docker run` igen för att börja om med samma exempeldata.

För att spara ändringar mellan körningar, [starta Java-servern](#starta-java-servern) och sedan [frontend](#starta-frontend) i varsin terminal. Du kan också [köra kontrollerna](#tester-och-kontroller) utan att starta appen.

## Vad fungerar nu?

- Startsida med publicerade event, sökning och kategorifilter.
- Eventsidor med datum, tid, plats, pris och anmälningsstatus.
- Adminsida (`/admin`) med alla arrangörers event, där en administratör kan ändra, ställa in och ta bort dem.
- Inloggning med Gamma, och lokalt en testinloggning som student, arrangör eller admin (kräver `DEV_LOGIN=true` på servern).
- Anmälan, kö när eventet är fullt, avanmälan och sparade matpreferenser.
- Arrangören kan publicera och redigera sina event, ta bort utkast och ställa in publicerade event innan de börjar.
- Svenska texter och IT-sektionens turkosa färg `#09CDDA`, enligt [stadgan §14.2](https://docs.chalmers.it/stadga.pdf).

Användare, inloggningar, event och anmälningar sparas i PostgreSQL och finns kvar när servern startas om.

## Verktyg och versioner

| Verktyg | Version | Behövs för |
| --- | --- | --- |
| Git | Installerat | Hämta och versionshantera projektet |
| Node.js | **24.x** | Frontend; låst till huvudversionen i `web/.nvmrc` och `engines` |
| pnpm | **12.x** | Frontend, exemplen använder 12.18.0 |
| JDK | **17** | Java-servern |
| PostgreSQL | Lokal installation eller Docker | Java-servern |

Frontend använder SvelteKit 3.1, Svelte 5, TypeScript 6 och Vite 8. Exakta beroendeversioner finns i `web/pnpm-lock.yaml`. Använd pnpm och checka in ändringar i låsfilen tillsammans med `package.json`.

Projektet använder Node 24 även om SvelteKit 3:s minimikrav är Node 22.17. Node 20 fungerar inte. Läs mer i [SvelteKits migrationsguide](https://svelte.dev/docs/kit/migrating-to-sveltekit-3#Updated-dependencies).

## Starta Java-servern

Installera JDK 17, exempelvis [Eclipse Temurin](https://adoptium.net/temurin/releases/?version=17), och kontrollera `java -version`. Sätt `JAVA_HOME` till JDK-installationen om Maven inte hittar Java. Maven behöver inte installeras separat: projektet innehåller Maven Wrapper.

Servern använder PostgreSQL. Om du redan har PostgreSQL, skapa databasen `oop` och använd miljövariablerna nedan för dina anslutningsuppgifter. Alternativt kan du starta en lokal utvecklingsdatabas med Docker. Följande enradskommando fungerar på Linux, macOS och Windows:

```text
docker run --name it-events-db -e POSTGRES_DB=oop -e POSTGRES_USER=postgres -e POSTGRES_PASSWORD=postgres -p 127.0.0.1:5432:5432 -v it-events-postgres:/var/lib/postgresql/data -d postgres:17
```

Kör `docker run` bara första gången. Vid senare tillfällen: `docker start it-events-db`. Stoppa med `docker stop it-events-db`. Uppgifterna ovan är för lokal utveckling.

Kör från projektets rot när databasen är igång. Flyway skapar tabellerna vid första starten.

**Linux och macOS:**

```bash
cd server
./mvnw package
DEV_LOGIN=true java -jar target/server.jar
```

**Windows PowerShell:**

```powershell
cd server
.\mvnw.cmd package
$env:DEV_LOGIN = 'true'
java -jar target/server.jar
```

Servern använder normalt **http://localhost:8080**. Kontrollera att [hälsokontrollen](http://localhost:8080/api/health) svarar med `{"status":"ok"}`. En ny databas saknar event tills du publicerar ett som arrangör. Sätt miljövariabeln `API_URL` för frontend om servern finns någon annanstans. `DEV_LOGIN=true` låter vem som helst logga in som en testanvändare, så använd det bara lokalt.

### Databasinställningar

Standardvärdena finns i `server/src/main/java/it/chalmers/commit/Settings.java`:

| Miljövariabel | Standardvärde |
| --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/oop` |
| `DB_USER` | `postgres` |
| `DB_PASSWORD` | `postgres` |

För andra uppgifter, sätt variablerna i samma terminal innan du startar servern. Exempel på Linux/macOS:

```bash
export DB_URL='jdbc:postgresql://localhost:5432/oop'
export DB_USER='din_anvandare'
export DB_PASSWORD='ditt_lokala_losenord'
```

Motsvarande i PowerShell:

```powershell
$env:DB_URL = 'jdbc:postgresql://localhost:5432/oop'
$env:DB_USER = 'din_anvandare'
$env:DB_PASSWORD = 'ditt_lokala_losenord'
```

En `.env`-fil läses inte automatiskt av Java-konfigurationen.

## Starta frontend

Öppna en andra terminal i projektets rot. Med Node 24 och pnpm 12 installerade räcker följande kommandon.

```bash
cd web
pnpm install --frozen-lockfile
pnpm dev
```

Öppna [startsidan](http://localhost:5173/) eller [arrangörsvyn](http://localhost:5173/host). Stoppa respektive process med `Ctrl+C`.

### Installera verktygen på Linux och macOS

Med [nvm](https://github.com/nvm-sh/nvm#installing-and-updating) kan du välja Node-versionen i `web/.nvmrc`. Kör i `web/` före `pnpm install`.

```bash
nvm install
nvm use
npm install --global pnpm@12.18.0
```

### Windows (PowerShell)

Installera [Git för Windows](https://git-scm.com/downloads/win) och [Node.js](https://nodejs.org/en/download). **Välj Node 24**, även om webbplatsen föreslår en senare huvudversion. Öppna därefter en ny PowerShell-terminal så att PATH uppdateras.

Kör från **projektmappen `oop-project/`**:

```powershell
node --version
cd web
npm.cmd install --global pnpm@12.18.0
pnpm.cmd install --frozen-lockfile
pnpm.cmd dev
```

`node --version` ska börja med `v24.`. Öppna **http://localhost:5173**. Stoppa med `Ctrl+C`.

Vi använder `.cmd` i PowerShell för att undvika fel som `npm.ps1 cannot be loaded` eller `running scripts is disabled`. Du behöver inte ändra datorns execution policy. I Kommandotolken eller Git Bash kan vanliga `npm` och `pnpm` användas.

Om du använder [nvm-windows](https://github.com/coreybutler/nvm-windows) i stället för Node-installationsprogrammet: installera och välj en Node 24-version manuellt. nvm-windows läser inte `.nvmrc` på samma sätt som nvm på Linux/macOS.

### Alternativ med Corepack

Om Corepack ingår i din Node-installation kan du ersätta `pnpm` med `corepack pnpm@12.18.0` i kommandona ovan och nedan. Då behövs ingen global installation av pnpm.

## Tester och kontroller

Kör samma kontroller som [GitHub Actions](.github/workflows/ci.yml). De kräver varken en körande databas eller inloggning.

I `server/` kör `./mvnw verify` (PowerShell `.\mvnw.cmd verify`) testerna, bygger servern och kontrollerar formateringen med Spotless. För enbart testerna, kör `./mvnw test`.

- [ArchitectureTests](server/src/test/java/it/chalmers/commit/ArchitectureTests.java) kontrollerar bland annat att modellen är oberoende av vyer och controllers.
- [EventAllocationTests](server/src/test/java/it/chalmers/commit/model/EventAllocationTests.java) och [WeightCalculatorTests](server/src/test/java/it/chalmers/commit/WeightCalculatorTests.java) testar köordning och viktning.

I `web/` kontrollerar du formatering och typer och bygger webbappen. Frontend saknar automatiserade funktionstester.

```bash
pnpm install --frozen-lockfile
pnpm format:check
pnpm check
pnpm build
```

## Testa flödet manuellt

1. Logga in som arrangör. Läs informationen om personuppgifter och gå vidare om den visas vid första inloggningen.
2. Publicera ett framtida event med en plats. Lämna öppningstiden för anmälan tom så att anmälan öppnar direkt.
3. Anmäl dig till eventet som arrangör. Öppna sedan samma event i ett privat fönster, logga in som student och anmäl dig. Studenten ska få köplats 1.
4. Avanmäl arrangören i det första fönstret. Ladda om sidan i studentens fönster och kontrollera att studenten nu har en plats.
5. Ställ in eventet som arrangör och kontrollera att det visas som inställt för studenten.

## Hitta i koden

Följ en anmälan från formuläret till modellen för att se hur MVC-delarna hänger ihop.

1. [Anmälningssidan](web/src/routes/events/%5Bid%5D/signup/) skickar formuläret till SvelteKit som anropar Java-servern via [events.ts](web/src/lib/server/events.ts).
2. [SignUpController](server/src/main/java/it/chalmers/commit/controller/SignUpController.java) tar emot `POST /api/events/{id}/signups` och använder [Events](server/src/main/java/it/chalmers/commit/model/Events.java) för att uppdatera eventet i en transaktion.
3. [Event.signUp](server/src/main/java/it/chalmers/commit/model/Event.java) kontrollerar att anmälan är öppen. [Registrations](server/src/main/java/it/chalmers/commit/model/Registrations.java) hanterar kön och använder eventets [AllocationStrategy](server/src/main/java/it/chalmers/commit/model/AllocationStrategy.java) för att bestämma turordningen.
4. [Vyerna](server/src/main/java/it/chalmers/commit/view/) beskriver de data som API:t skickar tillbaka som JSON. SvelteKit visar resultatet för användaren.

[Main.java](server/src/main/java/it/chalmers/commit/Main.java) kopplar ihop serverns delar. [Flyway-migreringarna](server/src/main/resources/db/migration/) beskriver databasschemat.

## Frontendens koppling till backend

All data hämtas och sparas via `web/src/lib/server/`: SvelteKit-servern anropar API:t på `API_URL` (standard `http://localhost:8080`), skickar med besökarens sessionscookie och översätter felsvar till `ApiError`. Det web-appen förlitar sig på i API:t beskrivs i [ARCHITECTURE.md](ARCHITECTURE.md#what-the-web-app-relies-on).

Webbläsaren gör inga `fetch`-anrop till API:t, men den går dit direkt för Gamma-inloggningen, eventens bannerbilder och CSV-filen med anmälda. I produktion ligger `/api` på samma domän, och lokalt pekar länkarna på API:ts egen port.

- **Tider.** API:t använder svensk tid utan tidszon, till exempel `2026-12-03T18:00`. Omvandlingen finns i `web/src/lib/features/events/time.ts`.
- **Cookien.** Vid testinloggning når API:ts sessionscookie `commit_session` bara SvelteKit-servern, så inloggningen kopierar den till webbläsaren. Vid Gamma-inloggning sätter API:t den direkt i webbläsaren.
- **Nya fält** behöver läggas till i serverns `EventInfo` och `EventView` samt i `events.ts`.

## Vanliga frontend-kommandon

Kör i `web/`. Använd `pnpm.cmd` i PowerShell om skript blockeras.

| Kommando | Gör |
| --- | --- |
| `pnpm dev` | Startar utvecklingsservern med automatisk omladdning |
| `pnpm check` | Kontrollerar TypeScript, Svelte och tillgänglighetsdiagnostik |
| `pnpm check:watch` | Kör typkontrollen kontinuerligt |
| `pnpm build` | Bygger frontend för produktion |
| `pnpm preview` | Förhandsvisar en färdig build, normalt på port 4173 |
| `pnpm format` | Formaterar frontend med Prettier |
| `pnpm format:check` | Kontrollerar formatering utan att ändra filer |

## Git-hooks

Kör en gång per klon, från projektmappen `oop-project/`:

```bash
./scripts/install-hooks.sh
```

Det slår på pre-commit-hooken i `.githooks/`, som formaterar stagade filer med samma verktyg som CI kontrollerar med (Spotless för servern, Prettier för frontend).

## Deployment

Produktion körs med [docker-compose.prod.yml](docker-compose.prod.yml): servern, frontend och PostgreSQL, bakom en Traefik som redan finns på maskinen (nätverket `traefik`). Traefik skickar `/api` till servern och allt annat till frontend. Imagerna byggs från `server/Dockerfile` och `web/Dockerfile`, och pushas till ghcr.io av GitHub Actions vid varje push till `main`.

1. Skapa en `.env` bredvid compose-filen:

   ```text
   DOMAIN=events.example.se
   DB_PASSWORD=ett-långt-slumpat-lösenord
   GAMMA_CLIENT_ID=...
   GAMMA_CLIENT_SECRET=...
   GAMMA_API_KEY=<id>:<token>
   CERT_RESOLVER=cfResolver
   ```

   `CERT_RESOLVER` är namnet på certifikatlösaren i Traefik. `TAG` kan sättas för att låsa en viss image, annars används `latest`.

2. Registrera `https://<DOMAIN>/api/login/gamma/callback` som redirect URI på klienten i Gamma.

3. Starta:

   ```bash
   docker compose -f docker-compose.prod.yml up -d
   ```

Databasen ligger i volymen `db`. `DB_PASSWORD` sätts bara när volymen skapas.

Prototypen har `noindex` i sidornas metadata; ändra det när en riktig tjänst ska bli sökbar.

[ARCHITECTURE.md](ARCHITECTURE.md) beskriver besluten bakom projektet och varför.

## Felsökning

| Problem | Lösning |
| --- | --- |
| `pnpm` hittas inte | Öppna en ny terminal efter installationen, eller använd `corepack pnpm@12.18.0` i `web/`. |
| Fel Node-version | Kör `node --version`; välj Node 24. På Linux/macOS: `nvm use` i `web/`. |
| PowerShell blockerar `.ps1` | Använd `npm.cmd` och `pnpm.cmd` enligt Windows-instruktionerna. |
| Port 5173 upptagen | Använd adressen Vite skriver ut, eller kör `pnpm dev --port 5174`. |
| `./$types` saknas i editorn | Kör `pnpm install` eller `pnpm check`, som genererar SvelteKits typer. |
| Låsfilen matchar inte `package.json` | Efter en avsiktlig beroendeändring: kör `pnpm install` och checka in båda filerna. |
| Maven hittar inte Java | Kontrollera `java -version` och `JAVA_HOME`; använd JDK 17. |
| Servern kan inte ansluta till databasen | Kontrollera att PostgreSQL körs, att `oop` finns och att `DB_*` stämmer. |
| Port 5432 upptagen | Använd din befintliga PostgreSQL, eller välj annan värdport och ändra `DB_URL`. |
| `mvnw` saknar körbehörighet | Kör `chmod +x mvnw` i `server/` på Linux/macOS. |
| Nedladdning av paket misslyckas | Första installationen kräver internet till npm-registret och, för servern, Maven Central. |
