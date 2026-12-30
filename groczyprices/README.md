# Groczy Prices

The prices of the sample products in rupees, for one pack, GST included.

**With an ERP system instead:** it writes a `PriceRow` for each product with `productId`, the currency `INR`, the unit `pieces` and `net = false`. A price names its product by code, so it is valid in both versions of the catalog at once. Then run the job `groczyPublish`, so that the search shows and sorts by the new prices.

**Uninstall:** all prices in rupees of the sample products are removed, also those that somebody changed. A product without a price can't be bought.
