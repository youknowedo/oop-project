## Testing

Never write regression tests unless I explicitly request it.

## Moving the server to Rust

The course is over, and the Java server in `server/` is being replaced by a Rust server. See `ARCHITECTURE.md`, section "Moving to Rust". The tag `java-final` marks the version that was handed in.

- The Java server only gets fixes until the Rust server takes over. No new features and no schema changes.
- The Rust server must keep the API the web app uses: the same routes, JSON, status codes and cookies.
- The Rust server reads the existing migrations unchanged. Never edit a merged migration.
- A schema change comes with a migration in the same PR, named `yyyyMMddHHmmss__description.sql` (UTC).

## Architecture rules for the Java server

See `ARCHITECTURE.md`, sections "MVC and package structure" and "Persistence and schema".

- The classes in `model` are the Hibernate entities and carry the JPA annotations themselves. There is no separate persistence package and there are no mappers.
- `model` may use any library, including Hibernate and JPA, but never imports `view` or `controller`. `view` may depend on `model`, and `controller` on both. `ArchitectureTests` checks this.
- All database access lives in `model`. `view` and `controller` never import Hibernate, JPA, JDBC or Flyway.
- Never rely on `ddl-auto=update`.

## Comments

Only write real documentation comments: Javadoc (`/** ... */`) in Java, doc comments (`///` and `//!`) in Rust, JSDoc (`/** ... */`) in TypeScript and in Svelte scripts, and `<!-- @component ... -->` for notes on a Svelte component's markup. No `//`, `/* */` or plain `<!-- -->` comments. Something worth explaining inside a function goes in the doc comment of that function.

Tool directives such as `svelte-ignore`, `eslint-disable-next-line` and Rust attributes such as `#[allow(...)]` are not comments in this sense and stay where they are.
