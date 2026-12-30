# Groczy Mock Payment

Lets you try the checkout. It sends the card form to SAP's mock, which accepts each card and charges nobody.

> **Not for a shop that sells.** Replace it by the extension of a payment provider first. Never type a real card number into the mock. For a test, use `4111 1111 1111 1111`.

The form goes to the address of the storefront ([groczystorefront](../groczystorefront/README.md)), which must pass `/acceleratorservices` on to SAP Commerce.

For UPI, see [groczygooglepay](../groczygooglepay/README.md) and [groczypaytm](../groczypaytm/README.md). They work beside this one. Cash on delivery does not exist yet.

**Uninstall:** do it before you sell. The card form goes, if the shop has another way to pay online. Then no order comes without real money.
