# Groczy Product Details

What a grocery shopper looks for beside name and price. This extension has the fields and the service, and no data. The data can come from a PIM system, from Backoffice, or for a try from [groczysampledetails](../groczysampledetails/README.md).

| Field of a product | Meaning |
|---|---|
| `numberContentUnits`, `contentUnit` | How much is in the pack, such as `0.5` and `groczy-kg`. They are SAP's own fields. The price per unit is worked out from them and the price |
| `groczyDiet` | `veg`, `nonveg` or `vegan`. Empty for what is not food |
| `groczyAllergens` | With commas: `gluten`, `milk`, `egg`, `fish`, `crustacean`, `peanut`, `nuts`, `soy`, `sulphite`. `none` if somebody has checked and there are none |
| `groczyShelfLifeDays` | How many days it keeps after the delivery, at least |

The units are `groczy-kg`, `groczy-l`, `groczy-m` and `groczy-piece`. Any other unit works too; its name is shown.

> **An empty field is not `none`.** The service leaves an empty field out, and the storefront says that the information is missing. Take allergens and the diet from the label of the product.

```
$catalogVersion = catalogVersion(catalog(id), version)[unique = true, default = 'groczyProductCatalog:Staged']

UPDATE Product; code[unique = true]; numberContentUnits; contentUnit(code); groczyDiet; groczyAllergens; groczyShelfLifeDays; $catalogVersion
              ; biscuits-250g      ; 0.25              ; groczy-kg        ; veg       ; gluten,milk    ; 90                 ;
```

Then run the job [groczyPublish](../groczypublish/README.md).

## Service

`GET /occ/v2/{site}/easy/product-details?codes=atta-5kg,eggs-6` answers for 1 to 50 products. It leaves out products that the shop does not sell.

```json
{"products": [{"code": "atta-5kg", "diet": "veg", "allergens": ["gluten"], "shelfLifeDays": 45,
               "unitPrice": {"value": 53.00, "currencyIso": "INR", "unit": "kg"}}]}
```

The price per unit always is for a whole kilo, litre, metre or piece, so that packs can be compared. The Indian rules for the label of a pack ask for a price per gram or millilitre on small packs. This is **not** that declaration.

The storefront shows all of it with the library [groczy-details](https://github.com/panwar-amit/spartacus-libraries/tree/main/projects/groczy-details).

**Uninstall:** the service goes, and the storefront shows nothing more. Units and values stay with the products.
