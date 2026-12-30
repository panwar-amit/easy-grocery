# Groczy Stock

A sample warehouse in Bengaluru, and the stock of the sample products.

**With a warehouse system instead:** it writes a `StockLevel` for each product and warehouse. A stock level names its product by code. Connect your warehouse with the store `groczy`, and give it a point of service with an address and coordinates: SAP Order Management needs them to choose where an order is sent from. The tax uses the state in `groczygst.sellerState`, not that of the warehouse.

The product page shows the stock of the moment. The search shows the stock of the last run of the job `groczyPublish`.

**Uninstall:** the store no longer uses this warehouse. The warehouse and its stock levels stay, because orders use them.
