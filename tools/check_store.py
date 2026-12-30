"""Checks Groczy in a running SAP Commerce: search, languages, pictures, pages, and the tax of real carts.

    python3 tools/check_store.py https://localhost:9002

It makes carts of anonymous customers and places no order. For sandbox shops only.
"""
import json
import ssl
import struct
import sys
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from decimal import ROUND_HALF_UP, Decimal

HOST = sys.argv[1].rstrip("/") if len(sys.argv) > 1 else "https://localhost:9002"
SITE = f"{HOST}/occ/v2/groczy"
CONTEXT = ssl.create_default_context()
if urllib.parse.urlsplit(HOST).hostname in ("localhost", "127.0.0.1"):
    CONTEXT.check_hostname, CONTEXT.verify_mode = False, ssl.CERT_NONE
failed = 0


def call(method, path, body=None, **query):
    url = (path if path.startswith("http") else f"{SITE}/{path}") + ("?" + urllib.parse.urlencode(query) if query else "")
    data = None if body is None else json.dumps(body).encode()
    request = urllib.request.Request(url, data, {"Content-Type": "application/json", "Accept": "application/json"}, method=method)
    try:
        with urllib.request.urlopen(request, timeout=30, context=CONTEXT) as answer:
            text = answer.read().decode()
            return json.loads(text) if "json" in answer.headers.get("Content-Type", "") and text else {"type": answer.headers.get("Content-Type"), "text": text}
    except urllib.error.HTTPError as error:
        return {"status": error.code, "text": error.read().decode()[:600]}


def check(what, right, found=""):
    global failed
    failed += not right
    print(("ok    " if right else "WRONG ") + what + ("" if right else f": {found}"))


def tax(gross, rate):
    """The tax inside a price"""
    return (Decimal(gross) * rate / (100 + rate)).quantize(Decimal("0.01"), ROUND_HALF_UP)


def cart(goods, state=None, mode=None):
    guid = call("POST", "users/anonymous/carts", {})["guid"]
    for code, quantity in goods.items():
        added = call("POST", f"users/anonymous/carts/{guid}/entries", {"product": {"code": code}, "quantity": quantity})
        assert added.get("quantityAdded") == quantity, added
    if state:
        email = call("PUT", f"users/anonymous/carts/{guid}/email", None, email="guest@example.com")
        assert "status" not in email, email
        address = call("POST", f"users/anonymous/carts/{guid}/addresses/delivery", {
            "firstName": "Test", "lastName": "Guest", "line1": "Sample Street 1", "town": "Sample Town", "postalCode": "560001",
            "country": {"isocode": "IN"}, "region": {"isocode": state}})
        assert "id" in address, address
    if mode:
        chosen = call("PUT", f"users/anonymous/carts/{guid}/deliverymode", None, deliveryModeId=mode)
        assert "status" not in chosen, chosen
    return guid


def statement(guid):
    return call("GET", f"users/anonymous/carts/{guid}/easy/gst")


# Search, languages, pictures and pages
found = call("GET", "products/search", query="dal", fields="FULL", lang="en")
names = [p["name"] for p in found["products"]]
check("'dal' finds the dals first", all("Dal" in n for n in names[:3]), names[:5])
check("'dal' does not find half of the shop", found["pagination"]["totalResults"] <= 20, found["pagination"]["totalResults"])
hindi = call("GET", "products/search", query="दाल", fields="FULL", lang="hi")
check("the search works in Hindi", all("दाल" in p["name"] for p in hindi["products"][:3]) and hindi["pagination"]["totalResults"] <= 20, hindi["pagination"])
typo = call("GET", "products/search", query="biscuts", fields="FULL", lang="en")
check("a longer word may have a typing error", any("Biscuits" in p["name"] for p in typo["products"]), typo["pagination"])
for word, most in (("water", 5), ("sugar", 8)):
    count = call("GET", "products/search", query=word, lang="en")["pagination"]["totalResults"]
    check(f"'{word}' does not find much else", 1 <= count <= most, count)
