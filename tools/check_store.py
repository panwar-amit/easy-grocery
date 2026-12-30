"""Checks Groczy in a running SAP Commerce: search, languages, pictures, pages, and the tax of real carts.

    python3 tools/check_store.py https://localhost:9002

It makes carts of anonymous customers and places no order. For sandbox shops only.
"""
import json
import ssl
import sys
import urllib.error
import urllib.parse
import urllib.request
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
picture = call("GET", HOST + everything["products"][0]["images"][0]["url"])
check("a picture is delivered as a drawing", (picture.get("type") or "").startswith("image/svg+xml"), picture.get("type") or picture)
home = call("GET", "cms/pages", pageType="ContentPage", pageLabelOrId="homepage", fields="FULL", lang="hi")
slots = {s["position"]: [c["uid"] for c in s.get("components", {}).get("component", [])] for s in home.get("contentSlots", {}).get("contentSlot", [])}
check("the start page has its banner, tiles and carousels", slots.get("Section1") and len(slots.get("Section2A", [])) == 4 and slots.get("Section3") and slots.get("Section4"), slots)
carousels = [c for s in home.get("contentSlots", {}).get("contentSlot", []) for c in s.get("components", {}).get("component", []) if c.get("typeCode") == "ProductCarouselComponent"]
check("the carousels show products that can be bought", len(carousels) == 2 and all(call("GET", f"products/{p}").get("code") == p for c in carousels for p in c.get("productCodes", "").split()[:2]) and all(c.get("productCodes") for c in carousels), carousels)
for kind, code in (("ProductPage", "atta-5kg"), ("CategoryPage", "staples")):
    page = call("GET", "cms/pages", pageType=kind, code=code)
    check(f"there is a {kind}", "uid" in page, page)

# Tax. One product of each band; the expected tax is worked out here, not by the shop.
MIXED = {"onion-1kg": 2, "rice-basmati-1kg": 1, "detergent-1kg": 1, "cola-750ml": 3}
GROSS = {0: 84, 5: 135, 18: 125, 40: 120}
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

print("all right" if not failed else f"{failed} wrong")
sys.exit(bool(failed))
