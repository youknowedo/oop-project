# commit — frontend

SvelteKit 3.1, Svelte 5, TypeScript 6 och Vite 8. Använd Node 24 och pnpm 12.18.0.

Fullständiga instruktioner för **Linux, Windows och macOS** finns i [projektets README](../README.md).

Kör i den här mappen:

```bash
pnpm install --frozen-lockfile
pnpm dev
```

Frontend behöver Java-servern på `http://localhost:8080` (eller adressen i `API_URL`). Starta den enligt [projektets README](../README.md#starta-java-servern).

Öppna http://localhost:5173. På Windows kan du använda `pnpm.cmd`; om pnpm inte är globalt installerat kan du använda `corepack pnpm@12.18.0`.

```bash
pnpm format:check
pnpm check
pnpm build
```

Formatering: `pnpm format`. Kontrollera formatering: `pnpm format:check`.

Flöde: `/` → `/events/[id]` → `/events/[id]/signup`. Inloggning sker på `/login`.

Växla mellan **Gäst** och **Arrangör** i sidhuvudet. Under **Mina event** (`/host`) kan en inloggad arrangör välja **Lägg upp event** eller **Redigera**. Formuläret **Lägg upp event** publicerar direkt. **Visa anmälda** visar deltagarna och kön för alla event utom utkast.

Redigeringsregeln följer `EventStatus` i serverns modell. Utkast (`DRAFT`) kan redigeras och publicerade event (`PUBLISHED`) kan redigeras fram till start. Inställda (`CANCELLED`) och avslutade (`FINISHED`) event är låsta.