everything = call("GET", "products/search", query="", fields="products(code,price(value,currencyIso),stock(stockLevelStatus),images(url)),pagination(totalResults)", pageSize=100)
check("each product has a price in rupees, stock and a picture",
      len(everything["products"]) >= 66 and all(p.get("price", {}).get("currencyIso") == "INR" and p["stock"]["stockLevelStatus"] != "outOfStock" and p.get("images") for p in everything["products"]),
      len(everything["products"]))


def pixels(url):
    """Kind and size of a picture, read from the file itself"""
    with urllib.request.urlopen(HOST + url, timeout=30, context=CONTEXT) as answer:
        data = answer.read()
    if data[:8] == b"\x89PNG\r\n\x1a\n":
        return ("png", *struct.unpack(">II", data[16:24]))
    if data[8:16] == b"WEBPVP8 ":
        return ("webp", *(side & 0x3FFF for side in struct.unpack("<HH", data[26:30])))
    if data[8:16] == b"WEBPVP8X":
        return ("webp", *(1 + int.from_bytes(data[start:start + 3], "little") for start in (24, 27)))
    return ("something else", 0, 0)


SIZES = {"cartIcon": 65, "thumbnail": 96, "product": 300, "zoom": 515}
wanted, urls = [], []
for product in everything["products"]:
    pictures = {i["format"]: i["url"] for i in call("GET", f"products/{product['code']}", fields="images(FULL)").get("images", []) if i["imageType"] == "PRIMARY"}
    wanted += [(product["code"], name, ("png", side, side)) for name, side in SIZES.items()]
    urls += [pictures.get(name) for name in SIZES]
with ThreadPoolExecutor(8) as pool:
    real = list(pool.map(lambda url: url and pixels(url), urls))
wrong = [(w, r) for w, r in zip(wanted, real) if w[2] != r]
check(f"all {len(wanted)} product pictures have the size that they say", not wrong, wrong[:3])
prices = next((f["values"] for f in call("GET", "products/search", query="", fields="facets(FULL)")["facets"] if f["name"] == "Price"), [])
starts = [Decimal(v["name"].lstrip("₹").split("-")[0].rstrip("+")) for v in prices]
check("the price filter goes from cheap to expensive", len(starts) == 5 and starts == sorted(starts), starts)
home = call("GET", "cms/pages", pageType="ContentPage", pageLabelOrId="homepage", fields="FULL", lang="hi")
slots = {s["position"]: [c["uid"] for c in s.get("components", {}).get("component", [])] for s in home.get("contentSlots", {}).get("contentSlot", [])}
check("the start page has its banner, tiles and carousels", slots.get("Section1") and len(slots.get("Section2A", [])) == 4 and slots.get("Section3") and slots.get("Section4"), slots)
banners = [c for s in home.get("contentSlots", {}).get("contentSlot", []) for c in s.get("components", {}).get("component", []) if c.get("typeCode") == "SimpleResponsiveBannerComponent"]
check("the start page has a banner, 8 tiles and 3 promotions", len(banners) == 12, [b["uid"] for b in banners])
for banner in banners:
    screens = banner.get("media", {})
    found = {name: pixels(screens[name]["url"]) for name in ("mobile", "tablet", "desktop", "widescreen") if name in screens}
    check(f"{banner['uid']} has a picture for each screen and a Hindi headline",
          len(found) == 4 and all(kind == "webp" and width >= 400 for kind, width, _ in found.values()) and any("\u0900" <= c <= "\u097f" for c in screens["mobile"].get("altText", "")), found)
carousels = [c for s in home.get("contentSlots", {}).get("contentSlot", []) for c in s.get("components", {}).get("component", []) if c.get("typeCode") == "ProductCarouselComponent"]
check("the carousels show products that can be bought", len(carousels) == 2 and all(call("GET", f"products/{p}").get("code") == p for c in carousels for p in c.get("productCodes", "").split()[:2]) and all(c.get("productCodes") for c in carousels), carousels)
for kind, code in (("ProductPage", "atta-5kg"), ("CategoryPage", "staples")):
    page = call("GET", "cms/pages", pageType=kind, code=code)
    check(f"there is a {kind}", "uid" in page, page)

