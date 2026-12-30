"""A pretended Paytm on this computer, to try payments without an account and without money.

    export GROCZY_PAYTM_KEY=$(openssl rand -hex 8)
    python3 tools/pretended_paytm.py            # http://localhost:9880 shows the payments, with buttons to pay them

The shop needs the same key: groczypaytm.merchant=PRETENDED, groczypaytm.key=<the key>,
groczypaytm.checkout.url and groczypaytm.service.url=http://localhost:9880. Never do this in a shop that sells something.
"""
import base64
import hashlib
import html
import json
import os
import re
import struct
import subprocess
import sys
import threading
import time
import uuid
import zlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

MERCHANT = "PRETENDED"
PORT = 9880
IV = b"@@@@&&&&####$$$$".hex()


def aes(data: bytes, key: str, *mode: str) -> bytes:
    command = ["openssl", "enc", "-aes-128-cbc", *mode, "-K", key.encode().hex(), "-iv", IV]
    return subprocess.run(command, input=data, capture_output=True, check=True).stdout


def sign(text: str, key: str) -> str:
    salt = base64.b64encode(os.urandom(3)).decode()
    return base64.b64encode(aes((hashlib.sha256(f"{text}|{salt}".encode()).hexdigest() + salt).encode(), key)).decode()


def is_signed(text: str, key: str, signature: str) -> bool:
    try:
        found = aes(base64.b64decode(signature), key, "-d").decode()
    except (subprocess.CalledProcessError, ValueError):
        return False
    return found == hashlib.sha256(f"{text}|{found[-4:]}".encode()).hexdigest() + found[-4:]


def picture() -> str:
    """Looks a little like a QR code. No app can read it."""
    size, scale = 29, 8
    dots = hashlib.shake_256(b"groczy").digest(size * size)
    row = lambda y: b"\0" + b"".join((b"\0" if dots[y * size + x] & 1 else b"\xff") * scale for x in range(size))
    raw = b"".join(row(y) * scale for y in range(size))
    part = lambda name, data: struct.pack(">I", len(data)) + name + data + struct.pack(">I", zlib.crc32(name + data))
    head = struct.pack(">IIBBBBB", size * scale, size * scale, 8, 0, 0, 0, 0)
    return base64.b64encode(b"\x89PNG\r\n\x1a\n" + part(b"IHDR", head) + part(b"IDAT", zlib.compress(raw)) + part(b"IEND", b"")).decode()


# The window that Paytm's script opens. Real buttons, so that a test can press them.
SCRIPT = """(function () {
  var config, box;
  function close() { if (box) { box.remove(); box = undefined; } }
  function press(name, status) {
    var b = document.createElement('button');
    b.type = 'button'; b.textContent = name; b.style.cssText = 'display:block;margin:12px 0;padding:12px 24px';
    b.onclick = function () {
      if (!status) { close(); config.handler.notifyMerchant('APP_CLOSED', {}); return; }
      fetch('ADDRESS/test/set', { method: 'POST', body: JSON.stringify({ orderId: config.data.orderId, status: status }) }).then(function () {
        config.handler.transactionStatus({ ORDERID: config.data.orderId, STATUS: status });
      });
    };
    box.append(b);
  }
  window.Paytm = { CheckoutJS: {
    onLoad: function (f) { setTimeout(f, 0); },
    init: function (c) { config = c; return Promise.resolve(); },
    close: close,
    invoke: function () {
      close();
      box = document.createElement('div');
      box.id = 'pretended-paytm';
      box.style.cssText = 'position:fixed;inset:10% 10%;background:#fff;border:4px solid #00baf2;padding:24px;z-index:9999';
      box.append('Pretended Paytm: ' + config.data.amount + ' rupees');
      document.body.append(box);
      press('Pay', 'TXN_SUCCESS'); press('Refuse', 'TXN_FAILURE'); press('Close');
    } } };
})();"""


