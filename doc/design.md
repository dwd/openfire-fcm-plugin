# FCM Push Relay design

Status: first implementation increment, December 13, 2026.

## Objective and confirmed requirements

Replace the `exampleplugin` scaffold with an Openfire plugin that acts as a
XEP-0357 Push Notifications "App Server", independently implementing both the
client-facing `urn:xmpp:push:0` registration IQs and the backend relay to
Google Firebase Cloud Messaging (FCM). No pre-existing, separable "357" plugin
was found in this Openfire plugin ecosystem to match conventions with, so this
plugin defines its own (documented in `README.md`).

## Decisions

- **Package and main class**: `org.igniterealtime.openfire.fcmpush`,
  `FcmPushPlugin`. Follows the Spiffing plugin's injectable `Runtime`
  interface + package-private test constructor pattern, so plugin lifecycle
  (`initializePlugin`/`destroyPlugin`) can be exercised without a running
  Openfire server.
- **`fcm_token` data-form field**: the FCM registration token is carried as a
  `jabber:x:data` form field named `fcm_token` inside `<enable/>`'s
  publish-options form. XEP-0357 deliberately leaves this form's fields
  app-server-specific, so this is this plugin's own convention.
- **Push node scoping**: registrations are keyed by `(ownerJID, node)`, where
  `ownerJID` is always the bare JID of the authenticated requester (never a
  JID supplied in the request), and `node` is the opaque, client-chosen
  token from `<enable/>`/`<disable/>`. `<disable/>` without `node` removes
  every registration owned by that JID.
- **Only local requesters are served**: both `PushIqHandler` and
  `ClientConfigIqHandler` reject requests whose `from` is not local to this
  server (checked via `XMPPServer.isLocal`, injected as a `Predicate<JID>`).
- **Delivery hook**: `PushNotifier implements OfflineMessageListener`,
  registered with the static `OfflineMessageStrategy.addListener`/
  `removeListener`. `messageBounced` is a no-op (a bounced message was never
  stored, so there is nothing to wake a client up for); `messageStored` looks
  up registrations for the recipient's bare JID and, for each one, sends an
  FCM "data message" (fields: `messageCount` and, if known,
  `lastMessageSender`) via `FcmSender`. The current implementation always
  reports a `messageCount` of `1` for the triggering message rather than an
  actual accumulated offline count, since Openfire's listener fires per
  message, not per batch; tallying a real per-recipient count across the
  listener's lifetime is left as a known limitation (see below).
- **Never breaks the offline-message path**: every call from `PushNotifier`
  into `FcmSender` (and the `OfflineMessageListener` callback as a whole) is
  wrapped in `try`/`catch`, logging at most a warning via slf4j.
- **FCM transport**: `java.net.http.HttpClient` POSTing to
  `https://fcm.googleapis.com/v1/projects/{project-id}/messages:send`,
  authenticated via `com.google.auth:google-auth-library-oauth2-http`'s
  `GoogleCredentials.fromStream(...).createScoped(...)` against the
  admin-configured service-account key file, scoped to
  `https://www.googleapis.com/auth/firebase.messaging`. Request/response
  bodies use `org.json:json` (a lightweight JSON dependency; Openfire's
  `xmppserver` does not transitively provide any JSON library usable here, so
  this was added as a new compile dependency, per the design brief's
  guidance to check first before adding one).
- **Testability of `FcmSender`**: it takes an injectable `HttpClient` and an
  `AccessTokenSupplier` functional interface (production: mints a real
  OAuth2 token from the configured key file; tests: a lambda returning a
  fixed string), so its unit tests never perform real I/O to Google or FCM,
  per `AGENTS.md`.
- **Stale token cleanup**: an FCM HTTP v1 error response is inspected for
  `error.status` of `UNREGISTERED` or `NOT_FOUND` (token no longer valid), or
  `INVALID_ARGUMENT` whose message mentions "token" (malformed/invalid
  token); in all three cases, `PushNotifier` deletes that single
  registration. Other `INVALID_ARGUMENT` causes (e.g. a malformed request
  body, which would indicate a plugin bug rather than a bad token) are left
  alone instead of silently discarding a potentially-still-valid
  registration.
