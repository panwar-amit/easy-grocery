"""Pays in a running SAP Commerce with the pretended Paytm, also in the ways that go wrong.

    GROCZY_PAYTM_KEY=<the key of the shop> python3 tools/check_payment.py https://localhost:9002 [https://localhost:9102]

See pretended_paytm.py for the settings of the shop. It places orders. For sandbox shops only. With two addresses, both nodes are asked.
"""
import json
import os
import ssl
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from itertools import count

import pretended_paytm

HOSTS = [h.rstrip("/") for h in sys.argv[1:]] or ["https://localhost:9002"]
CONTEXT = ssl.create_default_context()
if all(urllib.parse.urlsplit(h).hostname in ("localhost", "127.0.0.1") for h in HOSTS):
    CONTEXT.check_hostname, CONTEXT.verify_mode = False, ssl.CERT_NONE
paytm = pretended_paytm.Paytm(os.environ["GROCZY_PAYTM_KEY"])
turn = count()
failed = 0


def call(method, path, body=None, host=None, **query):
    url = f"{host or HOSTS[next(turn) % len(HOSTS)]}/occ/v2/groczy/{path}" + ("?" + urllib.parse.urlencode(query) if query else "")
    data = None if body is None else json.dumps(body).encode()
    request = urllib.request.Request(url, data, {"Content-Type": "application/json", "Accept": "application/json"}, method=method)
    try:
        with urllib.request.urlopen(request, timeout=60, context=CONTEXT) as answer:
            text = answer.read().decode()
            return json.loads(text) if text else {}
    except urllib.error.HTTPError as error:
        text = error.read().decode()
        return {"status": error.code} | (json.loads(text) if text.startswith("{") else {"text": text[:300]})


def check(what, right, found=""):
    global failed
    failed += not right
    print(("ok    " if right else "WRONG ") + what + ("" if right else f": {found}"), flush=True)


def cart(slot=True):
    """As far as the payment page. Each cart stays on one node, as in a browser."""
    host = HOSTS[next(turn) % len(HOSTS)]
    guid = call("POST", "users/anonymous/carts", {}, host)["guid"]
    at = f"users/anonymous/carts/{guid}"
    call("POST", f"{at}/entries", {"product": {"code": "atta-1kg"}, "quantity": 1}, host)
    call("PUT", f"{at}/email", None, host, email="guest@example.com")
    call("POST", f"{at}/addresses/delivery", {"firstName": "Test", "lastName": "Guest", "line1": "Sample Street 1", "town": "Sample Town",
         "postalCode": "560001", "country": {"isocode": "IN"}, "region": {"isocode": "IN-KA"}}, host)
    call("PUT", f"{at}/deliverymode", None, host, deliveryModeId="groczy-standard")
    if slot:
        days = call("GET", f"{at}/easy/delivery-slots", None, host)["days"]
        # Another cart can take the last place in the meantime, so the next window has its turn
        free = [(d["day"], w["code"]) for d in reversed(days) for w in d["windows"] if w["available"]]
        if not any("status" not in call("PUT", f"{at}/easy/delivery-slots", {"code": window, "day": day}, host) for day, window in free):
            sys.exit("All delivery times are full. Test orders keep their places: cancel some, or try again tomorrow")
    return host, guid, call("GET", at, None, host, fields="FULL")["totalPriceWithTax"]["value"]


def start(host, guid, amount, method="paytm", device="other", terms=True):
    return call("POST", f"users/anonymous/carts/{guid}/easy/pay", {"method": method, "amount": amount, "device": device, "terms": terms}, host)


def result(payment, wanted, seconds=20):
    """Asks as the storefront does, on any node, until it says what is wanted"""
    end = time.time() + seconds
    while True:
        answer = call("POST", "easy/pay/result", {"payment": payment["payment"], "cart": payment["cart"]})
        if answer.get("state") == wanted or time.time() > end:
            return answer
        time.sleep(1)


def paid_back(payment):
    return [float(r["amount"]) for r in list(paytm.refunds.values()) if r["order"] == payment["payment"]]


