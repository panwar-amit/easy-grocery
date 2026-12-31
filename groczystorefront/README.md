# Groczy Storefront Address

One thing: where the storefront runs. SAP Commerce needs it for signing in and for links in e-mails.

| Property | Example |
|---|---|
| `website.groczy.https` | `https://groczy.example` |
| `website.groczy.http` | the same, with HTTPS too |

It is `https://localhost:4200`, for your own computer. For another address:

1. Make your own copy (fork) of this repository, and use it in SAP Commerce.
2. Change both lines in [easy.properties](src/main/resources/easy.properties). The same lines in `local.properties` or in the Cloud Portal do **not** work: this file replaces them at each start.
3. Update the repository, and install this extension and then [groczysignin](../groczysignin/README.md) again. That one keeps a copy in the database.
4. Allow the address for OCC, in the property `corsfilter.commercewebservices.allowedOrigins`. No extension here sets it, so your `local.properties` or the Cloud Portal is the right place. If you use the mock payment, see [groczypayment](../groczypayment/README.md) too.

**Uninstall:** remove the extensions that need it first.
