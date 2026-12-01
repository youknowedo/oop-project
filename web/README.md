# IT event — frontend

SvelteKit 3.1, Svelte 5, TypeScript 6 och Vite 8. Använd Node 24 och pnpm 12.18.0.

Fullständiga instruktioner för **Linux, Windows och macOS**, inklusive hur du startar Java-servern för sökning och filtrering, finns i [projektets README](../README.md).

Kör i den här mappen:

```bash
pnpm install --frozen-lockfile
pnpm dev
```

Öppna http://localhost:5173. På Windows kan du använda `pnpm.cmd`; om pnpm inte är globalt installerat kan du använda `corepack pnpm`.

```bash
pnpm check
pnpm build
```

Formatering: `pnpm format`. Kontrollera formatering: `pnpm format:check`.

Flöde: `/` → `/events/[slug]` → `/events/[slug]/anmalan`.

Växla mellan **Gäst** och **Arrangör** i sidhuvudet. Under **Mina event** (`/host`) kan du välja **Lägg upp event** eller **Redigera** på ett event du redan har publicerat. När du sparar markeras eventet i din lista. Gäster ser ändringarna på samma eventlänk.

Redigeringsregeln följer `EventStatus` på backendgrenen `event-design`. Utkast (`DRAFT`) kan redigeras och publicerade event (`PUBLISHED`) kan redigeras fram till start. Inställda (`CANCELLED`) och avslutade (`FINISHED`) event är låsta. Formuläret **Lägg upp event** publicerar direkt.

Prototypen känner igen arrangören med en cookie i webbläsaren. Om du rensar cookien försvinner åtkomsten till redigering av dina tidigare event. Event från äldre versioner saknar ägare och visas i gästlistan. Publicerade event sparas lokalt i `.data/events.sqlite`. Gästernas anmälningar är testanmälningar.
