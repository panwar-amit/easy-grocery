# Groczy Registration

New customers type their name and e-mail address, get a code by e-mail, and choose a password. So nobody can open an account with the address of somebody else. The two pages and the e-mail are in English and Hindi.

**You need** a mail server in SAP Commerce (`mail.smtp.server` and the properties beside it). Without one, no code arrives. On your own computer the e-mail is an item of the type `EmailMessage` in Backoffice, after about 20 seconds.

| Property | What it is |
|---|---|
| `groczyregistration.sender` | The sender. Set one of your own; then install this extension again |
| `otp.customer.registration.token.ttlseconds` | How long the code is valid. From SAP Commerce, 300 |

**Without the code**, for a sandbox only: set `otp.customer.registration.enabled.groczy=false` and uninstall this extension. Spartacus's simple form takes its place.

**Uninstall:** the simple form is on the page. It works only with the property above.