def normal():
    host, guid, amount = cart()
    p = start(host, guid, amount)
    check("a payment starts, with Paytm's token and without the key", p.get("show") == "paytm" and p.get("token") and paytm.key not in json.dumps(p), p)
    sent = paytm.orders[p["payment"]]["body"]
    check("Paytm gets no e-mail address and no name", "@" not in json.dumps(sent) and set(sent["userInfo"]) == {"custId"}, sent)
    check("nothing is ordered before the money is there", result(p, "WAITING")["state"] == "WAITING")
    placed = call("POST", "users/anonymous/orders", None, host, cartId=guid, termsChecked="true")
    check("SAP's own service refuses an order that is not paid", placed.get("status") == 400, placed)
    paytm.pay(p["payment"])
    with ThreadPoolExecutor(8) as many:
        list(many.map(lambda _: call("POST", "easy/pay/result", {"payment": p["payment"], "cart": p["cart"]}), range(8)))
    done = result(p, "ORDERED")
    codes = {call("POST", "easy/pay/result", {"payment": p["payment"], "cart": p["cart"]}, h)["order"]["code"] for h in HOSTS} if done["state"] == "ORDERED" else set()
    check("the money becomes one order, however many ask, on each node", len(codes) == 1, done)
    check("the order has the paid total and its products", done.get("order", {}).get("totalPriceWithTax", {}).get("value") == amount and done["order"].get("entries"), done)
    check("the cart is gone", call("GET", f"users/anonymous/carts/{guid}", None, host).get("status") in (400, 404))
    check("nobody else can ask", call("POST", "easy/pay/result", {"payment": p["payment"], "cart": "x"}).get("status") == 404)
    print("      order", *codes)


def second_try():
    host, guid, amount = cart()
    first = start(host, guid, amount)
    paytm.pay(first["payment"], "TXN_FAILURE")
    check("a refused payment is told", result(first, "FAILED")["state"] == "FAILED")
    second = start(host, guid, amount, "googlepay")
    check("a computer shows a QR code", second.get("show") == "qr" and second.get("image"), second)
    paytm.pay(second["payment"])
    check("the second try becomes the order", result(second, "ORDERED")["state"] == "ORDERED")
    paytm.pay(first["payment"])
    check("money for the same cart a second time goes back", result(first, "PAYING_BACK").get("code") == "ALREADY_ORDERED" and paid_back(first) == [amount], paid_back(first))


def changed():
    host, guid, amount = cart()
    p = start(host, guid, amount)
    call("POST", f"users/anonymous/carts/{guid}/entries", {"product": {"code": "atta-1kg"}, "quantity": 1}, host)
    paytm.pay(p["payment"])
    after = result(p, "PAYING_BACK")
    check("a cart that changed while it was paid is not ordered, and the money goes back", after.get("code") == "CART_CHANGED" and paid_back(p) == [amount], (after, paid_back(p)))
    check("the customer keeps the cart", call("GET", f"users/anonymous/carts/{guid}", None, host).get("guid") == guid)


def less():
    host, guid, amount = cart()
    p = start(host, guid, amount)
    paytm.pay(p["payment"], amount="1.00")
    check("one rupee is not enough", result(p, "ORDERED", 6)["state"] == "WAITING" and not paid_back(p))


def lost():
    host, guid, amount = cart()
    p = start(host, guid, amount, "googlepay", "android")
    check("an Android phone opens Google Pay", p.get("link", "").startswith("intent://pay?") and "package=com.google.android.apps.nbu.paisa.user" in p["link"], p)
    paytm.pay(p["payment"])
    paytm.lose.append("/v3/order/status")
    answers = [result(p, "ORDERED", 0)["state"], result(p, "ORDERED")["state"]]
    check("a lost answer is not a no, and the order still comes", answers[-1] == "ORDERED" and "FAILED" not in answers, answers)


def refused():
    host, guid, amount = cart(slot=False)
    check("no payment without a delivery time", start(host, guid, amount).get("code") == "CART_CHANGED")
    host, guid, amount = cart()
    check("no payment for another total", start(host, guid, amount - 1).get("code") == "TOTAL_CHANGED")
    check("no payment without the terms", start(host, guid, amount, terms=False).get("code") == "TERMS")
    check("no payment with a method that the shop does not have", start(host, guid, amount, "gold").get("code") == "NO_METHOD")
    phone = start(host, guid, amount, "googlepay", "iphone")
    check("an iPhone opens Google Pay", phone.get("link", "").startswith("gpay://upi/pay?"), phone)


if __name__ == "__main__":
    threading.Thread(target=pretended_paytm.server(paytm).serve_forever, daemon=True).start()
    offered = call("GET", "easy/pay")
    check("the shop offers Paytm and Google Pay", offered.get("methods") == ["paytm", "googlepay"], offered)
    with ThreadPoolExecutor(3) as pool:
        for work in [pool.submit(f) for f in (normal, second_try, changed, less, lost, refused)]:
            work.result()
    sys.exit(f"{failed} wrong" if failed else 0)
