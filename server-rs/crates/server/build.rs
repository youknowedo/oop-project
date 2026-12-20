//! Rebuilds the server when a migration is added or changed, since `sqlx::migrate!` embeds them.

fn main() {
    println!("cargo:rerun-if-changed=../../../server/src/main/resources/db/migration");
}
