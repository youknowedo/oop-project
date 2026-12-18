package it.chalmers.commit;

import it.chalmers.commit.controller.AdminController;
import it.chalmers.commit.controller.CurrentUser;
import it.chalmers.commit.controller.DevLoginController;
import it.chalmers.commit.controller.EventController;
import it.chalmers.commit.controller.GammaClient;
import it.chalmers.commit.controller.GammaLoginController;
import it.chalmers.commit.controller.GroupController;
import it.chalmers.commit.controller.HealthController;
import it.chalmers.commit.controller.LogoutController;
import it.chalmers.commit.controller.NewTicketsAnnouncer;
import it.chalmers.commit.controller.OrganizerController;
import it.chalmers.commit.controller.SessionCookies;
import it.chalmers.commit.controller.SignUpController;
import it.chalmers.commit.controller.UserController;
import it.chalmers.commit.controller.http.Router;
import it.chalmers.commit.controller.http.Server;
import it.chalmers.commit.model.Database;
import it.chalmers.commit.model.EventRegistrationHistory;
import it.chalmers.commit.model.Events;
import it.chalmers.commit.model.LoginSessions;
import it.chalmers.commit.model.NotificationSubscriptions;
import it.chalmers.commit.model.RegistrationHistory;
import it.chalmers.commit.model.User;
import it.chalmers.commit.model.Users;
import it.chalmers.commit.model.WeightCalculator;
import it.chalmers.commit.model.Weighted;
import it.chalmers.commit.notification.EmailNotifier;
import it.chalmers.commit.notification.NotificationSystem;
import it.chalmers.commit.notification.SmtpEmailSender;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

/** Starts the server. Settings come from environment variables, see {@link Settings}. */
public class Main {

  /**
   * Logins from an earlier run with the dev login on must not keep working.
   *
   * <p>Event times are Swedish wall-clock times without a zone, so "now" has to be Swedish time
   * too, also when the machine runs on UTC.
   *
   * <p>A single background thread sends emails so requests never wait for the mail server.
   */
  public static void main(String[] args) throws IOException {
    TimeZone.setDefault(TimeZone.getTimeZone("Europe/Stockholm"));
    Settings settings = Settings.fromEnvironment();

    Database database = new Database(settings.dbUrl(), settings.dbUser(), settings.dbPassword());

    Router router = new Router();
    new HealthController().register(router);

    Users users = new Users(database);
    LoginSessions loginSessions = new LoginSessions(database);
    Events events = new Events(database);
    RegistrationHistory history = new EventRegistrationHistory(events);
    events.useAllocationStrategy(new Weighted(new WeightCalculator(history, LocalDateTime::now)));
    SessionCookies cookies = new SessionCookies(loginSessions);
    CurrentUser currentUser = new CurrentUser(cookies);
    new LogoutController(cookies).register(router);

    NotificationSubscriptions subscriptions = new NotificationSubscriptions(database);

    NotificationSystem notifications = new NotificationSystem();
    notifications.addObserver(
        notification ->
            System.out.println(notification.type() + " -> " + notification.recipientUserId()));

    String devStudentEmail = System.getenv("DEV_STUDENT_EMAIL");
    ExecutorService emails =
        Executors.newSingleThreadExecutor(
            task -> {
              Thread thread = new Thread(task, "emails");
              thread.setDaemon(true);
              return thread;
            });

    settings
        .smtp()
        .ifPresent(
            config -> {
              EmailNotifier notifier =
                  new EmailNotifier(
                      new SmtpEmailSender(config),
                      userId -> {
                        if (settings.devLogin()
                            && "student".equals(userId)
                            && devStudentEmail != null
                            && !devStudentEmail.isBlank()) {
                          return Optional.of(devStudentEmail.strip());
                        }
                        return users.find(userId).flatMap(User::getEmail);
                      });
              notifications.addObserver(
                  notification -> emails.execute(() -> notifier.onNotification(notification)));
            });

    ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

    new EventController(currentUser, events, notifications).register(router);
    new OrganizerController(currentUser, events, users).register(router);
    new SignUpController(currentUser, events, notifications).register(router);
    new UserController(currentUser, cookies, users, events, subscriptions).register(router);
    new AdminController(currentUser, events).register(router);

    Optional<GammaClient> gammaClient = settings.gamma().map(GammaClient::new);
    new GroupController(currentUser, users, gammaClient).register(router);
    gammaClient.ifPresentOrElse(
        gamma ->
            new GammaLoginController(gamma, users, cookies, settings.webOrigin()).register(router),
        () ->
            System.out.println(
                "Gamma login is off: set GAMMA_CLIENT_ID and GAMMA_CLIENT_SECRET to turn it on"));

    if (settings.devLogin()) {
      DevLoginController devLogin = new DevLoginController(users, cookies);
      devLogin.addDevUsers();
      devLogin.register(router);
      System.out.println("DEV_LOGIN is on: anyone can log in as a dev user without a password");
    } else {
      loginSessions.endAllFor(DevLoginController.USER_IDS);
    }

    Server server = new Server(settings.port(), router);
    Runtime.getRuntime()
        .addShutdownHook(
            new Thread(
                () -> {
                  server.stop();
                  scheduler.shutdownNow();
                  database.close();
                }));
    server.start();
    new NewTicketsAnnouncer(events, subscriptions, notifications).start(scheduler);
    System.out.println("Listening on http://localhost:" + settings.port());
  }
}
