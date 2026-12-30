# Groczy Search

Search with Solr in English and Hindi, filters for category and price (cheapest range first), and sorting by name or price. In the Hindi shop, people search with Hindi words: "आटा", not "atta". It has an index of its own, `groczyIndex`; the other sites are not touched.

Words of five letters or more may have typing errors. Shorter ones must be right: with typing errors allowed, "dal" found half of the shop.

**With another search instead:** uninstall this one. The job `groczyPublish` then only puts the catalogs online.

**Uninstall:** the site has no search until another extension gives it one. Category pages use the search too.
