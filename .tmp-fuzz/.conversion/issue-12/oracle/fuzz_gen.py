import json
import random

NAMES = ["North", "Café", "日本", " padded ", " ", "　", "﻿", "a\x00b"]
LOCATIONS = ["Town", "District", " ", "\t\n"]


def known_deviation(request, source, target):
    return None


class Generator:
    def __init__(self, seed):
        self.r = random.Random(seed)
        self.ids = [1]

    def body(self):
        choice = self.r.randrange(10)
        if choice == 0:
            return "{bad"
        if choice == 1:
            return "null"
        if choice == 2:
            return "[]"
        if choice == 3:
            return "{}"
        name = json.dumps(self.r.choice(NAMES), ensure_ascii=False)
        location = json.dumps(self.r.choice(LOCATIONS + ["Town"]), ensure_ascii=False)
        return '{"name":' + name + ',"location":' + location + '}'

    def next(self):
        method = self.r.choices(["GET", "POST", "PUT", "DELETE"], [35, 30, 20, 15])[0]
        if method == "POST":
            path = "/stores"
        else:
            record_id = self.r.choice(self.ids + [0, 999, "bad"])
            path = "/stores/" + str(record_id)
            if method == "GET" and self.r.random() < 0.3:
                path += "/products"
        body = self.body() if method in ("POST", "PUT") else None
        content_type = "application/json" if body is not None else None
        if body is not None and self.r.random() < 0.08:
            content_type = self.r.choice([None, "text/plain"])
        return method, path, None if body is None else body.encode(), content_type

    def learn(self, request, status, body):
        method, path = request[:2]
        if method == "POST" and status == 201:
            self.ids.append(body["id"])
        if method == "DELETE" and status == 204:
            record_id = int(path.rsplit("/", 1)[-1])
            if record_id in self.ids:
                self.ids.remove(record_id)
