# Groczy Order E-mail

After an order, the customer gets an e-mail in English or Hindi, whichever they used in the shop: the products with quantities and amounts, the delivery and its time, the address, the total, and the GST in it by rate and as CGST, SGST, UTGST or IGST. Customers with an account also get a link to their order.

It is **not a tax invoice**, and says so.

**You need** a mail server in SAP Commerce (`mail.smtp.server` and the properties beside it). Without one, nothing is sent. The e-mail is then an item of the type `EmailMessage` in Backoffice.

| Property | What it is |
|---|---|
| `groczyordermail.sender` | The sender. Set one of your own; then install this extension again |

**Before you sell,** set `media.folder.email-body.secured=true` in SAP Commerce. SAP keeps an e-mail of more than 4000 characters as a file until it is sent, and without this property anybody who has its address can read it, with the customer's name and address. It is valid for all shops of the installation.

**When it is sent:** once SAP Commerce has accepted the order. An order that its fraud check holds, such as a very large one, gets its e-mail when your staff has released it.

**Change the text:** it is in the renderer templates `groczyOrderConfirmationSubject` and `groczyOrderConfirmationBody`, in Backoffice. An installation overwrites them. `$ctx.groczy` has the data: `code`, `name`, `lines`, `subtotal`, `discount`, `delivery`, `deliveryMode`, `total`, `gst`, `time`, `address` and `url`. Names and addresses are safe to put into HTML already.

**What it expects:** the beans `groczyGstStatement` of [groczygst](../groczygst/README.md) and `groczySlots` of [groczyslots](../groczyslots/README.md). It takes the place of SAP's `emailContextFactory`, which it asks first. The e-mails of other shops stay as they are.

**Uninstall:** the texts and the page go, and SAP's own bean is back. Customers get no e-mail about their orders.