class Paytm:
    """What the pretended Paytm knows, and how it should misbehave."""

    def __init__(self, key: str):
        self.key = key
        self.orders: dict[str, dict] = {}
        self.refunds: dict[str, dict] = {}
        self.lose: list[str] = []  # the next answers to these steps get lost, after the work is done
        self.refuse_refunds = False
        self.lock = threading.Lock()

    def pay(self, order: str, status: str = "TXN_SUCCESS", amount: str | None = None) -> None:
        self.orders[order].update(status=status, txn=self.orders[order].get("txn") or uuid.uuid4().hex[:20], amount=amount or self.orders[order]["amount"])

    def answer(self, path: str, body: dict, head: dict) -> dict:
        info = lambda status, code, **more: {"resultInfo": {"resultStatus": status, "resultCode": code, "resultMsg": "pretended"}, **more}
        order = self.orders.get(body.get("orderId"))
        if path.endswith("/initiateTransaction") or path.endswith("/qr/create"):
            amount = body["txnAmount"]["value"] if "txnAmount" in body else body["amount"]
            order = self.orders.setdefault(body["orderId"], {"status": "PENDING", "amount": amount, "token": uuid.uuid4().hex, "body": body})
            if path.endswith("create"):
                return info("SUCCESS", "QR_0001", qrCodeId="1", qrData=self.link(body["orderId"], order), image=picture())
            return info("S", "0000", txnToken=order["token"])
        if path.endswith("/processTransaction"):
            if not order or head.get("txnToken") != order["token"]:
                return info("F", "1006")
            return info("S", "0000", deepLinkInfo={"deepLink": self.link(body["orderId"], order), "orderId": body["orderId"]})
        if path == "/v3/order/status":
            if not order:
                return info("NO_RECORD_FOUND", "331")
            code = {"TXN_SUCCESS": "01", "PENDING": "402", "TXN_FAILURE": "227"}[order["status"]]
            return info(order["status"], code, txnId=order.get("txn", ""), orderId=body["orderId"], txnAmount=order["amount"], mid=MERCHANT)
        if path == "/refund/apply":
            before = self.refunds.get(body["refId"])
            if before:
                return info("TXN_FAILURE", "617")
            paid = sum(float(r["amount"]) for r in self.refunds.values() if r["order"] == body["orderId"])
            if self.refuse_refunds or not order or order["status"] != "TXN_SUCCESS" or order["txn"] != body["txnId"] or paid + float(body["refundAmount"]) > float(order["amount"]) + 0.001:
                return info("TXN_FAILURE", "619")
            self.refunds[body["refId"]] = {"order": body["orderId"], "amount": body["refundAmount"], "status": "PENDING"}
            return info("PENDING", "601", refId=body["refId"])
        if path == "/v2/refund/status":
            refund = self.refunds.get(body["refId"])
            if not refund:
                return info("TXN_FAILURE", "631")
            done = refund["status"] == "TXN_SUCCESS"
            return info(refund["status"], "10" if done else "601", refId=body["refId"], orderId=body["orderId"], refundAmount=refund["amount"])
        return info("F", "404")

    @staticmethod
    def link(code: str, order: dict) -> str:
        return f"upi://pay?pa=pretended@example&pn=Groczy&tr={code}&am={order['amount']}&cu=INR"


def server(paytm: Paytm, port: int = PORT) -> ThreadingHTTPServer:
    class Handler(BaseHTTPRequestHandler):
        def do_GET(self):
            path = urlparse(self.path).path
            if path.startswith("/merchantpgpui/checkoutjs/merchants/"):
                return self.send(SCRIPT.replace("ADDRESS", f"http://localhost:{port}"), "text/javascript")
            rows = "".join(
                f"<tr><td>{html.escape(k)}<td>{html.escape(o['amount'])}<td>{o['status']}<td><form method=post action=/test/form>"
                f"<input type=hidden name=orderId value='{html.escape(k)}'><button name=status value=TXN_SUCCESS>Pay</button> "
                "<button name=status value=TXN_FAILURE>Refuse</button></form>" for k, o in reversed(paytm.orders.items()))
            back = "".join(f"<li>{html.escape(r['order'])}: {html.escape(r['amount'])} {r['status']}" for r in paytm.refunds.values())
            self.send(f"<!doctype html><title>Pretended Paytm</title><h1>Pretended Paytm</h1><table>{rows}</table><h2>Paid back</h2><ul>{back}</ul>", "text/html")

        def do_POST(self):
            path, text = urlparse(self.path).path, self.rfile.read(int(self.headers.get("Content-Length", 0))).decode()
            if path.startswith("/test/"):
                values = json.loads(text) if path == "/test/set" else {k: v[0] for k, v in parse_qs(text).items()}
                if values.get("orderId") in paytm.orders and values.get("status") in ("TXN_SUCCESS", "TXN_FAILURE", "PENDING"):
                    paytm.pay(values["orderId"], values["status"])
                return self.send("{}", "application/json") if path == "/test/set" else self.back()
            sent = json.loads(text)
            raw = re.match(r'\{"body":(.*),"head":\{', text)
            with paytm.lock:
                if path.endswith("/processTransaction") or is_signed(raw.group(1) if raw else "", paytm.key, sent["head"].get("signature", "")):
                    body = paytm.answer(path, sent["body"], sent["head"])
                else:
                    body = {"resultInfo": {"resultStatus": "TXN_FAILURE", "resultCode": "330"}}
                if path in paytm.lose:
                    paytm.lose.remove(path)
                    self.close_connection = True
                    return self.connection.close()
            written = json.dumps(body, indent=1)
            self.send('{"head":' + json.dumps({"signature": sign(written, paytm.key)}) + ',"body":' + written + "}", "application/json")

        def back(self):
            self.send_response(303)
            self.send_header("Location", "/")
            self.end_headers()

        def send(self, text: str, kind: str):
            data = text.encode()
            self.send_response(200)
            self.send_header("Content-Type", kind + "; charset=utf-8")
            self.send_header("Content-Length", str(len(data)))
            self.send_header("Access-Control-Allow-Origin", "*")
            self.end_headers()
            self.wfile.write(data)

        def log_message(self, *_):
            pass

    return ThreadingHTTPServer(("127.0.0.1", port), Handler)


if __name__ == "__main__":
    secret = os.environ.get("GROCZY_PAYTM_KEY", "")
    if len(secret) != 16:
        sys.exit("Set GROCZY_PAYTM_KEY to 16 characters, the same as in the shop")
    print(f"Pretended Paytm at http://localhost:{PORT}", time.strftime("%H:%M"), flush=True)
    server(Paytm(secret)).serve_forever()
