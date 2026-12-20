## Testing

Never write regression tests unless I explicitly request it.

## Server

The Java server in `server/` is being replaced by a Rust server. See `ARCHITECTURE.md`, section "Moving to Rust".

- The Java server only gets fixes: no new features and no schema changes. Follow its rules in `ARCHITECTURE.md`, sections "Package structure" and "Persistence and schema".
- The Rust server keeps the API the web app uses: the same routes, JSON, status codes and cookies.
- Never edit a merged migration. A schema change comes with a new migration in the same PR, named `yyyyMMddHHmmss__description.sql` (UTC).

## Comments

Only write real documentation comments: Javadoc (`/** ... */`) in Java, doc comments (`///` and `//!`) in Rust, JSDoc (`/** ... */`) in TypeScript and in Svelte scripts, and `<!-- @component ... -->` for notes on a Svelte component's markup. No `//`, `/* */` or plain `<!-- -->` comments. Something worth explaining inside a function goes in the doc comment of that function.

Tool directives such as `svelte-ignore`, `eslint-disable-next-line` and Rust attributes such as `#[allow(...)]` are not comments in this sense and stay where they are.
