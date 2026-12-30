# Groczy Paytm

Paytm on the payment page: Paytm's own window with UPI, cards, banks and the wallet. [groczygooglepay](../groczygooglepay/README.md) uses the same contract for its UPI links and QR codes.

## What you need

A merchant account at [Paytm](https://dashboard.paytmpayments.com), with UPI and refunds switched on. Paytm gives you a merchant number and a key, one pair for tests and another one for real payments. Set them in the properties of the server:

```properties
groczypaytm.merchant=
groczypaytm.key=
groczypaytm.website=DEFAULT
groczypaytm.checkout.url=https://secure.paytmpayments.com
groczypaytm.service.url=https://securegw.paytmpayments.in
```

> **Never commit the key.** Who has it can pay back your money. Keep it where the other secrets of the server are.

Without the last three lines, the extension uses Paytm's servers for tests and the website `WEBSTAGING`. While the merchant or the key is missing, customers don't see Paytm.

## Good to know

- Paytm gets the amount, a number for the payment and a number for the customer. No name, no e-mail address, no products.
- Each request is signed with the key. An answer that says "paid" only counts with Paytm's signature, for the right payment, merchant and amount.
- Paying back takes Paytm some time. The shop asks until it is done.
- Paytm's own messages to the shop ("webhook") are not used. The shop asks by itself, so Paytm needs no way into your network.

## Try it without an account

[tools/pretended_paytm.py](../tools/pretended_paytm.py) is a small Paytm on your computer. It says how to set it up. `tools/check_payment.py` then pays in all the ways that can go wrong.

> **Not proven yet:** the real Paytm. All of this follows Paytm's documentation, and was tried with the pretended one only. Before you sell, pay and pay back with your test account, once for each way.

**Uninstall:** [groczygooglepay](../groczygooglepay/README.md) first. Then wait as [groczypay](../groczypay/README.md) says: open payments and money on its way back need this extension.
