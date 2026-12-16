"""Run against local, disposable autentigo and recepto instances."""
import json
import os
from urllib.error import HTTPError
from urllib.request import Request, urlopen
from uuid import uuid4

AUTH = int(os.getenv("AUTENTIGO_PORT", "8080"))
APP = int(os.getenv("APP_PORT", "8082"))


def request(path, token=None, method="GET", body=None, expected=200, port=APP):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    data = json.dumps(body).encode() if body is not None else None
    req = Request(f"http://127.0.0.1:{port}/v1/{path}", data, headers, method=method)
    try:
        response = urlopen(req, timeout=15)
    except HTTPError as exc:
        response = exc
    with response:
        if response.status != expected:
            raise RuntimeError(f"{method} {path}: expected {expected}, got {response.status}")
        if expected == 200:
            return json.load(response)


def session():
    user = {"email": f"{uuid4()}@example.com", "password": f"{uuid4()}!Ax4"}
    request("users", method="POST", body=user, port=AUTH)
    return request("sessions", method="POST", body={"basic": user}, port=AUTH)


def main():
    account = session()
    author = account["access_token"]
    viewer = session()["access_token"]
    third = session()["access_token"]
    for key in ("id_token", "refresh_token"):
        request("feed", account[key], expected=401)
    request("feed?limit=0", viewer, expected=400)
    recipe = {"title": "Rice", "ingredients": ["rice", "water"],
              "steps": ["Cook until tender."], "cooking_minutes": 20}
    item = request("recipes", author, "POST", recipe)
    path = "recipes/" + item["id"]
    swipe = path + "/swipe"

    def check(collection, token, visible):
        rows = request(collection, token)["recipes"]
        if sum(row["id"] == item["id"] for row in rows) != int(visible):
            raise AssertionError(collection)

    try:
        check("feed", author, False)
        check("me/recipes", author, True)
        check("feed", viewer, True)
        request(path, viewer, "PUT", recipe, 404)
        request(path, viewer, "DELETE", expected=404)
        request(path, author, "PUT", dict(recipe, title="Boiled rice"))
        request(swipe, author, "PUT", {"direction": "right"}, 404)
        request(swipe, viewer, "PUT", {"direction": "up"}, 400)
        for _ in range(2):
            request(swipe, viewer, "PUT", {"direction": "right"}, 204)
        check("favorites", viewer, True)
        check("favorites", third, False)
        check("feed", viewer, False)
        request(swipe, viewer, "PUT", {"direction": "left"}, 204)
        check("favorites", viewer, False)
        check("feed", viewer, False)
        request(swipe, viewer, "DELETE", expected=204)
        check("feed", viewer, True)
        request(swipe, viewer, "PUT", {"direction": "right"}, 204)
    finally:
        request(path, author, "DELETE", expected=204)
    request(path, viewer, expected=404)
    check("favorites", viewer, False)
    print("autentigo + recepto integration passed")


if __name__ == "__main__":
    main()
