# Architecture

The decisions behind the project, the reasons for them, and the outside systems and rules the code has to follow. How something is built is in the code. How to run and deploy it is in `README.md`.

This file is the description of what the Rust server must do while it is written. Each section moves into the doc comments of the Rust code that implements it, and the file is deleted with the Java server.

## Apps and routing

There are two apps: `server/`, a JSON API that owns all rules and data, and `web/`, a SvelteKit app that is its only client.

Both are served on one domain, and the reverse proxy routes by path: `/api` goes to the server and everything else to the web app.

- The browser and the API are on the same origin, so no CORS is needed and the session cookie goes along by itself. The server sends no CORS headers. In local development the browser reaches the API on its own port only for the Gamma login, which works because browsers share cookies between ports.
- `/api` belongs to the server. The web app must not have routes under it.
- Only `/api` on the server is reachable from outside. Everything there needs a login unless the route says otherwise.
- The web app mostly calls the server from its own server side, over the private network, forwarding the user's cookie. The browser calls `/api` itself only for the Gamma login, banner images and the CSV download.
- The server decides who may do what. The web app never decides roles.

## The server's language

The project started as a course project (TDA367), which required Java and a model-heavy MVC. The course is over, and the server is being rewritten in Rust. The tag `java-final` marks the version that was handed in. The steps are tracked in issue #193.

