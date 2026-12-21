//! Sending a mail over SMTP.

use std::time::Duration;

use anyhow::{Context, bail};
use lettre::message::{Mailbox, header::ContentType};
use lettre::transport::smtp::authentication::Credentials;
use lettre::{AsyncSmtpTransport, AsyncTransport, Message, Tokio1Executor};

/// Where and how to send mail, from the environment. See [`Config::from_env`].
#[derive(Debug, Clone)]
pub struct Config {
    host: String,
    port: u16,
    credentials: Option<Credentials>,
    from: Mailbox,
    starttls: bool,
}

impl Config {
    /// Reads the settings with the names the Java server used. `None` if `SMTP_HOST` is not set,
    /// which turns mail off.
    ///
    /// - `SMTP_HOST`, the mail server.
    /// - `SMTP_FROM`, the sender, required with `SMTP_HOST`.
    /// - `SMTP_PORT`, default 587.
    /// - `SMTP_USERNAME` and `SMTP_PASSWORD`, or `SMTP_APP_PASSWORD` with its spaces removed as
    ///   the password. Both or neither.
    /// - `SMTP_STARTTLS`, `true` (the default) to require an encrypted connection, `false` for a
    ///   plain one, such as a mail catcher in development.
    pub fn from_env(env: impl Fn(&str) -> Option<String>) -> anyhow::Result<Option<Self>> {
        let Some(host) = env("SMTP_HOST") else {
            return Ok(None);
        };
        let from = env("SMTP_FROM").context("SMTP_FROM is required when SMTP_HOST is set")?;
        let from: Mailbox = from.parse().context("SMTP_FROM is not an email address")?;
        let port = env("SMTP_PORT").map_or(Ok(587), |port| port.parse::<u16>());
        let port = port
            .ok()
            .filter(|port| *port > 0)
            .context("SMTP_PORT must be between 1 and 65535")?;
        let username = env("SMTP_USERNAME");
        let password = env("SMTP_PASSWORD")
            .or_else(|| env("SMTP_APP_PASSWORD").map(|password| password.replace(' ', "")));
        let credentials = match (username, password) {
            (Some(username), Some(password)) => Some(Credentials::new(username, password)),
            (None, None) => None,
            _ => bail!("SMTP username and password must be supplied together"),
        };
        let starttls = match env("SMTP_STARTTLS").as_deref() {
            None => true,
            Some(value) if value.eq_ignore_ascii_case("true") => true,
            Some(value) if value.eq_ignore_ascii_case("false") => false,
            Some(_) => bail!("SMTP_STARTTLS must be true or false"),
        };
        Ok(Some(Self {
            host,
            port,
            credentials,
            from,
            starttls,
        }))
    }
}

/// Why a mail was not sent.
#[derive(Debug, thiserror::Error)]
#[error("{message}")]
pub struct SendError {
    message: String,
    /// Whether the server refused it for good, so sending it again would not help.
    pub permanent: bool,
}

/// Sends plain-text mails through one SMTP server, reusing its connections.
pub struct Mailer {
    transport: AsyncSmtpTransport<Tokio1Executor>,
    from: Mailbox,
}

impl Mailer {
    /// Prepares the transport. Nothing connects until the first mail is sent.
    pub fn new(config: Config) -> anyhow::Result<Self> {
        let builder = if config.starttls {
            AsyncSmtpTransport::<Tokio1Executor>::starttls_relay(&config.host)?
        } else {
            AsyncSmtpTransport::<Tokio1Executor>::builder_dangerous(&config.host)
        };
        let builder = builder
            .port(config.port)
            .timeout(Some(Duration::from_secs(10)));
        let transport = match config.credentials {
            Some(credentials) => builder.credentials(credentials),
            None => builder,
        }
        .build();
        Ok(Self {
            transport,
            from: config.from,
        })
    }

    /// Sends one mail with the subject and text to the address.
    pub async fn send(&self, to: &str, subject: &str, body: &str) -> Result<(), SendError> {
        let to: Mailbox = to.parse().map_err(|error| SendError {
            message: format!("Not an email address: {error}"),
            permanent: true,
        })?;
        let message = Message::builder()
            .from(self.from.clone())
            .to(to)
            .subject(subject)
            .header(ContentType::TEXT_PLAIN)
            .body(body.to_owned())
            .map_err(|error| SendError {
                message: error.to_string(),
                permanent: true,
            })?;
        self.transport
            .send(message)
            .await
            .map(|_| ())
            .map_err(|error| SendError {
                message: error.to_string(),
                permanent: error.is_permanent(),
            })
    }
}