- **Settings storage**: `FcmPushProperties`, via Openfire's `SystemProperty`
  framework, exactly mirroring the Spiffing plugin's `SpiffingProperties`
  idiom, including its in-process override fields. This was necessary
  because `SystemProperty#getValue()`/`#setValue(Object)` silently no-op
  while Openfire considers itself in "setup mode" (no database connection
  provider configured) — which is always true for this plugin's unit tests,
  which run without a live Openfire server or database.
- **Optional public client-config IQ**: `urn:xmpp:fcmpush:0:client-config`,
  gated by the `serveClientConfig` toggle (default off), only ever exposes
  the public Sender ID and Web API Key, never the private service-account
  key used server-side.
- **Persistence**: `TokenStore` interface + `DatabaseTokenStore` JDBC
  implementation, following the exact pattern of the Spiffing plugin's
  `*Store` classes (`DbConnectionManager.getConnection()`/manual
  `PreparedStatement`/`DbConnectionManager.closeConnection`), against a new
  `ofFcmPushToken(ownerJID, node, fcmToken, createdDate)` table with primary
  key `(ownerJID, node)`. SQL schema files exist for hsqldb, mysql,
  postgresql, oracle, sqlserver and db2 under `src/main/database`, each
  registering `ofVersion('fcmpush', 1)`; `plugin.xml` wires this via
  `<databaseKey>fcmpush</databaseKey>`/`<databaseVersion>1</databaseVersion>`,
  matching the Spiffing plugin's own `plugin.xml` convention.

## Test coverage

- `PushIqHandlerTest`: `<enable/>`/`<disable/>` happy paths (store/replace/
  remove-one/remove-all), missing `jid`/`node`/form/`fcm_token` field,
  non-local requester rejection, wrong IQ type (`get` instead of `set`), and
  an unrecognized child element.
- `FcmSenderTest`: mocked `HttpClient` plus a fake access-token supplier,
  covering a successful send, the request URL/Authorization header, the
  `UNREGISTERED`/`NOT_FOUND`/token-`INVALID_ARGUMENT` stale-token paths, a
  non-token `INVALID_ARGUMENT` *not* being treated as stale, an unrecognized
  error status, an `IOException` from the HTTP client, an access-token
  minting failure, and a malformed (non-JSON) error body — all without any
  real network or Google Cloud call.
- `PushNotifierTest`: dispatch to every registration for the recipient,
  no-op when there are no registrations or no project id configured, stale
  token removal exactly on `UNREGISTERED`, retention on `OTHER_ERROR`, and
  that an exception thrown by the (mocked) sender never propagates out of
  `messageStored`.
- `ClientConfigIqHandlerTest`: happy path, disabled-by-default, enabled but
  unconfigured, non-local rejection, wrong IQ type.
- `FcmPushPluginTest`: mirrors `SpiffingPluginTest`'s lifecycle checks —
  idempotent `initializePlugin`/`destroyPlugin`, and successful
  re-initialization after a `destroyPlugin`.
- `DatabaseTokenStore` itself has no dedicated unit test, matching the
  Spiffing plugin's own test suite, which likewise exercises its
  `Database*Store` implementations only indirectly (through in-memory fakes
  implementing the same store interfaces in service-level tests) rather than
  against a real JDBC connection; see "Known limitations" below.

## Known limitations

- `messageCount` sent to FCM is always `1` (per triggering offline message)
  rather than a true count of currently-queued offline messages for that
  user; XEP-0357 only requires "a hint", and this plugin does not currently
  query Openfire's offline message store for an authoritative count at
  delivery time.
- `DatabaseTokenStore` is not covered by a test that exercises a real JDBC
  connection (e.g. an in-memory HSQLDB instance); it is only exercised
  indirectly via `TokenStore`'s interface contract tested against an
  in-memory fake, consistent with how the Spiffing plugin (the pattern this
  plugin's persistence follows) tests its own `Database*Store` classes.
- FCM token rotation is detected only reactively (on the next failed send);
  there is no proactive refresh/validation path.
- `mvn verify` in this sandbox needed internet access to Maven Central for
  `org.json:json` and `com.google.auth:google-auth-library-oauth2-http`, and
  to the `igniterealtime` Archiva repository for the parent POM and
  `xmppserver`; both were reachable when this was last verified, so no
  network-related build gap is currently known.