# Tax. One product of each band; the expected tax is worked out here, not by the shop.
MIXED = {"onion-1kg": 2, "rice-basmati-1kg": 1, "detergent-1kg": 1, "cola-750ml": 3}
GROSS = {0: 84, 5: 135, 18: 125, 40: 120}
# What a storefront needs beside the products
page = call("GET", "cms/pages", pageType="ContentPage", pageLabelOrId="search")
check("the search page has the template that Spartacus lays out", page.get("template") == "SearchResultsListPageTemplate", page.get("template"))
page = json.dumps(call("GET", "cms/pages", pageType="ProductPage", code="atta-5kg"))
check("a product page shows the title and the way back", "BreadcrumbComponent" in page)
for label, component in (("/login/register", "RegisterCustomerWithOTPComponent"), ("/register/verify-token", "VerifyOTPForRegistrationComponent")):
    check(f"{label} asks for the code", component in json.dumps(call("GET", "cms/pages", pageType="ContentPage", pageLabelOrId=label)))
for lang in ("en", "hi"):
    consents = call("GET", "users/anonymous/consenttemplates", lang=lang).get("consentTemplates", [])
    check(f"the newsletter consent has words in {lang}", any(c["id"] == "MARKETING_NEWSLETTER" and c.get("description") for c in consents), consents)
found = call("GET", "products/search", query=":relevance:allCategories:staples", lang="en", fields="breadcrumbs(facetValueName)")
check("the page of a category names it", [b.get("facetValueName") for b in found.get("breadcrumbs", [])] not in ([], ["staples"]), found)
for lang in ("en", "hi"):
    for path, key in (("countries", "countries"), ("countries/IN/regions", "regions"), ("titles", "titles"), ("cardtypes", "cardTypes")):
        choices = call("GET", path, lang=lang, **({"type": "SHIPPING"} if path == "countries" else {})).get(key, [])
        check(f"each choice in {path} has a name in {lang}", choices and all(c.get("name") for c in choices), [c for c in choices if not c.get("name")][:3])
codes = [p["code"] for p in everything["products"]]
details = {}
for start in range(0, len(codes), 50):
    details |= {d["code"]: d for d in call("GET", "easy/product-details", codes=",".join(codes[start:start + 50]), lang="hi", curr="INR").get("products", [])}
prices = {p["code"]: Decimal(str(p["price"]["value"])) for p in everything["products"]}
check("each product has a price per unit, with the unit in Hindi", len(details) == len(codes) and all(any("\u0900" <= c <= "\u097f" for c in d.get("unitPrice", {}).get("unit", "")) for d in details.values()), list(details.items())[:2])
atta = details.get("atta-5kg", {})
check("5 kg of atta cost five times the price of a kilo", Decimal(str(atta.get("unitPrice", {}).get("value", 0))) * 5 == prices["atta-5kg"], atta)
check("eggs are not vegetarian and are an allergen", (details.get("eggs-6", {}).get("diet"), details.get("eggs-6", {}).get("allergens")) == ("nonveg", ["egg"]), details.get("eggs-6"))
check("missing allergens stay missing, and none is none", "allergens" not in details.get("mango-pickle-400g", {"allergens": 0}) and details.get("salt-1kg", {}).get("allergens") == [], details.get("mango-pickle-400g"))
check("soap has no vegetarian mark", "diet" not in details.get("soap-4x100g", {"diet": 0}), details.get("soap-4x100g"))
check("the details of nothing are an error", "products" not in call("GET", "easy/product-details", codes=""))
guid = cart({"atta-5kg": 1}, "IN-KA", "groczy-standard")
form = call("GET", f"users/anonymous/carts/{guid}/payment/sop/request", responseUrl="https://example.com", fields="FULL")
check("the card form knows where to go", str(form.get("postUrl", "")).startswith("http"), form)

answer = statement(cart(MIXED))
bands = {int(Decimal(str(b["rate"]))): b for b in answer.get("bands", [])}
check("a mixed cart has all four bands", sorted(bands) == [0, 5, 18, 40], answer)
for rate, gross in GROSS.items():
    band = bands.get(rate, {})
    check(f"the {rate}% band: {tax(gross, rate)} of {gross}", Decimal(str(band.get("tax", -1))) == tax(gross, rate), band)
