"""Exercise both routed services against the disposable database in CI."""

import base64
import json
import sys
import uuid
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, urlopen


def call(path, method="GET", data=None, token=None, status=200, content_type="application/json"):
    headers = {"Accept": "application/json"}
    if data is not None:
        headers["Content-Type"] = content_type
    if token:
        headers["Authorization"] = f"Bearer {token}"
    body = data if isinstance(data, bytes) else json.dumps(data).encode() if data is not None else None
    request = Request(f"{base}/api{path}", data=body, method=method, headers=headers)
    try:
        response = urlopen(request, timeout=15)
    except HTTPError as error:
        response = error
    with response:
        payload = response.read()
        if response.status != status:
            raise AssertionError(f"{method} {path}: expected HTTP {status}, got {response.status}: {payload[:400]!r}")
        if status < 400 and payload:
            return json.loads(payload)


base = sys.argv[1].rstrip("/")
credentials = dict(line.split("=", 1) for line in Path(sys.argv[2]).read_text().splitlines()
                   if line.startswith(("ADMIN_USERNAME=", "ADMIN_PASSWORD=")))
admin = call("/auth/login", "POST",
             {"username": credentials["ADMIN_USERNAME"], "password": credentials["ADMIN_PASSWORD"]})
assert admin["user"]["role"] == "ADMIN"
admin_token = admin["token"]

suffix = uuid.uuid4().hex[:10]
username = f"smoke-{suffix}"
user = call("/auth/register", "POST", {"username": username, "password": f"Smoke-pass-{suffix}"}, status=201)
user_token = user["token"]
assert call("/users/me", token=user_token)["username"] == username
assert call("/users/profile", token=user_token)["username"] == username
assert isinstance(call("/cart", token=user_token), list)
call("/stats/summary", token=user_token, status=403)
assert "totalOrders" in call("/stats/summary", token=admin_token)
call("/contacts", token=user_token, status=403)

author = call("/authors", "POST", {"name": f"Author {suffix}", "status": "ACTIVE"},
              token=admin_token, status=201)
publisher = call("/publishers", "POST", {"name": f"Publisher {suffix}", "status": "ACTIVE"},
                 token=admin_token, status=201)
category = call("/categories", "POST", {"name": f"Category {suffix}", "slug": f"category-{suffix}", "status": "ACTIVE"},
                token=admin_token, status=201)
book = call("/books", "POST", {"title": f"Book {suffix}", "isbn": suffix, "publicationYear": 2026,
                              "price": 150000, "discountPercent": 0, "stockQuantity": 10, "status": "ACTIVE",
                              "publisherId": publisher["publisherId"], "authorIds": [author["authorId"]],
                              "categoryIds": [category["categoryId"]]}, token=admin_token, status=201)

listing = (f"/books?size=1&authorIds={author['authorId']},99999999"
           f"&categoryIds={category['categoryId']}&publisherId={publisher['publisherId']}&sort=createdAt,desc")
assert call(listing)["content"][0]["bookId"] == book["bookId"]

address = call("/addresses", "POST", {"receiverName": "Smoke Test", "phone": "0900000000",
                                    "province": "Hanoi", "district": "Hoan Kiem", "ward": "Ward 1",
                                    "detailAddress": "1 Test Street"}, token=user_token, status=201)
assert call("/addresses", token=user_token)[0]["addressId"] == address["addressId"]
call("/cart", "POST", {"bookId": book["bookId"], "quantity": 1}, token=user_token, status=201)
order = call("/orders", "POST", {"addressId": address["addressId"], "paymentMethod": "COD"},
             token=user_token, status=201)
assert call("/orders/my", token=user_token)[0]["orderId"] == order["orderId"]
assert len(call("/stats/revenue/last-7-days", token=admin_token)) == 7

assert "content" in call("/banners?size=1")
contact = call("/contacts", "POST", {"fullName": "Smoke Test", "email": f"{username}@example.org",
                                    "subject": f"Smoke {suffix}", "message": "CI test"}, status=201)
assert any(row["contactId"] == contact["contactId"]
           for row in call(f"/contacts?keyword={suffix}", token=admin_token)["content"])

boundary = "lumina-smoke-upload"
png = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMBA6D9Y1sAAAAASUVORK5CYII=")
upload = (f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="smoke.png"\r\n'
          "Content-Type: image/png\r\n\r\n").encode() + png + f"\r\n--{boundary}--\r\n".encode()
banner = call("/banners/upload", "POST", upload, token=admin_token, status=201,
              content_type=f"multipart/form-data; boundary={boundary}")
with urlopen(f"{base}/{banner['image'].lstrip('/')}", timeout=15) as asset:
    assert asset.read() == png

assert "content" in call("/orders?size=1", token=admin_token)
call("/payments/vnpay/create", "POST", {"orderId": 1}, token=user_token, status=400)

print("Integration checks passed for both services.")
