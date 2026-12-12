# Frontendens koppling till backend

SvelteKit-servern anropar Java-serverns API. Webbläsaren pratar bara med SvelteKit.

| Fil i `web/src/lib/server/` | Ansvar |
| --- | --- |
| `api.ts` | Gör anropen till `API_URL` (standard `http://localhost:8080`), skickar med sessionscookien och översätter felsvar till `ApiError`. |
| `events.ts` | Event, anmälningar och matpreferenser. Översätter API:ts JSON till `StudentEvent`. |
| `session.ts` | Aktuell användare, testinloggning och utloggning. |
| `event-form.ts` | Validerar eventformuläret och bygger det API:t tar emot. |

API:t beskrivs i [ARCHITECTURE.md](ARCHITECTURE.md#api).

## Att tänka på

- **Tider.** API:t använder svensk tid utan tidszon, till exempel `2026-12-03T18:00`. Omvandlingen finns i `web/src/lib/features/events/time.ts`.
- **Cookien.** API:ts sessionscookie `commit_session` når bara SvelteKit-servern, så inloggningen kopierar den till webbläsaren.
- **Nya fält** behöver läggas till i serverns `EventInfo` och `EventView` samt i `events.ts`.
