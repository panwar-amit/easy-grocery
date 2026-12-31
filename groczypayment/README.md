# Groczy Mock Payment

Lets you try the checkout. It sends the card form to SAP's mock, which accepts each card and charges nobody.

> **Not for a shop that sells.** Replace it by the extension of a payment provider first. Never type a real card number into the mock. For a test, use `4111 1111 1111 1111`.

The browser sends the form straight to SAP Commerce, which must allow the address of the storefront. **Set both yourself.** This extension only lists them, in [easy.properties](src/main/resources/easy.properties): a value there would replace yours at each start. On your own computer, add them to `local.properties` and restart:

```properties
sop.post.url.groczy=https://localhost:9002/acceleratorservices/sop-mock/process
corsfilter.acceleratorservices.allowedOrigins=http://localhost:4200 https://localhost:4200
```

Open `https://localhost:9002` once in your browser and accept its certificate, or the form does not work.

In SAP Commerce Cloud, set them in `manifest.json` or in the Cloud Portal, with the address of your API endpoint. The second one is for all your sites, so keep the storefronts of the others in it. The mock itself must be on too: `acceleratorservices.payment.sopmock.enabled=true`.

> **You had an earlier version?** It set both by itself. Add the lines before you update, or the card form stops working.

For UPI, see [groczygooglepay](../groczygooglepay/README.md) and [groczypaytm](../groczypaytm/README.md). They work beside this one. Cash on delivery does not exist yet.

**Uninstall:** do it before you sell. The card form goes, if the shop has another way to pay online. Then no order comes without real money.
