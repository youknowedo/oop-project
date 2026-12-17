## Testing

Never write regression tests unless I explicitly request it.

## Architecture rules

See `ARCHITECTURE.md`, sections "MVC and package structure" and "Persistence and schema".

- The classes in `model` are the Hibernate entities and carry the JPA annotations themselves. There is no separate persistence package and there are no mappers.
- `model` may use any library, including Hibernate and JPA, but never imports `view` or `controller`. `view` may depend on `model`, and `controller` on both. `ArchitectureTests` checks this.
- All database access lives in `model`. `view` and `controller` never import Hibernate, JPA, JDBC or Flyway.
- Any schema change comes with a Flyway migration in the same PR, named `yyyyMMddHHmmss__description.sql` (UTC). Draft it with `cd server && ./new-migration <description>` and read it before committing. Never edit a merged migration. Never rely on `ddl-auto=update`.

## Comments

Only write real documentation comments: Javadoc (`/** ... */`) in Java, JSDoc (`/** ... */`) in TypeScript and in Svelte scripts, and `<!-- @component ... -->` for notes on a Svelte component's markup. No `//`, `/* */` or plain `<!-- -->` comments. Something worth explaining inside a method or function goes in the doc comment of that method or function.

Tool directives such as `svelte-ignore` and `eslint-disable-next-line` are not comments in this sense and stay where they are.
