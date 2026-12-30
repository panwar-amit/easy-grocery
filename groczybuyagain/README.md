# Groczy Buy Again

Most people buy the same groceries again and again. This service lists what a customer has bought in this store: first what is in most of their orders, then the newest.

`GET /occ/v2/{site}/users/current/easy/buy-again`

```json
{"products": [{"code": "milk-fresh-500ml", "orders": 5, "last": "2026-12-30T10:15:00Z"}]}
```

- At most 50 products. Those that the shop no longer sells are left out. Those that are sold out are in the list.
- Cancelled orders and lines do not count.
- Only for customers with an account, and only their own orders. For guests the list is empty: all guests are one user in SAP Commerce.
- It is worked out for each request. Nothing new is stored about a customer.

| Property | What it is |
|---|---|
| `groczybuyagain.months` | Older orders do not count. 12 |

The page for it is in [groczybuyagainpage](../groczybuyagainpage/README.md). The storefront shows it with the library [groczy-buy-again](https://github.com/panwar-amit/spartacus-libraries/tree/main/projects/groczy-buy-again).

**Uninstall:** the service goes. There is no data.
