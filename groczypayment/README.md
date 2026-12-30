# Groczy Mock Payment

Lets you try the checkout. It sends the card form to SAP's mock, which accepts each card and charges nobody.

> **Not for a shop that sells.** Replace it by the extension of a payment provider first. Never type a real card number into the mock. For a test, use `4111 1111 1111 1111`.

The form goes to the address of the storefront ([groczystorefront](../groczystorefront/README.md)), which must pass `/acceleratorservices` on to SAP Commerce.

UPI and cash on delivery, which many customers in India expect, are not part of it.

**Uninstall:** nobody can pay by card until another extension sets `sop.post.url.groczy`.
