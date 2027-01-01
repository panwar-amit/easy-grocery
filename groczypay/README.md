# Groczy Online Payment

Customers pay at a payment provider first, and then their order is placed. This extension has the rules that are the same for each provider. The ways to pay come from others: [groczypaytm](../groczypaytm/README.md) and [groczygooglepay](../groczygooglepay/README.md).

## What it takes care of

- **The browser is never believed.** The shop asks the provider if the money has arrived, and compares the amount to the paisa.
- **One cart becomes one order**, however often and on however many nodes somebody asks.
- **Nothing is forgotten.** A payment is saved before the provider hears of it. If the customer closes the page or a server stops, a job asks every five minutes and places the order.
- **No answer is not a "no".** It asks again, up to a week. Then the payment is `UNCLEAR` and staff has to look.
- **Money that can't become an order goes back**, all of it: the cart has changed, something is sold out, the delivery time is gone, or the cart was paid twice.
- **Cancelled orders and returns** are paid back too: the difference for a part, the rest later, and never more than was paid.
- **No order without payment.** SAP's own service refuses it. Only a shop with a card form, such as the mock of [groczypayment](../groczypayment/README.md), also takes orders with a card.

| Property | What it is |
|---|---|
| `groczypay.sites` | The sites with these rules, with a comma between them. `groczy` |

## What staff has to look at

In Backoffice, or with a search:

| Type | State | What to do |
|---|---|---|
| `GroczyPayment` | `UNCLEAR` | The provider names another amount, or gave no clear answer for a week. Look into the provider's dashboard |
| `GroczyPayBack` | `REFUSED` | The provider does not pay back. Its log line has the reason as a code. Set the state to `ASK` to try again, or pay back in the dashboard |
| `GroczyPayBack` | `ASK` for long | Often the merchant's balance is too low |

An order that SAP's fraud check holds is paid already. If staff refuses it, the money goes back by itself, within 30 days after the last change of the order.

## Services

| Service in OCC | What it does |
|---|---|
| `GET /{site}/easy/pay` | The ways to pay, and if there is a form for cards |
| `POST /{site}/users/{user}/carts/{cart}/easy/pay` | Starts. `{"method": "paytm", "amount": 137.00, "device": "android", "terms": true}`, with the total that the customer sees. `device` is `android`, `iphone` or `other` |
| `POST /{site}/easy/pay/result` | `{"payment": "...", "cart": "..."}` from the start. `WAITING`, `FAILED`, `PAYING_BACK`, or `ORDERED` with the order. Ask every three seconds |

The library [@amitpanwar/groczy-pay-sap](https://github.com/panwar-amit/spartacus-libraries/tree/main/projects/groczy-pay) uses them. Whoever has both numbers can see the order for a day, so keep them out of links and logs.

## Another provider

Write an extension with a bean that has `id`, `ready`, `start`, `check`, `payBack` and `checkPayBack`, as `PayMethods.groovy` says, and add it: `addToList('groczyPayMethods.methods', 'yourMethod')`. It needs no class of this extension.

**The classes** in `gensrc` are written by `python3 tools/generate_models.py groczypay` from `easytypes.json`.

**It takes the place of** SAP's step `captureRefundAction`, and passes on all orders that were not paid here.

**Uninstall:** wait until no `GroczyPayment` is `OPEN` or `PAID` and no `GroczyPayBack` is `ASK` or `WAITING`: nobody asks for them any more. Uninstall the ways to pay first. The payments stay.
