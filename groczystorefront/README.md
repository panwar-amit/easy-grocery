# Groczy Storefront Address

One thing: where the storefront runs. SAP Commerce needs it for signing in and for links in e-mails.

| Property | Example |
|---|---|
| `website.groczy.https` | `https://groczy.example` |
| `website.groczy.http` | the same, with HTTPS too |

**Set both yourself, before you install [groczysignin](../groczysignin/README.md).** This extension only lists them, in [easy.properties](src/main/resources/easy.properties): a value there would replace yours at each start.

- **On your own computer:** in `local.properties`, then restart:

```properties
website.groczy.http=https://localhost:4200
website.groczy.https=https://localhost:4200
```

- **In SAP Commerce Cloud:** in `manifest.json` or in the Cloud Portal, with the address of your endpoint.

After a change, install groczysignin again: it keeps a copy in the database.

Allow the address for OCC too, in the property `corsfilter.commercewebservices.allowedOrigins`. If you use the mock payment, see [groczypayment](../groczypayment/README.md).

> **You had an earlier version?** It set `https://localhost:4200` by itself. Add the lines before you update, or signing in and the links in e-mails stop working.

**Uninstall:** remove the extensions that need it first.
