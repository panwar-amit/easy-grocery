# Groczy GST

The Indian goods and services tax. SAP Commerce calculates the tax with these bands; this extension adds what an Indian invoice needs: the HSN code of each product, and how the tax divides into CGST, SGST or UTGST, and IGST.

## The bands

| Band | Rate | For example |
|---|---|---|
| `gst-0` | 0 % | Fresh fruit and vegetables, fresh and UHT milk, eggs, paneer, roti, salt |
| `gst-5` | 5 % | Packed atta, rice and dal, spices, oil, ghee, tea, namkeen, soap |
| `gst-18` | 18 % | Detergent, dishwash, foil |
| `gst-40` | 40 % | Drinks with added sugar and gas |

They are the bands since 22 September 2025, from the [56th meeting of the GST Council](https://gstcouncil.gov.in/sites/default/files/2025-09/press_release_press_information_bureau_0.pdf). The paper names only the goods that changed. **Have a tax adviser check the band and the HSN code of each product.**

Prices include the tax. A store uses the bands when its tax group is `groczy-gst`.

## Give a product its band

```
$catalogVersion = catalogVersion(catalog(id), version)[unique = true, default = 'groczyProductCatalog:Staged']

UPDATE Product; code[unique = true]; groczyHsn; Europe1PriceFactory_PTG(code); $catalogVersion
              ; atta-5kg           ; 1101     ; gst-5                        ;
```

A product **without a band can't be ordered**: the order is refused, and names the product. Otherwise it would be sold without tax.

## When a rate changes

Don't change the number of a band: carts would change at once, before the day. Give the old rate an end and the new one a start. The products stay as they are.

```
UPDATE TaxRow; tax(code)[unique = true]; pg(code)[unique = true]; ug(code)[unique = true]; dateRange[dateformat = dd.MM.yyyy]
             ; gst-18                  ; gst-18                 ; groczy-gst             ; 22.09.2025,31.03.2027

INSERT_UPDATE Tax; code[unique = true]; value; name[lang = en]
                 ; gst-20             ; 20   ; GST 20 %

INSERT_UPDATE TaxRow; tax(code)[unique = true]; pg(code)[unique = true]; ug(code)[unique = true]; dateRange[dateformat = dd.MM.yyyy]
                    ; gst-20                  ; gst-18                 ; groczy-gst             ; 01.04.2027,31.12.2099
```

The days are those of the server's time zone. An order that is placed keeps its tax.

## Who gets the tax

| The buyer's state | Parts |
|---|---|
| The same as the seller's | CGST and SGST, half each |
| The same, and a union territory without a parliament | CGST and UTGST, half each |
| Another one | IGST |

The state is that of the delivery address. Without one, the parts are left out. If the tax is an odd number of paise, CGST gets the odd one.

The price of delivery and discounts on the whole order are spread over the bands in proportion to the goods, as SAP Commerce does. So the bands always add up to the total.

## Services

| Service | Answers |
|---|---|
| `GET /occ/v2/{site}/users/{userId}/carts/{cartId}/easy/gst` | The statement of a cart |
| `GET /occ/v2/{site}/users/{userId}/orders/{code}/easy/gst` | The statement of an order. A guest needs the GUID of the order |

Each band has `gross`, `taxable`, `tax` and its parts; each of the `goods` has its HSN code and rate. An order keeps the seller's state and the HSN codes that it was placed with.

This is a statement for the buyer, **not a tax invoice**: that needs your GSTIN and a serial number, which this extension does not have.

## Properties

| Property | Meaning |
|---|---|
| `groczygst.sellerState` | The state that the goods are sold from, as a region code. Default `IN-KA` (Karnataka). One for the whole shop, also with several warehouses |

## Uninstall

The services go. The bands, the states and the HSN codes stay, because orders use them. New orders are no longer checked for a missing band.
