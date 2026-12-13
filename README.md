# FCM Push Relay

An [Openfire](https://igniterealtime.org/projects/openfire/) plugin that implements the
[XEP-0357](https://xmpp.org/extensions/xep-0357.html) Push Notifications "App Server" role, relaying
offline-message wake-up notifications to [Google Firebase Cloud Messaging](https://firebase.google.com/docs/cloud-messaging)
(FCM).

## Integration approach

XEP-0357 splits push notification support into two roles: a client-facing "App Server" that clients
register with (handling `<enable/>`/`<disable/>` over `urn:xmpp:push:0`), and a backend "Push Service"
that actually delivers wake-up notifications to the platform's push infrastructure (FCM, APNs, etc.).
No existing, separable "XEP-0357" plugin for Openfire was found in this ecosystem at the time this
plugin was written, so **this plugin implements both roles itself**: it is at once the client-facing
registration endpoint and the FCM delivery backend. It does not delegate to, or expect the presence of,
any other XEP-0357-related plugin.

Concretely, the plugin:

1. Advertises the `urn:xmpp:push:0` disco#info feature.
2. Handles `<enable/>`/`<disable/>` IQs from local clients, storing a mapping from (owner bare JID,
   push node) to an FCM registration token.
3. Listens for Openfire's `OfflineMessageListener` SPI; whenever a message is stored offline for a user
   with at least one enabled registration, sends a "data message" (no visible text — just a
   `messageCount` and, if known, `lastMessageSender`) to each of that user's registered FCM tokens via
   the FCM HTTP v1 API, authenticated with an administrator-configured Google service-account key.
4. Removes a registration automatically if FCM reports its token as unregistered/not found/invalid.

## Client integration: discovery and registration

A client (e.g. [Wimsy](https://github.com/) or any XEP-0357-aware XMPP client) should:

1. Discover support via disco#info on the server (or the push service JID) and check for the
   `urn:xmpp:push:0` feature.
2. Obtain an FCM registration token for the device/app from the Firebase client SDK. If the
   administrator has enabled "serve public client config" (see below), the client can fetch the
   Sender ID and Web API Key needed to initialize that SDK via a custom IQ (see below) instead of
   having to ship them out-of-band.
3. Send an `<enable/>` IQ to this server (the `jid` attribute should be this server's own domain, or
   any JID local to it; the plugin only needs the request to be local):

   ```xml
   <iq type='set' id='enable1'>
     <enable xmlns='urn:xmpp:push:0' jid='example.com' node='n1-mobile'>
       <x xmlns='jabber:x:data' type='submit'>
         <field var='FORM_TYPE' type='hidden'>
           <value>http://jabber.org/protocol/pubsub#publish-options</value>
         </field>
         <field var='fcm_token'>
           <value>THE-FCM-REGISTRATION-TOKEN</value>
         </field>
       </x>
     </enable>
   </iq>
   ```

   The `node` attribute is an opaque identifier of the client's choosing (e.g. per-device), used later
   to `<disable/>` just that registration. **`fcm_token`** is this plugin's own data-form field
   convention for carrying the FCM registration token — XEP-0357 deliberately leaves the publish-options
   form's fields unspecified for app-server-specific use, and there was no pre-existing "357" plugin in
   this ecosystem whose conventions could be matched instead.

4. To stop receiving push notifications, send a `<disable/>` IQ, with or without `node` (omitting it
   removes every registration owned by that account):

   ```xml
   <iq type='set' id='disable1'>
     <disable xmlns='urn:xmpp:push:0' jid='example.com' node='n1-mobile'/>
   </iq>
   ```

Only requests from JIDs local to this server are accepted; registrations are always stored against the
bare JID of the requester, not an arbitrary JID supplied by the client.

### Optional: public client config discovery

If the administrator has turned on "serve public Firebase client config" (off by default), local
clients may fetch the project's public Sender ID and Web API Key — both needed to initialize a
client-side Firebase SDK, and not secret — via:

```xml
<iq type='get' id='cfg1'>
  <client-config xmlns='urn:xmpp:fcmpush:0:client-config'/>
</iq>
```

```xml
<iq type='result' id='cfg1'>
  <client-config xmlns='urn:xmpp:fcmpush:0:client-config'>
    <sender-id>1234567890</sender-id>
    <web-api-key>AIzaSy...</web-api-key>
  </client-config>
</iq>
```

This never exposes the private service-account key used server-side to authenticate to FCM.

## Admin configuration

In the Admin Console, under *Server > Server Settings > FCM Push Relay Properties*:

| Setting | Required | Description |
|---|---|---|
| Service account key file path | Yes | Absolute path, readable by the Openfire process, to a Google service-account JSON key with the `Firebase Cloud Messaging API` enabled for its project. Keep this file's permissions restrictive; it is a private credential. |
| Firebase/Google Cloud project ID | Yes | The Firebase/GCP project ID that owns the FCM endpoint (`https://fcm.googleapis.com/v1/projects/{project-id}/messages:send`). |
| Serve public Firebase client config to local clients | No (default: off) | When enabled, exposes the two fields below to local clients via the `urn:xmpp:fcmpush:0:client-config` IQ described above. |
| Firebase Sender ID | Only if the above is on | The project's public Sender ID. |
| Firebase Web API Key | Only if the above is on | The project's public Web API Key. |

These settings are stored via Openfire's standard `SystemProperty` framework, so they also take effect
immediately (no restart required) and can be set from the Openfire REST API/`ofProperty` table if
preferred.

## Manual end-to-end verification plan

With a real Firebase test project:

1. Create (or reuse) a Firebase project; enable the Cloud Messaging API; download a service-account
   JSON key with permission to send FCM messages.
2. Configure this plugin's Admin Console page with that key's file path and the project ID.
3. Register a test device/app with the Firebase client SDK to obtain an FCM registration token (e.g.
   using a small test Android/web app, or the Firebase console's "Send test message" token field).
4. From an XMPP client (or a raw XML console such as `xmpp-cli`/Gajim's XML console) connected as a
   local user, send disco#info to the server and confirm `urn:xmpp:push:0` is listed.
5. Send the `<enable/>` IQ shown above with that token, confirm an `iq type='result'` is returned.
6. Send a message to that user from another account while the user is offline (or simply let the
   message queue as offline by not having any active resource bound).
7. Confirm the test device receives a silent FCM data message. Inspect Openfire's log for
   `org.igniterealtime.openfire.fcmpush` entries if it does not arrive; a `401`/`403` usually means a
   problem with the service-account key or its FCM permissions; a `404`showing `UNREGISTERED` means the
   token used was wrong.
8. Send `<disable/>` and confirm a subsequent offline message no longer triggers delivery.

## Development

Build and test with:

```bash
mvn verify
```

This compiles the plugin, compiles its Admin Console JSPs, runs its JUnit 5 test suite (which uses
fakes/mocks for persistence, the Openfire runtime, and the FCM HTTP client — it never calls real FCM
endpoints or requires a running Openfire server), and packages the plugin.

See [`doc/design.md`](doc/design.md) for design decisions, assumptions, scope, and known limitations.

## Reporting Issues

Issues may be reported to the [forums](https://discourse.igniterealtime.org) or via this repo's Github
Issues.
