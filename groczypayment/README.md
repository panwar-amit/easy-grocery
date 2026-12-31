# Groczy Mock Payment

Lets you try the checkout. It sends the card form to SAP's mock, which accepts each card and charges nobody.

> **Not for a shop that sells.** Replace it by the extension of a payment provider first. Never type a real card number into the mock. For a test, use `4111 1111 1111 1111`.

The browser sends the form straight to SAP Commerce, which must allow the address of the storefront. Both are set for your own computer, in [easy.properties](src/main/resources/easy.properties):

| Property | Value |
|---|---|
| `sop.post.url.groczy` | `https://localhost:9002/acceleratorservices/sop-mock/process` |
| `corsfilter.acceleratorservices.allowedOrigins` | `http://localhost:4200 https://localhost:4200` |

Open `https://localhost:9002` once in your browser and accept its certificate, or the form does not work.

For other addresses, change the file in your own copy (fork) of this repository, and install this extension again. The same lines in `local.properties` or in the Cloud Portal do **not** work: the file replaces them at each start. The second one is for all your sites, so keep the storefronts of the others in it.

For UPI, see [groczygooglepay](../groczygooglepay/README.md) and [groczypaytm](../groczypaytm/README.md). They work beside this one. Cash on delivery does not exist yet.

**Uninstall:** do it before you sell. The card form goes, if the shop has another way to pay online. Then no order comes without real money.
