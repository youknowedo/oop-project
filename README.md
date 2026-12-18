# commit

En första, enkel eventwebb för IT-sektionen på Chalmers. Frontend ligger i `web/` (SvelteKit) och Java-servern i `server/`.

**Starta både servern och frontend.** Frontend hämtar och sparar allt via serverns API. Börja med [databasen och servern](#starta-java-servern) och starta sedan frontend. Öppna [gästvyn](http://localhost:5173/) för att bläddra bland event eller [arrangörsvyn](http://localhost:5173/host) för att publicera ett event.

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
| pnpm | **12.18.0** | Frontend; låst i `web/package.json` |
| JDK | **17** | Java-servern |
| PostgreSQL | Lokal installation eller Docker | Java-servern |

Frontend använder SvelteKit 3.1, Svelte 5, TypeScript 6 och Vite 8. Exakta beroendeversioner finns i `web/pnpm-lock.yaml`. Använd pnpm och checka in ändringar i låsfilen tillsammans med `package.json`.

Projektet använder Node 24 även om SvelteKit 3:s minimikrav är Node 22.17. Node 20 fungerar inte. Läs mer i [SvelteKits migrationsguide](https://svelte.dev/docs/kit/migrating-to-sveltekit-3#Updated-dependencies).

## Linux

Installera Git och [nvm](https://github.com/nvm-sh/nvm#installing-and-updating) om de saknas. Öppna sedan en terminal **i projektmappen `oop-project/`**, där denna README ligger:

```bash
cd web
nvm install
nvm use
npm install --global pnpm@12.18.0
pnpm install --frozen-lockfile
pnpm dev
```

`nvm install` och `nvm use` läser `web/.nvmrc` och väljer Node 24. Har du redan Node 24 och rätt pnpm-version kan du börja med `pnpm install --frozen-lockfile`.

Öppna **http://localhost:5173**. Stoppa utvecklingsservern med `Ctrl+C`.

## macOS

Installera Git om det saknas; Apples kommandoradsverktyg kan installeras med `xcode-select --install`. Installera [nvm](https://github.com/nvm-sh/nvm#installing-and-updating) enligt dess instruktioner och öppna en ny terminal.

Kör från **projektmappen `oop-project/`**:

```bash
cd web
nvm install
nvm use
npm install --global pnpm@12.18.0
pnpm install --frozen-lockfile
pnpm dev
```

Detta fungerar med både Apple Silicon och Intel. Öppna **http://localhost:5173**. Stoppa med `Ctrl+C`.

## Windows (PowerShell)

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

## Alternativ: kör pnpm via Corepack

Om Node 24-installationen har Corepack kan du använda den utan att installera pnpm globalt eller aktivera shims. Kör i `web/`, på valfritt operativsystem:

```text
corepack pnpm install --frozen-lockfile
corepack pnpm dev
```

Corepack läser den låsta pnpm-versionen från `package.json`. Första körningen hämtar pnpm och kräver internet. Alla `pnpm`-kommandon nedan kan också köras som `corepack pnpm ...`.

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

Efter en ändring:

```bash
pnpm check
pnpm build
```

Inga nya tester är tillagda. `check` är en typ- och Sveltekontroll, inte en testsuite. Serverns befintliga tester ligger kvar i `server/src/test/`.

## Starta Java-servern

Installera JDK 17, exempelvis [Eclipse Temurin](https://adoptium.net/temurin/releases/?version=17), och kontrollera `java -version`. Sätt `JAVA_HOME` till JDK-installationen om Maven inte hittar Java. Maven behöver inte installeras separat: projektet innehåller Maven Wrapper.

Servern använder PostgreSQL. Om du redan har PostgreSQL, skapa databasen `oop` och använd miljövariablerna nedan för dina anslutningsuppgifter. Alternativt kan du starta en lokal utvecklingsdatabas med Docker. Följande enradskommando fungerar på Linux, macOS och Windows:

```text
docker run --name it-events-db -e POSTGRES_DB=oop -e POSTGRES_USER=postgres -e POSTGRES_PASSWORD=postgres -p 127.0.0.1:5432:5432 -v it-events-postgres:/var/lib/postgresql/data -d postgres:17
```

Kör `docker run` bara första gången. Vid senare tillfällen: `docker start it-events-db`. Stoppa med `docker stop it-events-db`. Uppgifterna ovan är för lokal utveckling.

Öppna en **andra terminal i `oop-project/`**.

**Linux och macOS:**

```bash
cd server
chmod +x mvnw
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

Servern använder normalt **http://localhost:8080**. Frontend anropar den adressen. Sätt miljövariabeln `API_URL` för frontend om servern finns någon annanstans. `DEV_LOGIN=true` låter vem som helst logga in som en testanvändare, så använd det bara lokalt.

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

## Git-hooks

Kör en gång per klon, från projektmappen `oop-project/`:

```bash
./scripts/install-hooks.sh
```

Det slår på pre-commit-hooken i `.githooks/`, som formaterar stagade filer med samma verktyg som CI kontrollerar med (Spotless för servern, Prettier för frontend).

## Kodstruktur

```text
oop-project/
├── README.md
├── ARCHITECTURE.md                 # Övergripande projektidé och backendplan
├── scripts/install-hooks.sh        # Slår på git-hookarna
├── server/                         # Java-servern med modellen och API:t
└── web/
    ├── .nvmrc                     # Node 24
    ├── package.json               # Skript, beroenden och pnpm-version
    ├── pnpm-lock.yaml
    ├── vite.config.ts             # SvelteKit 3-konfiguration och adapter-node
    └── src/
        ├── lib/
        │   ├── components/
        │   │   ├── layout/        # Sidhuvud och sidfot
        │   │   └── ui/            # shadcn-svelte-komponenter, t.ex. knappar
        │   ├── features/
        │   │   ├── events/        # Eventtyper, datumformat och eventkomponenter
        │   │   └── users/         # Användartyper och komponenter för profilen
        │   └── server/
        │       ├── api.ts         # Anrop till Java-serverns API
        │       ├── events.ts      # Event och anmälningar
        │       ├── event-form.ts  # Validering av eventformuläret
        │       ├── event-search.ts # Sökning, filter och sidindelning för eventlistorna
        │       ├── food.ts        # Läser matpreferenser ur formulär
        │       ├── users.ts       # Profil, grupper, samtycke och radering av kontot
        │       └── session.ts     # Inloggning och sessionscookie
        └── routes/
            ├── +layout.svelte     # Gemensamt sidramverk
            ├── layout.css         # Tailwind, färgtokens och globala stilar
            ├── +page.server.ts    # Hämtar startsidans eventdata
            ├── +page.svelte       # Startsida
            ├── +error.svelte      # 404 och andra felsidor
            ├── admin/             # Alla arrangörers event, för administratörer
            ├── consent/           # Godkänn personuppgiftstexten
            ├── host/              # Arrangörsvyn
            ├── login/             # Inloggning och utloggning
            ├── privacy/           # Hur personuppgifter hanteras
            ├── profile/           # Profil, matpreferenser och sparad data
            ├── signups/           # Användarens egna anmälningar
            └── events/[id]/
                ├── +layout.server.ts  # Hämtar event; 404 om det saknas
                ├── +page.svelte       # Eventdetaljer
                └── signup/
                    ├── +page.svelte    # Anmälan, köplats och avanmälan
                    └── +page.server.ts # Skickar anmälan till API:t
```

Sidorna ansvarar för routing och sammansättning. Återanvändbara komponenter och domänlogik ligger i `lib/`. SvelteKit-processen lagrar ingen data.

SvelteKit 3 använder `#lib`-importer och konfiguration i `vite.config.ts`. Ange filändelse för `#lib`-importer. Svelte 5-komponenterna använder runes (`$props`, `$state`, `$derived`). Datum visas alltid i `Europe/Stockholm` för att server och klient ska visa samma tid.

## Frontendens koppling till backend

All data hämtas och sparas via `web/src/lib/server/`: SvelteKit-servern anropar API:t på `API_URL` (standard `http://localhost:8080`), skickar med besökarens sessionscookie och översätter felsvar till `ApiError`. API:t beskrivs i [ARCHITECTURE.md](ARCHITECTURE.md#api).

Webbläsaren gör inga `fetch`-anrop till API:t, men den går dit direkt för Gamma-inloggningen, eventens bannerbilder och CSV-filen med anmälda. I produktion ligger `/api` på samma domän, och lokalt pekar länkarna på API:ts egen port.

- **Tider.** API:t använder svensk tid utan tidszon, till exempel `2026-12-03T18:00`. Omvandlingen finns i `web/src/lib/features/events/time.ts`.
- **Cookien.** Vid testinloggning når API:ts sessionscookie `commit_session` bara SvelteKit-servern, så inloggningen kopierar den till webbläsaren. Vid Gamma-inloggning sätter API:t den direkt i webbläsaren.
- **Nya fält** behöver läggas till i serverns `EventInfo` och `EventView` samt i `events.ts`.

## Testa flödet manuellt

1. Starta servern med `DEV_LOGIN=true` och starta frontend.
2. Logga in som arrangör och publicera ett event med en plats.
3. Anmäl dig, logga ut och logga in som student. Anmälan ska hamna i kön.
4. Logga in som arrangör, avanmäl dig och kontrollera att studenten får platsen.
5. Redigera eventet och prova en okänd eventadress. Ställ in eventet och kontrollera att det visas som inställt.
6. Kontrollera sidorna med smalt fönster och tangentbord.

Formulärpostning fungerar även utan JavaScript. Sökning och kategorifilter kräver JavaScript.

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

[ARCHITECTURE.md](ARCHITECTURE.md) beskriver den större projektplanen.

## Felsökning

| Problem | Lösning |
| --- | --- |
| `pnpm` hittas inte | Öppna en ny terminal efter installationen, eller använd `corepack pnpm` i `web/`. |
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
