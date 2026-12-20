## Testing

Never write regression tests unless I explicitly request it.

## Server

The Java server in `server/` is being replaced by a Rust server. See `ARCHITECTURE.md`, section "The server's language".

- The Java server only gets fixes: no new features and no schema changes.
- The Rust server follows Rust's conventions rather than copying the Java server. Where its API differs, the web app is changed to match before the switch.
- When a part of the Rust server is written, move the matching section of `ARCHITECTURE.md` into the doc comments of that code and remove it from the file.
- Never edit a merged migration. A schema change comes with a new migration in the same PR, named `yyyyMMddHHmmss__description.sql` (UTC).

## Comments

Only write real documentation comments: Javadoc (`/** ... */`) in Java, doc comments (`///` and `//!`) in Rust, JSDoc (`/** ... */`) in TypeScript and in Svelte scripts, and `<!-- @component ... -->` for notes on a Svelte component's markup. No `//`, `/* */` or plain `<!-- -->` comments. Something worth explaining inside a function goes in the doc comment of that function.

Tool directives such as `svelte-ignore`, `eslint-disable-next-line` and Rust attributes such as `#[allow(...)]` are not comments in this sense and stay where they are.
