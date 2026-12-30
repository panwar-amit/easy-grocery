# Groczy Google Pay (UPI)

Google Pay as it is in India: an app that pays from a bank account over UPI. It is not the Google Pay for cards that other countries have, and it shares nothing with it.

| Customer | What happens |
|---|---|
| Android phone | A button opens Google Pay with the shop, the amount and the number of the payment filled in |
| iPhone | The same |
| Computer | A QR code to scan. Other apps for UPI can read it too |

**Who checks the payment?** Google does not tell a shop whether somebody has paid. The provider that takes the UPI payment does. This is [groczypaytm](../groczypaytm/README.md): the link and the QR code come from there, and so does the answer. You need no contract with Google, and there is nothing to set here.

**Another provider?** This extension only uses the bean `groczyPaytm` with `ready`, `upiLink`, `upiQr`, `check`, `payBack` and `checkPayBack`. Give another bean with these to `groczyGooglePayMethod`, and Paytm is not needed.

> **Not proven yet:** a real phone and a real Paytm. The link for iPhones (`gpay://upi/pay`) follows Google's example for the web, but Google's guide does not promise it for iPhones. The names of the buttons are plain text, because Google and Paytm have rules for their logos.

**Uninstall:** customers no longer see it. Payments that are open need it: see [groczypay](../groczypay/README.md).
