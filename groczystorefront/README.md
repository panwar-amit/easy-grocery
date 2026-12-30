# Groczy Storefront Address

One thing: where the storefront runs. SAP Commerce needs it for signing in, for the payment form and for links in e-mails.

| Property | Example |
|---|---|
| `website.groczy.https` | `https://groczy.example` |
| `website.groczy.http` | the same, with HTTPS too |

Without them it is `http://localhost:4300`, for your own computer. For another address, set both in your `local.properties` or, in SAP Commerce Cloud, in the Cloud Portal, and then install [groczysignin](../groczysignin/README.md) again: it keeps a copy in the database.

**Uninstall:** remove the extensions that need it first.
