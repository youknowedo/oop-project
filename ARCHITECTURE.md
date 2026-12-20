# Architecture

## Overview

Monorepo with two separately built apps:

```
server/   REST backend (Java 17, Maven)
web/      SvelteKit frontend (TypeScript, pnpm)
```

The web app talks to the server over HTTP. The server owns all domain logic and persistence.

## Moving to Rust

> Decided. Nothing of the Rust server exists yet.

The project started as a course project (TDA367), which required Java and a model-heavy MVC. The course is over, so the server is being rewritten in Rust. The tag `java-final` marks the version that was handed in. The rest of this document describes the Java server until the Rust server replaces it.

- **Only the server changes.** The web app stays as it is, and the Rust server keeps the API it uses: the same routes, JSON shapes, status codes, error bodies and cookies (see [API](#api)).
- **Stack:** axum on tokio for HTTP, sqlx with PostgreSQL for database access and migrations, serde for JSON, reqwest for Gamma and lettre for email.
- **Two crates:** `domain` holds the rules (events, registrations, the queue, questions, check-in) and does no I/O. `server` holds HTTP, database access and background jobs. The compiler then enforces what `ArchitectureTests` checks today.
- **The database is kept.** sqlx reads the existing migration files unchanged. A database Flyway has already migrated is adopted once: sqlx records the Flyway migrations as applied without running them. Sessions keep the same cookie and token hash, so nobody is logged out.
- **The Java server is frozen.** It only gets fixes, and the schema does not change until the Rust server has taken over, so either server can run against the same database during the switch.
- **Email goes through an outbox.** Emails are written to a table in the same transaction as the change that causes them, and a worker sends them with retries, instead of an in-memory queue that loses them on a restart.

## Stack

### Server (`server/`)

- Java 17, package `it.chalmers.commit`, built with Maven into one runnable jar (`java -jar target/server.jar`)
- No application framework. HTTP is the JDK's own `com.sun.net.httpserver.HttpServer`, with a small `Router` on top
- Gson for JSON
- Hibernate ORM (without Spring) with PostgreSQL, and Flyway for schema migrations in `src/main/resources/db/migration`. Hibernate only validates the schema, it never changes it
- Settings come from environment variables: `DB_URL`, `DB_USER`, `DB_PASSWORD` (default to a local `oop` database), `PORT` (default 8080), `WEB_ORIGIN` (the web app's origin for CORS, and where the browser lands after logging in, default `http://localhost:5173`), `DEV_LOGIN` (`true` turns on the fake login, off by default) and the Gamma settings (see [Gamma login](#gamma-login))
- All routes live under `/api`, and errors are JSON like `{"error": "message"}`

#### Packages

- `model`: the domain objects and all database access. A `Database` class owns the Hibernate `SessionFactory`, and collection-style classes (for example an `Events` class) use it, so nothing outside the model sees a Hibernate session. The model may use any library but must not depend on `view` or `controller`
- `view`: the JSON representations of the model, so model objects are never sent directly
- `controller`: the HTTP handlers. They parse the request, call the model and answer with a view. The generic HTTP machinery (`Server`, `Router`, `Request`, `Response`, `Json`) is in `controller/http`, and each resource gets its own controller next to it

Dependencies run `controller -> view -> model`. These rules are checked by `ArchitectureTests`.

### Web (`web/`)

- SvelteKit 3 with Svelte 5, built with Vite and served by `adapter-node` (`pnpm build`, then `pnpm start`)
- Tailwind CSS v4 for styling
- shadcn-svelte (style `nova`, neutral base, lucide icons) for UI components, primary color `#09CDDA`
- Import aliases: `#lib` -> `src/lib`, components in `#lib/components`, UI primitives in `#lib/components/ui`
- Geist as the font

## Web-server communication

> Decided. The routing and the single domain are not implemented yet.

Both apps are served on a single domain. The reverse proxy routes by path:

- `/api/**` goes to the server.
- Everything else goes to the SvelteKit web app.

Consequences:

- The server exposes its JSON REST API under `/api`. The web app is the only client.
- The browser calls `/api` directly. It is the same origin, so no CORS setup is needed and the session cookie is sent automatically.
- In local development the two apps are on different ports, so the server allows the `WEB_ORIGIN` origin with credentials, and the web app has to call it with `credentials: 'include'`.
- `/api` is reserved for the server. SvelteKit must not define routes under it, because the proxy would intercept them.
- The server is publicly reachable, but only under `/api`. Every endpoint there requires login unless noted in the [API table](#api).
- SvelteKit `load` functions and form actions may also call the server, over the private network (`API_URL`) and forwarding the user's cookie. So far this is the only way the web app calls it.
- The limit to `/api` is enforced by the routing in Dokploy: only `/api` is forwarded to the server, so nothing else on it is reachable from outside.

## Authentication (Gamma)

> Decided: the server implements the login flow itself, without Spring Security (see below). Sessions, the dev login and the Gamma flow exist. Gamma's groups are shown on the profile page and let their members organize events (see [Groups](#groups)).

Login uses Gamma (the IT section's account system) over OAuth 2.0 authorization code flow.

1. The user clicks "Log in" on the web app and is redirected to Gamma.
2. Gamma redirects back with an authorization code.
3. The code is exchanged for tokens and the user is identified (stable id, name, nick, and membership info if Gamma provides it).
4. The user is stored or updated on our side and gets a session.
5. Later requests from the web app to the server carry that session.

- Decided: the server acts as the OAuth client and owns the whole login flow, using the JDK's `java.net.http.HttpClient` and server-side sessions kept in a cookie. The web app forwards the session cookie to the server.
- Roles (e.g. organizer vs. student) are decided on the server, never trusted from the web app.
- Local development uses a fake login, so the app can run without access to Gamma (see below).
- The web app's `/login` page links to `/api/login/gamma` when the server has Gamma turned on (it checks with a request to that route), and offers the dev login below it. In development the link goes to the API's own port, which works because browsers share cookies between ports.

### Sessions

- A login is a row in `login_sessions`, so it survives a server restart. `LoginSessions` in `model` creates, looks up and ends them. It does not care how the user proved who they are, so Gamma and the dev login start sessions the same way, through `SessionCookies.logIn` in `controller`.
- The browser holds a random token in the `commit_session` cookie. The database stores only its SHA-256 hash.
- A session ends after 7 days, or on `POST /api/logout`. Using it does not extend it.
- The cookie is `HttpOnly`, `SameSite=Lax`, `Path=/` and `Secure`. `Secure` is left out only when the request's host is `localhost`, `127.0.0.1` or `[::1]`, so login works over local http.
- `Lax` keeps other sites from using the cookie in their requests, but not other subdomains of the same domain. TODO(team): add CSRF protection if the app shares a domain with apps we do not trust.

### Gamma login

Gamma at `https://auth.chalmers.it` is an OpenID Connect provider. The server uses the authorization code flow with PKCE (S256), and asks for the scopes `openid profile email`.

- `GET /api/login/gamma` redirects the browser to Gamma. A random `state` and PKCE verifier are kept in the `commit_gamma_login` cookie (`HttpOnly`, `SameSite=Lax`, path `/api/login/gamma`, 10 minutes).
- Gamma redirects back to `GET /api/login/gamma/callback`. The server checks `state` against the cookie, exchanges the code at `/oauth2/token` (client secret sent with HTTP Basic), and reads `/oauth2/userinfo`.
- The user's ID is Gamma's `sub`, which never changes. A user seen for the first time is stored without any authorities (see [Admins and organizers](#admins-and-organizers)). The name is `given_name` and `family_name` (Gamma's `name` claim also holds the nick, so it is only a fallback), and the nick is `nickname` (or `cid`). Every later login stores both from Gamma again. Users cannot change either in the app. The `email` claim is also stored on every login. It is not returned by the API. So is the `cid` claim (the Chalmers ID), which [check-in](#check-in) matches against.
- The address of the profile picture (`picture`) is stored at every login, because it changes when the user changes their picture. The picture itself stays at Gamma, and the browser loads it from there.
- On success the server starts a session as for any login and redirects to `WEB_ORIGIN/`. If the user cancels or Gamma refuses, it redirects to `WEB_ORIGIN/login?gamma=failed`.

Settings:

| Variable | Default | Meaning |
| --- | --- | --- |
| `GAMMA_CLIENT_ID` | none | The client ID of our client in Gamma |
| `GAMMA_CLIENT_SECRET` | none | Its secret. Never commit it |
| `GAMMA_REDIRECT_URI` | `http://localhost:8080/api/login/gamma/callback` | Must exactly match a redirect URI registered for the client. In production `https://<domain>/api/login/gamma/callback` |
| `GAMMA_URL` | `https://auth.chalmers.it` | Gamma's address |
| `GAMMA_API_KEY` | none | The client's API key as `<id>:<token>`, for looking up groups. Never commit it |

Without both `GAMMA_CLIENT_ID` and `GAMMA_CLIENT_SECRET` the Gamma routes do not exist. A client is created in Gamma by someone with access to its client administration. Each redirect URI (local, previews, production) must be registered on it.

### Groups

Gamma has no groups scope or claim, so groups do not come with the login. The server asks Gamma's client API (`/api/client/v1/groups/for/{sub}`, header `Authorization: pre-shared <id>:<token>`) at every Gamma login and on every `GET /api/me/groups`, and stores the names of the super groups (such as `digIT`) in `user_groups`. If Gamma cannot answer at login, the login works and the stored groups are kept. The list is empty without `GAMMA_API_KEY`, for the dev users, and for users who have not approved the client. If Gamma cannot answer, the route returns 502 and the profile page says the groups could not be fetched. Anyone with at least one stored group can create and manage events like an organizer (`User.canOrganize`), whatever their role. Someone who organizes only through their groups has to pick one of them as the event's `organizer` (`User.canOrganizeAs`), while organizers and admins can write anything.

### Admins and organizers

Who is an admin, and who is an organizer without being in a super group, is decided in Gamma with two authorities on our client: `admin` and `organizer`. They can be given to people, super groups or posts. The server asks `/api/client/v1/authorities/for/{sub}` with the same API key as for groups, at every Gamma login and on every `GET /api/me/groups`, and stores the ones it knows in `user_authorities`. So a change in Gamma takes effect the next time the user logs in or opens their profile. If Gamma cannot answer, or there is no `GAMMA_API_KEY`, the stored authorities are kept. The `role` in the API is derived from them: `ADMIN`, `ORGANIZER`, or `STUDENT` for neither.

The API key is made when the client is created in Gamma, by choosing to generate one.

### Privacy notice, consent and deletion of personal data

GDPR does not need consent for everything, so there are two separate things:

- **The privacy notice** says what is stored, who sees it, why and for how long (`/privacy`, public, linked from the footer). A user must have read it before using the app: `users.consented_at` and `users.notice_version` are set when they continue on `/consent`, and are null for everyone who existed before. Raising `PrivacyNotice.VERSION` asks everyone to read it again. This is not consent to processing, which the account and sign-ups do not rely on.
- **The participant list** shows the attendees' nicks to other logged-in users. It is opt-out for all events at once (`users.show_in_participant_lists`, default true), changed on the profile with `PUT /api/me`. Someone who opted out is a row without a nick. Guests who are not logged in see no list, and the queue is never in it.
- **Consent to food preferences**, which can reveal health or religion. It is its own checkbox next to the preferences (profile and sign-up form), stored as `users.food_consented_at`. Without it `User.addFoodPreference` refuses, and `PUT /api/me` with `foodConsent: false` withdraws it and removes the saved preferences.

- `CurrentUser.of` answers 403 for a user who has not accepted the current notice, so every route that needs a login refuses until they do. Only `GET /api/me`, `POST /api/me/consent`, `GET /api/me/data` and `DELETE /api/me` use `CurrentUser.ofUnconsented`. The web app sends such a user to `/consent` from the layout and from `requireUser`.
- Declining the notice means deleting the account (`DELETE /api/me`), which is also what the profile page's "Ta bort kontot" does. `Users.delete` removes, in one transaction, the user's food preferences, login sessions and registrations (a freed spot goes to the next in the queue, through `Event.forget`), and their access as an organizer. Events they created stay, with `events.poster_id` set to null, since others have signed up. An event without a creator is managed by admins and its other organizers.
- The profile page shows `GET /api/me/data`: everything stored about the user, including the email address, which no other route returns.
- TODO(team): the notice names the section as controller but has no contact address and no retention period for inactive accounts yet.

### Dev login

With `DEV_LOGIN=true` the server creates the users `organizer`, `student` and `admin` and accepts `POST /api/dev/login` with `{"userId": "student"}`, which logs the caller in as that user without a password. Only those three users can be chosen.

It is off by default: the endpoint does not exist, no dev users are created, and any sessions of the dev users are ended on start. Users already created stay in the database. Never turn it on for a deployment others can reach.

## Local development and deployment

Requirements: Java 17, Node 24 (see `web/.nvmrc`), pnpm, PostgreSQL.

| Part | Command | Default address |
| --- | --- | --- |
| Database | PostgreSQL with a database named `oop` | `localhost:5432` |
| Server | `cd server && ./mvnw package && DEV_LOGIN=true java -jar target/server.jar` | `localhost:8080` |
| Web | `cd web && pnpm install && pnpm dev` | `localhost:5173` |

- Server DB settings: `DB_URL`, `DB_USER`, `DB_PASSWORD`. The defaults match a local Postgres with user and password `postgres`.
- `./mvnw test` runs the tests. They need no database for now.
- Production web build: `cd web && pnpm build && pnpm start` (runs `node build`, allowing uploads up to 3 MB).
- Production server build: `cd server && ./mvnw package`, then run the jar with the DB variables set.
- Hosted on a Dokploy instance.
- Pull requests with the `preview` label get a preview deployment, built from `preview/Dockerfile`. It runs its own empty PostgreSQL, the server and the web app in one container, with the same `/api` routing as production and `DEV_LOGIN=true`. Every deploy starts from an empty database and applies all migrations, so a PR's new migrations are tried without touching the shared database. After the migrations it loads demo users, events and sign-ups from `preview/seed.sql`. A schema change that breaks the file makes the preview fail to start, so update it in the same PR. Try it locally: `docker build -f preview/Dockerfile -t commit-preview . && docker run --rm -p 3000:3000 commit-preview`.
- CI (GitHub Actions) runs on every PR. Server: `./mvnw verify` (compile, tests including the architecture rules, Spotless formatting). Web: Prettier check, `svelte-check` and build.

## Requirements

User stories live in the GitHub issues. This is the short list they roll up to.

### Required

- Create, read, update and delete events (event CRUD)
- Post events (publish them so users can see them)
- Sign up for an event
- Queueing system: when an event is full, sign-ups join a queue and are promoted when a spot frees up
- Saved food preferences for end users (e.g. vegetarian), reused when signing up
- Login with Gamma
- Notifications and reminders

### Nice to have

- Filter and sort events
- Ticket verification
- Contacting the organizer
- Social credit system
- Stop abuse (limit sign-ups and posting)

## MVC and package structure

> Describes the Java server. The Rust server replaces the packages with two crates (see [Moving to Rust](#moving-to-rust)).

The course required a model-heavy MVC architecture where the model is entirely independent of the view and the controllers. We follow the same split as the course's Maven template: a `model` package that knows nothing about the rest.

| MVC part | Where it lives | Language |
| --- | --- | --- |
| Model | `server`, package `model` | Java |
| Controller | `server`, package `controller` (HTTP handlers) | Java |
| View | `web` (SvelteKit) renders the UI. `server`, package `view`, holds the JSON shapes the API returns | TypeScript / Svelte, Java |

```
server/src/main/java/it/chalmers/commit/
├── model/          Domain classes and rules, and all database access (Database, Hibernate entities).
├── view/           JSON shapes of what the API returns.
└── controller/     HTTP handlers. Translate HTTP to calls on the model.
    └── http/       The HTTP machinery: Server, Router, Request, Response, Json.
server/src/test/java/it/chalmers/commit/
└── ArchitectureTests.java
```

Rules:

- **The model may use any library, but never `view` or `controller`.** Hibernate annotations such as `@Entity` are fine in `model`.
- **Dependencies point inwards.** `controller` depends on `view` and `model`, `view` depends on `model`. `model` depends on neither. `ArchitectureTests` enforces this.
- **The model owns the rules.** Signing up, queueing, promotion, cancelling and status changes are methods on model classes, not logic in controllers or services.
- **Controllers stay thin.** A controller loads model objects through a collection class in `model` (for example `Events`), calls one model method, and returns a `view`.
- **All database access lives in `model`.** A `Database` class owns the Hibernate `SessionFactory`. Controllers and views never import Hibernate, JDBC or Flyway, which `ArchitectureTests` also checks.
- **The model's entities are the database tables.** The model classes carry the Hibernate annotations directly, and there is no separate persistence layer or mapper.

## Domain model

> Draft. Names and fields will change as the code is written.

Everything in this section lives in the `model` package.

```mermaid
classDiagram
    direction LR
    class User {
        -String id
        -String name
        -String nick
        -Set~Authority~ authorities
        -Set~String~ foodPreferences
        -String pictureUrl
    }
    class Event {
        -String id
        -String name
        -String description
        -EventInfo info
        -DateTime date
        -Integer capacity
        -DateTime signUpOpens
        -EventStatus status
        +statusAt(now) EventStatus
        +publishEvent(now)
        +cancelEvent(now)
        +signUp(User, ticketOptionId, answers, now) Registration
        +cancelSignup(User, now)
        +removeGuest(User, now)
        +markNoShow(userId, now)
        +getAttendees() List~Registration~
        +getQueue() List~Registration~
    }
    class Registrations {
        -AllocationStrategy strategy
        +add(User, TicketOption, answers, now) Registration
        +remove(User, now) boolean
        +admitNext() Registration
        +attendees() List~Registration~
        +queue() List~Registration~
    }
    class Registration {
        -String id
        -RegistrationStatus status
        -DateTime createdAt
        -DateTime cancelledAt
    }

    User "1" -- "*" Event : organizes
    User "1" -- "*" Registration : makes
    Event "1" *-- "1" Registrations : owns
    Registrations "1" *-- "*" Registration : contains
```

Enums: `Authority` (ORGANIZER, ADMIN), `EventStatus` (DRAFT, PUBLISHED, CANCELLED, FINISHED), `RegistrationStatus` (ATTENDING, QUEUED, CANCELLED, NO_SHOW).

- **Admins** can do everything an organizer can, and also see, edit, publish, cancel and delete other organizers' events and see who signed up. `Event.isManagedBy` holds the rule. The lifecycle rules apply to them too, so a started or cancelled event cannot be edited. Admin is the `admin` authority in Gamma (see [Admins and organizers](#admins-and-organizers)).
- **An event can have several organizers.** They are users who can organize (the `organizer` or `admin` authority, or a group in Gamma), kept in the `event_organizers` table, and all of them can see the draft, edit, publish, cancel and delete the event and see who signed up. The creator (`events.poster_id`) is always one of them and cannot be removed. Any organizer of the event can add or remove the others. The event's `organizer` text is the label guests see. When it is the name of a group in Gamma, everyone in that group is also an organizer of the event (`Event.isOrganizedBy`). They are not stored in `event_organizers`, so the access follows the stored groups and cannot be removed on the organizers page.
- **EventInfo** holds what an event only shows to guests: summary, category, location, organizing group, price (empty until decided), dress code, whether food is included and optional payment instructions and an optional Swish number (digits only) that the site turns into a Swish link with the amount and message filled in. None of it affects signing up.
- **TicketOption** is one kind of ticket (name and price) that an event can offer. With ticket options, a guest picks one when signing up and the event's price is the lowest of them. Each registration keeps the chosen ticket and whether an organizer has marked it as paid.
- **Event owns its registrations.** An event holds them in a `Registrations` object that it never hands out, so all changes go through the event. Other code asks the event, e.g. `event.signUp(user, ticketOptionId, answers, now)`.
- **Registrations** keeps one list for the event. It rejects duplicates, gives the attendees and the queue as views of the list, and admits from the front of the order its `AllocationStrategy` gives. `Event` decides whether sign-up or cancelling is allowed and how many spots there are.
- **Registration** is one user's sign-up for one event. The attendee list and the queue are both registrations, told apart by `status`.
- **Signing up:** `signUp` checks that the event is published, sign-up has opened and the deadline has not passed, then creates a registration that is `ATTENDING` if there is a free spot and `QUEUED` otherwise.
- **Queue promotion:** when an attending registration is cancelled, or the capacity is raised, the event asks `Registrations` to admit from the front of the queue until the spots are filled. An event without a capacity has no cap: everyone who signs up is admitted, and removing the cap admits the whole queue.
- **Illegal changes are rejected by the model itself**, for example signing up twice or cancelling a sign-up that does not exist.
- **Time is passed in.** Methods that depend on the current time take it as a parameter, so the model never reads the system clock and tests can choose the time. The controllers read the clock and pass it on, also to the views.

There are no repository interfaces: the collection classes `Events` and `Users` load and save through Hibernate directly. The model defines `RegistrationHistory` for the weighted queue (see [Allocation](#allocation-strategy)), and `NotificationObserver` is planned (see [Notifications](#notifications-observer)).

### State machines

Both `Event.status` and `Registration.status` follow fixed transitions. Any other change is rejected by the model.

**Registration**

```mermaid
stateDiagram-v2
    direction LR
    [*] --> QUEUED : event full
    QUEUED --> ATTENDING : promoted
    [*] --> ATTENDING : spot free
    QUEUED --> CANCELLED : leaves queue
    ATTENDING --> CANCELLED : cancels
    ATTENDING --> NO_SHOW : did not show up
    CANCELLED --> [*]
    NO_SHOW --> [*]
```

A registration that is cancelled, or removed by an organizer, is kept as `CANCELLED`. When it was an attending one, the next one in the queue is promoted. `NO_SHOW` is set by the organizer after the event. Deleting an account deletes the user's registrations.

**Event**

```mermaid
stateDiagram-v2
    direction LR
    [*] --> DRAFT
    DRAFT --> PUBLISHED : post
    PUBLISHED --> CANCELLED : cancel
    PUBLISHED --> FINISHED : date passed
    CANCELLED --> [*]
    FINISHED --> [*]
```

`FINISHED` follows from the clock and is not stored: `Event.statusAt(now)` answers `FINISHED` for a published event whose end time has passed, while the column still says `PUBLISHED`. Queries that filter on the status have to compare the end time too.

Editing a published event does not change its status. Only a draft can be deleted. A published event is cancelled instead, and `DELETE /events/{id}` on a non-draft event is rejected.

- Sign-up is only possible while the event is `PUBLISHED` and the current time is after `signUpOpens`. "Open" is not a status of its own, it is derived from the time.
- Cancelling an event closes sign-up and leaves its registrations as they are. Planned, not implemented: cancelling the registrations too and notifying the users.
- A draft is visible only to its organizer and the admins. A published event is visible to anyone, also without login, and stays visible once it is cancelled or finished. `Event.isVisibleTo` holds this rule.
- TODO(team): should finished and cancelled events be archived at some point?

### Allocation (Strategy)

How spots are given out is behind an interface, so the rule can change without touching the rest. The event's `Registrations` holds it as an `AllocationStrategy` object. The organizer picks the rule per event. The choice is stored on the event as an `AllocationMethod`, `FIRST_COME_FIRST_SERVED` unless they choose otherwise. `Main` supplies the `Weighted` strategy through `Events`, and `Event` uses it for events set to `WEIGHTED`.

```mermaid
classDiagram
    class AllocationStrategy {
        <<interface>>
        order(queue) List~Registration~
    }
    class FirstComeFirstServed
    class Weighted
    class WeightCalculator {
        weightOf(user) int
    }
    class RegistrationHistory {
        <<interface>>
        pastRegistrationsOf(user) List~Registration~
    }
    AllocationStrategy <|.. FirstComeFirstServed
    AllocationStrategy <|.. Weighted
    Weighted --> WeightCalculator
    WeightCalculator --> RegistrationHistory
```

- **FirstComeFirstServed:** orders the `QUEUED` registrations by arrival (their ID), except that an order saved by an organizer comes first.
- **Weighted:** a weighted queue. People still join in sign-up order, but each user's weight bumps them down the queue, so reliable users move ahead of unreliable ones who signed up earlier. The strategy returns the queue sorted this way, so a user's queue position and who is promoted next always agree.

**Weight.** It works like a grid penalty in motorsport: a user's weight is a number of places they drop from where they would otherwise start, based on past behaviour. The `WeightCalculator` computes it from the user's past registrations across all events, which it gets through the model-defined `RegistrationHistory` interface (implemented in `model`, see [Persistence and schema](#persistence-and-schema)):

```
weight = number of no-shows in a row, counting back from the user's latest finished event
```

A registration's position in the queue is then:

```
score = arrivalIndex + weight(user)
```

The queue is sorted by `score` (lowest first). Ties go to the earliest sign-up.

Example: Alice signed up 1st but has 1 no-show in a row (weight 1), Bob signed up 3rd with a clean record. Alice's score is 1 + 1 = 2 and Bob's is 3 + 0 = 3, so Alice is still promoted first. With 3 no-shows in a row her score is 4 and Bob goes first.

- A no-show is a registration with status `NO_SHOW`.
- Each no-show in a row is 1 point, with no cap. Attending a finished event (an `ATTENDING` registration the organizer did not mark as a no-show) resets the weight to 0, so users recover by showing up.
- Cancelling, late or not, gives 0 points and leaves the streak unchanged, since it frees the spot for someone else.
- Weight is never stored. It is calculated from the user's past registrations, so it cannot get out of sync. The score is recalculated whenever the queue changes.
- TODO(team): choose the numbers (`noShowWeight`, `lateCancelWeight`, `maxWeight`, cutoff for "late", history window). Decide whether they are global settings or set per event.

### Notifications (Observer)

> Planned. None of this is implemented yet.

The model publishes a message when something happens (sign-up confirmed, promoted from the queue, event changed). Notifiers listen and deliver them. `NotificationSystem` and the `NotificationObserver` interface live in `model`. `EmailNotifier` lives in the `notification` package, so the model never knows how a message is sent.

```mermaid
classDiagram
    class NotificationSystem {
        subscribe(observer)
        publish(message)
    }
    class NotificationObserver {
        <<interface>>
        update(message)
    }
    NotificationSystem o--> NotificationObserver
    NotificationObserver <|.. EmailNotifier
```

- Reminders (e.g. "30 minutes before sign-up opens") are time-based. A scheduler outside the model checks what is due and calls the notification system, so the model stays testable without real time passing.
- TODO(team): decide who gets a reminder, everyone or only users who opted in.

## Persistence and schema

> Proposed. Users, login sessions, events and registrations are stored in the database.

There is one thing to keep in sync: the database schema with the entity classes in `model`.

### Database schema and JPA entities

- **Flyway migrations are the source of truth for the schema.** SQL files in `server/src/main/resources/db/migration/`, one per schema change.
- **Naming: `yyyyMMddHHmmss__description.sql`** (UTC), for example `20261215130000__add_event_location.sql`. The timestamp is the version, so two branches never pick the same one, which a counter did (two `016` files stopped the server from starting). The first 19 migrations keep their old numbers `001` to `019`; they sort before every timestamp. Never edit a migration that has been merged, add a new one instead.
- **Drafting a migration:** change the entity, start the local database, then run `cd server && ./new-migration add_event_location`. It applies the existing migrations to the local database, asks Hibernate what SQL is missing to match the entities, and saves that as a new file named with the current time. Read the file before committing it: Hibernate treats a renamed column as a drop plus an add. Run it against your own local database, not the shared one.
- **Hibernate only validates.** Set `hibernate.hbm2ddl.auto=validate`. The server then refuses to start if an entity and the schema disagree, instead of drifting silently.
- **`update` is not safe.** It never drops or renames columns, so each teammate's local database and the Dokploy database slowly diverge from the entities. It is only acceptable during the first days, before the entities settle.
- **Entity change and migration go in the same PR.** A change to a JPA entity without a migration is incomplete.

### Model classes and entities

- **The model classes are the entities.** `Event`, `User` and the rest carry the Hibernate annotations directly. Entities need a `protected` no-argument constructor and non-final fields, but still have no public setters.
- **Aggregate = `Event` with its `Registration`s.** The aggregate is loaded and saved as a whole, so `Event` can enforce its rules over all its registrations.
- **Database access goes through `Database.inTransaction`.** Collection classes such as `Events` live in `model`. Controllers and views receive domain objects and never use Hibernate sessions.
- **Changes to an event go through `Events.update`** (or `Events.deleteOrCancel`). It locks the event's row until the transaction ends, so changes to the same event run one at a time, also across several server processes, and two people cannot both get the last spot. An event returned by `Events` is a copy: changing it saves nothing.
- **Order of arrival is the registration's ID**, which the database counts up. The queue order therefore survives a restart.
- **Cross-event history lives outside the aggregate.** The `WeightCalculator` in the weighted queue needs a user's past registrations across all events, which is not part of any `Event` aggregate. It gets them through the `RegistrationHistory` interface.
- **Rejected: a separate persistence layer with hand-written entities and mappers.** It keeps the model free of annotations, but doubles the classes. We chose less code over a model with no framework imports.

### Sign-up questions

An organizer can ask their own questions when people sign up (`SignUpQuestion`, table `signup_questions`). The question types are `TEXT`, `SINGLE_CHOICE`, `MULTIPLE_CHOICE` (both with 2 to 20 options) `SCALE` (a whole number from 1 to 5) and `SCRAMBLED` (text of at most 100 characters that the browser lets people build one letter at a time from dropdowns, only for fun), and each question can be required.

- `Event` owns its questions (in order, at most 20) and the rules: `replaceQuestions` sets them all at once, and `signUp` checks the answers against them before the registration is created, so a missing required answer or an answer that is not one of the options rejects the sign-up.
- The questions can only be changed while the event can be edited, and not once anyone has signed up, because the answers belong to the questions. Sending the questions the event already has changes nothing, so the edit form can always send them.
- An answer is stored as one row per chosen value in `signup_answers` (`registration_id`, `question_id`, `value`), so a multiple choice answer has several rows. The answers go away with the registration.
- The API: `PUT /events/{id}/questions` takes `{"questions": [{"prompt", "type", "required", "options"}]}`. `POST /events/{id}/signups` takes an optional `{"answers": [{"questionId", "values": [...]}]}`. Event responses include `questions` (with their `id`).
- `GET /events/{id}/signups` answers with `questions` (the same shape) next to `attendees` and `queue`, and every person in them has `answers`: their values by question ID (`{"12": ["Öl"], "13": ["Helan går", "Spexlåtar"]}`), leaving out questions they did not answer. Anything that exports the list, such as a CSV, should take its columns from `questions` and its cells from `answers`.

### Check-in

Organizers let guests in by scanning the personal QR code in the Chalmers Studentkår app, on `/events/{id}/checkin` in the web app.

- The code is a JWT with the holder's Chalmers ID (`cid`) and an expiry (`exp`) about a minute ahead. It is signed with HS256, so only the kår can verify it, and anyone can make a code with any contents. `KarappCode` reads `cid` and `exp` and nothing else.
- The browser decodes the QR with ZXing (`zxing-wasm`). The code is dense, and lighter JavaScript decoders such as jsQR cannot read it, which matters in Safari since it has no `BarcodeDetector`.
- The code only says who someone claims to be. `Event.checkIn` decides: the `cid` has to belong to someone with a spot in the event. The scanner shows the name from our own database, for the person at the door to compare.
- A check-in is `registrations.checked_in_at`. The status stays `ATTENDING`, so the queue and the weight are unaffected. The scanned code is not stored.
- Scanning is the same check-in as the button in the participant list, and follows the same rules, such as opening an hour before the event starts.
- `users.cid` comes from Gamma at login. Users without one (not logged in since the column was added) and guests without the kårapp are checked in from the participant list.

### Banners

An event can have one banner image, stored in the database (`EventBanner`, table `event_banners`), so production and previews need no file volume and a database backup includes the images.

- The image has its own table and `Event` only holds its ID, so listing events reads no image data. A new upload gets a new ID, which the web app puts in the image URL to get past browser caches.
- JPEG, PNG and WebP up to 2 MB are accepted. The type is read from the file's first bytes. SVG is not accepted, since it can contain scripts.
- Banners can be changed while the event can be edited, and follow its visibility: a draft's banner answers 404 to everyone but its organizer.
- The browser loads the image from `/api` itself, so production needs the `/api` routing.
- The web app's request limit (`BODY_SIZE_LIMIT`) must stay above the banner limit. `pnpm start` and the preview set it to 3M.

## API

> Draft. Paths, methods and rules are a starting point for the team to agree on. All endpoints are under `/api` and require login unless noted.

| Method | Path | Purpose | Who |
| --- | --- | --- | --- |
| POST | `/dev/login` | Log in as a dev user. Only with `DEV_LOGIN=true` | Anyone, no login |
| GET | `/login/gamma` | Start a Gamma login: redirects to Gamma. Only with the Gamma settings | Anyone, no login |
| GET | `/login/gamma/callback` | Where Gamma sends the browser back. Starts the session and redirects to the web app | Anyone, no login |
| GET | `/me/groups` | The user's groups in Gamma | Any user |
| POST | `/logout` | End the session and remove the cookie | Anyone, no login |
| GET | `/events` | List and filter visible events, soonest first | Anyone, no login |
| POST | `/events` | Create an event | Organizer or group member |
| GET | `/events/{id}` | Event details | Anyone, no login |
| PUT | `/events/{id}` | Update an event | Event's organizer or admin |
| POST | `/events/{id}/publish` | Publish a draft | Event's organizer or admin |
| POST | `/events/{id}/close-signup` | Close sign-up now: the deadline becomes now, and an opening time that hasn't come yet is removed | Event's organizer or admin |
| DELETE | `/events/{id}` | Delete a draft event (others are cancelled) | Event's organizer or admin |
| GET | `/events/{id}/banner` | The event's banner image | Anyone, no login |
| PUT | `/events/{id}/banner` | Add or replace the banner. The body is the image file | Event's organizer or admin |
| DELETE | `/events/{id}/banner` | Remove the banner | Event's organizer or admin |
| PUT | `/events/{id}/questions` | Replace the questions asked when people sign up (see [Sign-up questions](#sign-up-questions)) | Event's organizer or admin |
| POST | `/events/{id}/signups` | Sign up for an event, with answers to its questions. Joins the queue if the event is full. `ticketOptionId` is required when the event has ticket options | Any user |
| DELETE | `/events/{id}/signups/me` | Cancel own sign-up. Next in queue is promoted | Signed-up user |
| GET | `/events/{id}/participants` | The attendees' nicks, left out for those who opted out. Hidden rows last, the queue left out | Any user |
| GET | `/events/{id}/signups` | See attendees and queue, with the questions, everyone's answers, tickets and whether they have paid | Event's organizer or admin |
| PUT | `/events/{id}/signups/{userId}/paid` | Mark an attending guest as paid or not paid, body `{"paid"}` | Event's organizer or admin |
| POST | `/events/{id}/check-ins` | Check in the guest a scanned kårapp QR code belongs to, body `{"code"}`. Answers 200 with an `outcome`, also when nobody is let in | Event's organizer or admin |
| GET | `/events/{id}/organizers` | The users who can manage the event | Event's organizer or admin |
| PUT | `/events/{id}/organizers/{userId}` | Let another organizer manage the event. 400 if the user is a student | Event's organizer or admin |
| DELETE | `/events/{id}/organizers/{userId}` | Take the access away. 400 for the creator | Event's organizer or admin |
| GET | `/me` | Current user and saved food preferences (e.g. vegetarian) | Any user, also before consent |
| POST | `/me/consent` | Accept the current privacy notice | Any user, also before consent |
| GET | `/me/data` | Everything stored about the user | Any user, also before consent |
| DELETE | `/me` | Delete the account and the data tied to it, and end the session | Any user, also before consent |
| PUT | `/me` | Update saved information | Any user |
| GET | `/me/events` | List and filter the organizer's own events, including drafts | Organizer |
| GET | `/admin/events` | List and filter every organizer's events, including drafts | Admin |
| GET | `/me/signups` | The user's sign-ups and queue positions | Any user |

Drafts are private to their organizer and the admins. Everyone else's drafts are left out of `/events` (admins list them with `/admin/events`), and for those who may not see a draft every `/events/{id}` route answers 404, the same as for an ID that does not exist. The organizer's own drafts are included in `/events`.

Both event lists accept optional `q`, `category`, `from`, and `to` query parameters. Every word in `q` must occur in the name, description, summary, location, or category label. Matching is case-insensitive. `category` takes an API category code such as `SITTNING`. The start-date bounds use `YYYY-MM-DD` and include both dates in Swedish local time. PostgreSQL applies the filters before loading event registrations.

The routes that work without login treat an unknown or expired session as no login, instead of answering 401, so an old cookie never stops anyone from browsing.

Notifications and reminders are sent by the server and have no endpoints for now. TODO(team): add endpoints if users get to choose notification settings.
