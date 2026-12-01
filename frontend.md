# Frontendens koppling till backend

På grenen `frontend-prototype` hämtar SvelteKit eventdata från exempeldata och en lokal SQLite-fil i `web/.data/events.sqlite`. När Spring Boots event-API kopplas in är det främst funktionerna i `web/src/lib/server/events.ts` som ska ändras. De körs på SvelteKit-servern och levererar redan den data som sidorna använder. Spring Boot ansvarar då för lagringen i PostgreSQL. [Serverfunktionerna](web/src/lib/server/events.ts) · [Spring Boots databaskonfiguration](server/src/main/resources/application.properties)

## Från API-svar till eventkort

1. En gäst öppnar `/`. Sidans [load()](web/src/routes/+page.server.ts#L4) anropar [listEvents()](web/src/lib/server/events.ts#L76) och returnerar `{ events }`. Här kan [listEvents()](web/src/lib/server/events.ts#L76) hämta listan med `fetch()`, kontrollera HTTP-status och omvandla JSON-svaret till `StudentEvent[]`. [Startsidan på servern](web/src/routes/+page.server.ts) · [Frontendens eventtyp](web/src/lib/features/events/types.ts)
2. SvelteKit gör listan tillgänglig som `data.events`. Startsidan skickar den till `<EventList events={data.events} />`. `EventList` sköter sökning och filtrering och skapar ett `EventCard` för varje träff. [Startsidan](web/src/routes/+page.svelte) · [EventList](web/src/lib/features/events/components/EventList.svelte) · [EventCard](web/src/lib/features/events/components/EventCard.svelte)
3. När gästen klickar på ett kort öppnas `/events/[slug]`. Den sidans [load()](web/src/routes/events/%5Bslug%5D/+layout.server.ts#L5) anropar [findEvent(params.slug)](web/src/lib/server/events.ts#L88) och returnerar `{ event }`. Det är i [findEvent()](web/src/lib/server/events.ts#L88) som uppslaget av **ett** event byts mot ett API-anrop. [Detaljsidans serverkod](web/src/routes/events/%5Bslug%5D/+layout.server.ts)

## Vilka flöden behöver API:t?

| Flöde | Funktion i SvelteKit | Vad anropet ska göra |
| --- | --- | --- |
| Gästens eventlista | [listEvents()](web/src/lib/server/events.ts#L76) | Hämta publika event. Listan visas i starttidsordning och utkast är privata. |
| Eventdetaljer | [findEvent(slug)](web/src/lib/server/events.ts#L88) | Hämta ett event. Vid 404 returneras `undefined` så att sidan kan visa sitt 404-svar. Övriga API-fel ska hanteras som fel. |
| Arrangörens **Mina event** | [listHostEvents(owner)](web/src/lib/server/events.ts#L97) | Hämta den aktuella arrangörens event, inklusive egna utkast. |
| **Lägg upp event** | [publishEvent(details, owner)](web/src/lib/server/events.ts#L47) | Skicka formulärets uppgifter och invänta det sparade eventets ID. Prototypens knapp publicerar direkt. |
| Öppna **Redigera** | [findHostEvent(slug, owner)](web/src/lib/server/events.ts#L104) | Hämta ägarens event och fyll i formuläret med befintliga värden. |
| **Spara ändringar** | [updateHostEvent(event, owner)](web/src/lib/server/events.ts#L111) | Uppdatera samma event. Backend kontrollerar ägaren och eventets aktuella tillstånd även vid sparandet. |
| Gästens anmälan | [actions.default](web/src/routes/events/%5Bslug%5D/anmalan/+page.server.ts#L7) | I dag hämtas eventet och formuläret valideras. För riktig bokning behövs ett skrivande API-anrop där backend kontrollerar tillgänglighet och registrerar anmälan innan sidan visar en bekräftelse. |

Arrangörsvyns [load()](web/src/routes/host/+page.server.ts#L4) och formuläråtgärder behöver använda `await` när deras synkrona SQLite-funktioner ersätts av HTTP-anrop. [eventFormValues()](web/src/lib/server/event-form.ts#L28) fyller i formuläret och [validateEventForm()](web/src/lib/server/event-form.ts#L48) validerar uppgifterna. [Arrangörslistan](web/src/routes/host/+page.server.ts) · [Publicering](web/src/routes/host/skapa/+page.server.ts#L8) · [Redigering](web/src/routes/host/redigera/%5Bslug%5D/+page.server.ts#L21) · [Eventformulärets logik](web/src/lib/server/event-form.ts) · [Anmälan](web/src/routes/events/%5Bslug%5D/anmalan/+page.server.ts)

## Att stämma av vid inkoppling

- **API-adress och identifierare.** Backendens `ARCHITECTURE.md` på grenen `origin/api-architecture-docs` (commit `55a284f`) anger prefixet `/api/v1`. Med det kontraktet blir exempelanropen `GET /api/v1/events` och `GET /api/v1/events/{id}`. Bekräfta vilka endpoints som finns i backendversionen ni kör. I prototypen används `slug` i webbadressen. Nyskapade event har samma UUID för `id` och `slug`, men exempeldata har olika värden. Om API:t slår upp event med ID är den enklaste lösningen att använda `event.id` i kortets länk och föra `params.id` vidare även till anmälan och redigering.
- **JSON-format.** Stäm av ett exempel på både listsvaret och detaljsvaret. Mappa backendens fält till `StudentEvent` i serverkoden, exempelvis `name` till `title` om namnen skiljer sig. Ange tidszon för start, slut och anmälningsfrist. Gränssnittet visar svensk tid. Håll isär total kapacitet och `spotsLeft` när riktiga bokningar införs. [Eventtypen](web/src/lib/features/events/types.ts) · [Datum- och prisformat](web/src/lib/features/events/format.ts)
- **Ägarskap och redigering.** I prototypen knyter cookien `prototype_host` event till en webbläsare. Vid inloggning behöver backend identifiera arrangören. Redigeringsregeln från `event-design` tillåter ändringar för `DRAFT` och för `PUBLISHED` före start. `CANCELLED` och `FINISHED` är låsta. Eventets `status` styr redigering medan `registrationStatus` beskriver anmälan (`open`, `full`, `closed`). [canEditEvent()](web/src/lib/features/events/types.ts#L8)
- **Byte av datakälla.** Koppla läsning, publicering och redigering till samma backend så att en sparad ändring syns både i listan och på detaljsidan. När alla anrop går via API:t kan SQLite-anslutningen, SQL-frågorna och inblandningen av exempeldata tas bort. Event som ska behållas från den lokala SQLite-filen behöver migreras separat.

För att starta prototypen lokalt, se [frontendens körinstruktioner](web/README.md).