- **A Rust server, not a translation.** It follows Rust's and its libraries' conventions instead of copying how the Java server did things. Where that changes the API, the web app is changed to match before the switch (see [What the web app relies on](#what-the-web-app-relies-on)).
- **The data is kept.** The new server starts from copies of the existing migrations, with the same versions and contents, and a database that is already migrated is adopted without running them again. Sessions keep the same cookie and token hash, so nobody is logged out.
- **The Java server is frozen** until the switch. It only gets fixes and the schema does not change, so either server can run against the same database and switching back is only a redeploy.
- **axum and sqlx.** The hardest queries are already hand-written PostgreSQL (text search, row locks, `on conflict`), so plain SQL checked at compile time fits better than an ORM.
- **The rules have no I/O.** They live apart from HTTP and the database and get the current time passed in, so they can be tested without either and with any time.
- **Emails go through an outbox.** An email is written to a table in the same transaction as the change that causes it, and a worker sends it with retries. The Java server keeps them in memory, so a restart or a failed send loses them.

## Database

- **Migrations are the only source of the schema.** Nothing changes it automatically, so local databases and production cannot drift apart.
- **Migrations are named `yyyyMMddHHmmss__description.sql` (UTC).** The timestamp is the version, so two branches never pick the same one, which a counter did (two `016` files stopped the server from starting). The first 19 keep their numbers `001` to `019` and sort before every timestamp.
- **A merged migration is never edited.** A schema change comes with a new migration in the same PR.
- **Previews start from an empty database** and apply every migration, then load `preview/seed.sql`. A schema change that breaks the seed makes the preview fail, so it is updated in the same PR.
- **Changes to one event run one at a time.** Each change locks the event's row until its transaction ends, also across several server processes, so two people cannot both get the last spot.
- **Order of arrival is the registration's ID**, which the database counts up, so the queue order survives a restart.
- **Derived values are not stored.** A finished event is still stored as published (queries that filter on status compare the end time too), and a user's queue weight is calculated from their history each time.
- **Banners are stored in the database,** in their own table, so deployments need no file volume and a backup includes the images. Listing events reads no image data, and a new upload gets a new ID, which goes into the image URL to get past browser caches.

## Login with Gamma

Gamma (`https://auth.chalmers.it`), the IT section's account system, is an OpenID Connect provider. The server is the client and owns the whole flow: authorization code with PKCE (S256), scopes `openid profile email`, and the client secret sent with HTTP Basic.

- **A client is created in Gamma** by someone with access to its client administration. Every redirect URI (local, previews, production) must be registered on it exactly. Its API key is generated when the client is created.
- **The user's ID is Gamma's `sub`,** which never changes. Every login stores the name again from `given_name` and `family_name` (Gamma's `name` also holds the nick, so it is only a fallback), the nick from `nickname` (or `cid`), `email`, `cid` (the Chalmers ID, used for [check-in](#check-in)) and the address of the `picture`, which changes when the user changes their picture. Users cannot change these in the app.
- **Groups and authorities do not come with the login.** Gamma has no claim for them, so the server asks Gamma's client API with the pre-shared API key, at every login and every time the user opens their profile. It stores the names of the super groups (such as `digIT`) and the authorities `admin` and `organizer` on our client, which can be given to people, super groups or posts. A change in Gamma therefore takes effect at the next login or profile visit. If Gamma cannot answer, the stored values are kept.
- **Without the client settings, Gamma login is off** and its routes do not exist.

### Sessions

- A login is a row in the database, so it survives a restart. Gamma and the dev login start sessions the same way.
- The browser holds a random token in the `commit_session` cookie, and the database stores only its SHA-256 hash.
- A session ends after 7 days or on logout. Using it does not extend it.
- The cookie is `HttpOnly`, `SameSite=Lax`, `Path=/` and `Secure`, except on `localhost`, `127.0.0.1` and `[::1]` so login works over local http.
- `Lax` keeps other sites from using the cookie, but not other subdomains of the same domain. There is no other CSRF protection, so the app must not share a domain with apps that are not trusted.
- A route that works without login treats an unknown or expired session as no login, so an old cookie never stops anyone from browsing.

### Dev login

With `DEV_LOGIN=true` anyone can log in as the users `organizer`, `student` or `admin` without a password, so the app runs without Gamma. It is off by default, and then the dev users' sessions are ended at start. It must never be on where others can reach it.

## Roles and access

- **Admins** can do everything with every event. The lifecycle rules still apply to them, so a started or cancelled event cannot be edited.
- **Organizers** are users with the `organizer` or `admin` authority, or in at least one super group. Someone who organizes only through their groups must name one of them as the event's organizer, while others can write anything.
- **An event can have several organizers,** and all of them can manage it. The creator is always one of them and cannot be removed. When the event's organizer label is the name of a group, everyone in that group can manage it too. That access follows the group, so it cannot be removed per event.
- **Drafts are private** to their organizers and admins. For anyone else a draft answers 404, the same as an event that does not exist. Published events are public, also without login, and stay visible once cancelled or finished.

## Privacy

GDPR does not need consent for everything, so these are separate:

- **The privacy notice** says what is stored, who sees it, why and for how long. Everyone must have read the current version before using the app, and raising the version asks everyone again. It is not consent to processing, which accounts and sign-ups do not rely on. Until a user has read it, only the routes for reading the notice status, accepting, seeing their data and deleting the account work.
- **The participant list** shows attendees' nicks to logged-in users. Users can opt out for all events at once, and then appear as a row without a nick. Guests who are not logged in see no list, and the queue is never in it.
- **Food preferences** can reveal health or religion, so they need their own consent. Withdrawing it removes the saved preferences.
- **Declining the notice means deleting the account.** That removes the user's preferences, sessions, sign-ups (a freed spot goes to the next in the queue) and organizer access. Events they created stay, since others have signed up, and are managed by admins and their other organizers.
- **The email address** is shown only on the user's own data page.
- Open: the notice names the section as controller but has no contact address and no retention period for inactive accounts yet.

## Events and sign-ups

**Event**

```mermaid
stateDiagram-v2
    direction LR
    [*] --> DRAFT
    DRAFT --> PUBLISHED : publish
    PUBLISHED --> CANCELLED : cancel
    PUBLISHED --> FINISHED : end time passed
    CANCELLED --> [*]
    FINISHED --> [*]
```

**Registration**

```mermaid
stateDiagram-v2
    direction LR
    [*] --> ATTENDING : spot free
    [*] --> QUEUED : event full
    QUEUED --> ATTENDING : promoted
    QUEUED --> CANCELLED : leaves queue
    ATTENDING --> CANCELLED : cancels or is removed
    ATTENDING --> NO_SHOW : did not show up
    CANCELLED --> [*]
    NO_SHOW --> [*]
```

- **Only drafts are deleted.** A published event is cancelled instead. Cancelling closes sign-up, keeps the registrations and emails everyone attending or in the queue.
- **Sign-up is open** while the event is published, after its opening time and before its deadline. "Open" is not a status of its own.
- **When a spot frees up,** or the capacity is raised, the queue is admitted from the front. An event without a capacity admits everyone.
- **Sign-up questions** cannot change once anyone has signed up, because the answers belong to the questions.
- **A check-in does not change the status,** so the queue and weights are unaffected. Check-in opens an hour before the event starts. No-shows are marked after the event.
- **Prices:** an event's price is empty until decided. With ticket options, a guest picks one and the event's price is the lowest of them. Organizers mark who has paid. A Swish number becomes a Swish link with the amount and message filled in.

### Allocation

The organizer picks how spots are given out, per event.

- **First come, first served** (the default): the queue is in order of arrival, except that an order saved by an organizer comes first.
- **Weighted:** reliable users move ahead of unreliable ones who signed up earlier. It works like a grid penalty in motorsport: a user drops a number of places equal to their weight.

```
weight = number of no-shows in a row, counting back from the user's latest finished event
score  = arrival index + weight
```

The queue is sorted by score, lowest first, and ties go to the earliest sign-up. Example: Alice signed up 1st with 1 no-show in a row (score 2), Bob 3rd with a clean record (score 3), so Alice is still promoted first. With 3 no-shows in a row her score is 4 and Bob goes first.

- Each no-show in a row is one place, with no cap. Attending a finished event resets the weight to 0, so users recover by showing up.
- Cancelling, late or not, adds nothing and leaves the streak as it is, since it frees the spot for someone else.

### Check-in

Organizers let guests in by scanning the personal QR code in the Chalmers Studentkår app.

- The code is a JWT with the holder's Chalmers ID (`cid`) and an expiry about a minute ahead. It is signed with HS256, so only the kår can verify it and anyone can make a code with any contents. It only says who someone claims to be: the `cid` must belong to someone with a spot, and the scanner shows the name from our database for the person at the door to compare. The code is not stored.
- The code is dense, and light decoders such as jsQR cannot read it. The browser uses ZXing (`zxing-wasm`), which matters in Safari since it has no `BarcodeDetector`.
- Guests without a `cid` (not logged in since it was added) or without the app are checked in from the participant list.

## Notifications

- Guests get an email when they get a spot (at sign-up or from the queue), when they cancel, and when the event is cancelled.
- **Sign-up reminders** are opt-in per event and can only be turned on before sign-up opens. Since opening happens without any request, the server checks for it once a minute. Each opening is claimed under the event's row lock, so the reminder goes out once, also with several server processes.

## What the web app relies on

Things in today's API that the web app depends on. Changing one means changing the web app too:

- Errors are `{"error": "message"}`: 400 for invalid input, 409 for a change the current state does not allow, 404 for an unknown path and 405 for a wrong method.
- The web app checks for the dev login by a `GET` to its route answering 405, and for Gamma login by its route answering exactly 302 (404 when off).
- Times have no zone and are Swedish local time. Missing values are left out of the JSON.
- The web app's request size limit (`BODY_SIZE_LIMIT`, 3 MB) must stay above the banner limit (2 MB).
