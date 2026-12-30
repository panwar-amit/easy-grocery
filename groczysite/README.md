# Groczy Site

The site `groczy` and its store: rupees, English and Hindi, prices with tax. It brings two empty catalogs, `groczyProductCatalog` and `groczyContentCatalog`, which other extensions or your integration fill.

- The storefront finds the site by its ID `groczy`, or by an address that starts with `groczy.`.
- Orders use SAP's own processes for orders and returns.
- The payment provider is `Mockup`: **no money moves**. Set `BaseStore.paymentProvider` to a real one before you sell.
- Customers are shared with your other sites. For customers of its own, set `dataIsolationEnabled` of the site before the first one registers.

**Uninstall:** the site is switched off. The store, catalogs and currency stay, because orders and carts use them. A new installation opens the site again.
