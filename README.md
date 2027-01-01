# Groczy: an Indian grocery store for SAP Commerce

A grocery store beside the stores that you have already: prices in rupees with GST, English and Hindi, delivery in India. It is made of small extensions for the [Easy Extension Framework](https://sap.github.io/easy-extension-framework), so you install, change or replace each part in a running system, **without a build or a new deployment**.

| Extension | Brings | Needs | Replace it when |
|---|---|---|---|
| [groczygst](groczygst/README.md) | The GST bands and the tax of each cart and order | | |
| [groczysite](groczysite/README.md) | The site, the store and empty catalogs | `groczygst` | |
| [groczydetails](groczydetails/README.md) | Price per kilo, vegetarian mark, allergens and shelf life | | |
| [groczysampledetails](groczysampledetails/README.md) | Made-up details for the sample products | `groczydetails`, `groczyproducts`, `groczypublish` | A PIM system |
| [groczysubstitutes](groczysubstitutes/README.md) | Something similar for a product that is sold out | `groczydetails` | a recommendation service is used |
| [groczyhindi](groczyhindi/README.md) | Hindi names of states, titles and cards | `groczygst`, `groczysite` | |
| [groczypublish](groczypublish/README.md) | The job that puts catalogs online and builds the search | `groczysite` | |
| [groczyproducts](groczyproducts/README.md) | 66 sample products in 8 categories | `groczypublish` | products come from a PIM system |
| [groczysamplesubstitutes](groczysamplesubstitutes/README.md) | Pairs of sample products that can stand in for each other | `groczyproducts`, `groczypublish` | products come from a PIM system |
| [groczypictures](groczypictures/README.md) | Their pictures, in six sizes | `groczyproducts`, `groczypublish` | you have photos |
| [groczyprices](groczyprices/README.md) | Their prices | `groczypublish` | prices come from an ERP system |
| [groczystock](groczystock/README.md) | A warehouse and their stock | `groczypublish` | stock comes from a warehouse system |
| [groczydelivery](groczydelivery/README.md) | Standard and express delivery | `groczysite` | a carrier decides |
| [groczyslots](groczyslots/README.md) | Choosing a day and a time window, with a limit of orders | | |
| [groczyslottimes](groczyslottimes/README.md) | The windows of both deliveries | `groczydelivery`, `groczyslots` | a carrier has its own times |
| [groczyordermail](groczyordermail/README.md) | The confirmation of an order by e-mail | `groczygst`, `groczyslots`, `groczypublish` | another service sends e-mails |
| [groczysearch](groczysearch/README.md) | Search, filters and sorting with Solr | `groczypublish` | another search is used |
| [groczycontent](groczycontent/README.md) | Pages, menus and texts for a Spartacus storefront | `groczypublish` | |
| [groczybuyagain](groczybuyagain/README.md) | What a customer has bought before | | |
| [groczybuyagainpage](groczybuyagainpage/README.md) | The page "Buy again" and its entry in the menu | `groczybuyagain`, `groczycontent`, `groczypublish` | |
| [groczyfeatured](groczyfeatured/README.md) | Which products the start page shows | `groczycontent`, `groczyproducts` | products come from elsewhere |
| [groczypromotions](groczypromotions/README.md) | The promotion banners of the start page | `groczycontent`, `groczypublish` | a marketing tool brings them |
| [groczyconsents](groczyconsents/README.md) | What customers may agree to, such as news by e-mail | `groczysite` | a consent tool is used |
| [groczystorefront](groczystorefront/README.md) | Where the storefront runs | `groczysite` | |
| [groczyassistant](groczyassistant/README.md) | The shopping assistant in the storefront | `groczysite`, and `agenticshoppingassistant` of [another repository](https://github.com/panwar-amit/intelligent-easy-extensions) | you want no assistant |
| [groczypay](groczypay/README.md) | Online payment: checks it, places the order, pays back | `groczysite` | another checkout takes the money |
| [groczypaytm](groczypaytm/README.md) | Paytm | `groczypay` | you have a contract with another provider |
| [groczygooglepay](groczygooglepay/README.md) | Google Pay over UPI | `groczypay`, `groczypaytm` | |
| [groczypayment](groczypayment/README.md) | SAP's mock payment, to try the checkout | `groczystorefront` | **before you sell:** a payment provider |
| [groczysignin](groczysignin/README.md) | The public client with which customers sign in | `groczystorefront` | customers sign in elsewhere |
| [groczyregistration](groczyregistration/README.md) | Registration with a code by e-mail | `groczycontent`, `groczysignin`, `groczyconsents`, `groczypublish` | customers register elsewhere |

Prices, stock, delivery and search do not need the sample products: they name a product by its code only.

> **This is a sample shop.** Products, prices, stock and the address of the warehouse are invented. The card form is SAP's mock, no money moves. Paytm and Google Pay need your own merchant account and were not tried with a real one yet. Have a tax adviser check the HSN codes and bands before you sell.

## Install

You need SAP Commerce 2211 with the Easy Extension Framework. SAP's sample stores are not needed. Import this ImpEx in the administration console, or create the same entry in Backoffice under Easy Repositories:

```
INSERT_UPDATE EasyGitRepository; code[unique = true] ; name   ; url                                                  ; branch
                               ; easy-grocery        ; Groczy ; https://github.com/panwar-amit/easy-grocery.git ; main
```

[Update the repository](https://sap.github.io/easy-extension-framework/latest/updating-the-repository/). Then [install](https://sap.github.io/easy-extension-framework/latest/installing-an-easy-extension/) the extensions in the order of the table. The framework refuses an extension while one that it needs is missing.

About half a minute after the last one, the shop is online: `https://<server>/occ/v2/groczy/products/search?query=dal`.

In a cluster, one node needs the node group `integration`. Without it the framework skips the ImpEx of an extension. For one node: `cluster.node.groups=integration`.

## The storefront

Its pages are in this repository, its look and its functions are in these [Spartacus libraries](https://github.com/panwar-amit/spartacus-libraries): `@amitpanwar/groczy-theme-sap` (colours and layout), `@amitpanwar/groczy-banners-sap` (tiles and banners), `@amitpanwar/groczy-gst-sap` (the GST statement in cart, checkout and order), `@amitpanwar/groczy-details-sap` (price per kilo, diet and allergens), `@amitpanwar/groczy-slots-sap` (delivery times), `@amitpanwar/groczy-substitutes-sap` (something similar for what is sold out), `@amitpanwar/groczy-buy-again-sap` (what a customer has bought before), `@amitpanwar/groczy-pay-sap` (Paytm and Google Pay) and `@amitpanwar/agentic-shopping-assistant-sap` (the shopping assistant). Each one can be left out or replaced.

## Change or replace one part

- **A new version:** update the repository and install that one extension again. Its data is imported again and overwrites the same items. A *reload* takes the code and properties again, but imports **no data**.
- **An integration instead:** [uninstall](https://sap.github.io/easy-extension-framework/latest/uninstalling-an-easy-extension/) the extension and let your integration write the same items. Each guide says what stays and what the others expect. After a change of products or pages, run the job `groczyPublish`.

## Pictures

All pictures are made from the drawings in `tools/drawings`. After a change of a drawing, `python3 tools/draw_pictures.py` makes the files of all sizes again: six for each product, four for each banner (phone, tablet, computer, wide screen). It needs Google Chrome.

## Build and test

The repository is a Gradle project with the [easy-gradle-plugin](https://plugins.gradle.org/plugin/io.github.yannickrobin.easy-gradle-plugin). You need Java 21 and a local SAP Commerce that is built and has the Easy Extension Framework. Say once where it is, in `~/.gradle/gradle.properties`. **Never commit a key.**

```properties
sap.commerce.easy.platform.home=/path/to/hybris
```

```bash
./gradlew test                                        # the arithmetic of the tax, and the publishing
python3 tools/check_store.py https://localhost:9002   # search, pages and the tax of carts in a running shop
python3 tools/check_payment.py https://localhost:9002 # pays with a pretended Paytm, see tools/pretended_paytm.py
```

The second one makes carts of anonymous customers and places no order. For sandbox shops only.

## Licence

[Apache 2.0](LICENSE)