check("without an address nobody knows who gets the tax", not any(k in b for b in bands.values() for k in ("cgst", "igst")), bands)

for state, parts in (("IN-KA", {"cgst", "sgst"}), ("IN-MH", {"igst"}), ("IN-CH", {"igst"})):
    guid = cart(MIXED, state, "groczy-express")
    answer = statement(guid)
    total = Decimal(str(call("GET", f"users/anonymous/carts/{guid}", fields="FULL")["totalPriceWithTax"]["value"]))
    bands = answer.get("bands", [])
    check(f"{state}: the delivery of 79 is in the total", total == 84 + 135 + 125 + 120 + 79, total)
    check(f"{state}: the bands add up to the total", sum(Decimal(str(b["gross"])) for b in bands) == total, bands)
    check(f"{state}: taxable value and tax add up in each band", all(Decimal(str(b["taxable"])) + Decimal(str(b["tax"])) == Decimal(str(b["gross"])) for b in bands), bands)
    check(f"{state}: the tax is {' and '.join(sorted(parts))}", all({k for k in b if k.endswith("gst")} == parts and sum(Decimal(str(b[k])) for k in parts) == Decimal(str(b["tax"])) for b in bands), bands)

guid = cart({"atta-5kg": 2}, "IN-KA", "groczy-standard")
check("standard delivery is free from 499", call("GET", f"users/anonymous/carts/{guid}", fields="FULL")["deliveryCost"]["value"] == 0)
guid = cart({"salt-1kg": 1}, "IN-KA", "groczy-standard")
check("and costs 40 below", call("GET", f"users/anonymous/carts/{guid}", fields="FULL")["deliveryCost"]["value"] == 40)

# Delivery slots
slots = f"users/anonymous/carts/{guid}/easy/delivery-slots"
offer = call("GET", slots)
check("standard delivery offers days and times, and has chosen none", offer.get("needed") and offer["days"] and "selected" not in offer, offer)
free = [(day["day"], window["code"]) for day in offer.get("days", []) for window in day["windows"] if window["available"]]
if free:
    day, code = free[-1]
    held = call("PUT", slots, {"code": code, "day": day})
    check("a chosen window is held", held.get("result") == "held" and held["selected"]["day"] == day and held["selected"]["code"] == code, held)
    check("and is there when the customer comes back", call("GET", slots).get("selected", {}).get("code") == code)
    check("a day that is not offered is refused", call("PUT", slots, {"code": code, "day": "2020-01-01"}).get("result") == "closed")
call("PUT", f"users/anonymous/carts/{guid}/deliverymode", None, deliveryModeId="groczy-express")
offer = call("GET", slots)
check("express delivery has its own times, so the choice is open again", offer.get("needed") and "selected" not in offer, offer)

# Substitutes and "buy again"
pair = next((r for r in call("GET", "products/atta-5kg/references", referenceType="SIMILAR", fields="FULL").get("references", []) if r["target"]["code"] == "atta-1kg"), {})
check("five small packs of atta stand in for the big one", pair.get("quantity") == 5, pair)
answer = call("GET", "easy/substitutes", codes=",".join(codes[:50]))
in_stock = {p["code"] for p in everything["products"] if p["stock"]["stockLevelStatus"] != "outOfStock"}
check("nothing is offered for a product that is in stock", "products" in answer and not in_stock & {p["code"] for p in answer["products"]}, answer)
check("substitutes for nothing are an error", "products" not in call("GET", "easy/substitutes", codes=""))
check("a guest has bought nothing", call("GET", "users/anonymous/easy/buy-again") == {"products": []})
check("nobody sees what others have bought", call("GET", "users/current/easy/buy-again").get("status") == 401 and call("GET", "users/guest@example.com/easy/buy-again").get("status") == 401)
for lang, title in (("en", "Buy again"), ("hi", "फिर से खरीदें")):
    page = call("GET", "cms/pages", pageType="ContentPage", pageLabelOrId="/my-account/buy-again", lang=lang)
    check(f"there is a page 'Buy again' in {lang}", page.get("title") == title and "GroczyBuyAgainComponent" in json.dumps(page), page)

print("all right" if not failed else f"{failed} wrong")
sys.exit(bool(failed))
