# Groczy Substitutes

If a product is sold out, the shop offers something similar. This extension has the rules and the service, and no data. For a try, [groczysamplesubstitutes](../groczysamplesubstitutes/README.md) has pairs for the sample products.

People choose the pairs, not a computer. A pair is SAP's own product reference of the type `SIMILAR`, so a PIM system or Backoffice can write it:

```
$catalogVersion = catalogVersion(catalog(id), version)[default = 'groczyProductCatalog:Staged']

INSERT_UPDATE ProductReference[parallel = false]; source(code, $catalogVersion)[unique = true]; target(code, $catalogVersion)[unique = true]; quantity; referenceType(code)[unique = true]; preselected; active
; atta-5kg ; atta-1kg ; 5 ; SIMILAR ; false ; true
```

`quantity` says how many packs stand in for one. A pair works in one direction only. After a change, run the job [groczyPublish](../groczypublish/README.md).

## Rules

- At most three, in the order of the product's references. Only products that are approved, have a price and are in stock.
- For a vegetarian product, only a vegetarian or vegan one. For a vegan product, only a vegan one. If nobody has entered the diet of the other product, it is not offered.
- An allergen that the product did not have is named. The customer decides.

Diet and allergens are the fields of [groczydetails](../groczydetails/README.md). They are only as right as what somebody has entered there.

## Service

`GET /occ/v2/{site}/easy/substitutes?codes=chapati-10,atta-5kg` takes 1 to 50 products. Only those that are sold out are in the answer.

```json
{"products": [{"code": "chapati-10", "substitutes": [{"code": "paratha-frozen-5", "quantity": 2, "newAllergens": ["milk"]}]}]}
```

`allergensUnknown` is there if nobody has said which allergens the substitute has.

The storefront shows them with the library [groczy-substitutes](https://github.com/panwar-amit/spartacus-libraries/tree/main/projects/groczy-substitutes).

**Not included:** a substitute that the staff chooses while packing an order. Nothing is replaced after the order is placed.

**Uninstall:** the service goes, and the storefront shows nothing more. The pairs stay with the products.
