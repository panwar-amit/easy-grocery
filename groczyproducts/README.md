# Groczy Products

66 sample products in 8 categories, in English and Hindi, each with its HSN code, its GST band and a picture. The names, texts and drawings are made for Groczy; no brand of others is used. No prices and no stock: see [groczyprices](../groczyprices/README.md) and [groczystock](../groczystock/README.md).

**With a PIM system instead:** it writes products to `groczyProductCatalog:Staged` and needs to set

- the unit `pieces`, a category, the names in both languages, and `approvalStatus`,
- `groczyHsn` and the band, see [groczygst](../groczygst/README.md). Without a band a product can't be ordered.

The menu and the tiles of the start page link to the codes of the categories here. Keep them, or change the links in [groczycontent](../groczycontent/README.md). Uninstall [groczyfeatured](../groczyfeatured/README.md) first.

**Uninstall:** the products stay, because carts, orders and wish lists use them. To stop selling them, set their approval status in Backoffice.
