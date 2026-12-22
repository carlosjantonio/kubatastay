#!/usr/bin/env python3
"""Fills the test server with sample owners and listings, photos included. Run on the server:

    cd kubatastay/deploy/test && python3 seed.py

It does what a person would do in the app, through the API: each owner signs up, confirms the phone, sends
documents and posts listings with rooms, prices and photos; then the admin approves them. It needs only Python 3
and internet access for the photos. Running it again skips what is already there and finishes what is missing.

The admin's login comes from ADMIN_EMAIL and ADMIN_PASSWORD in .env. If the password was changed in the app since
then, pass the current one: ADMIN_PASSWORD='...' python3 seed.py

If a real email provider is set in Admin > Email, email goes to Mailpit while this runs and the provider is put back
at the end, so nothing is sent to the made-up addresses.

Sample accounts all share one well-known password, so never run this against the real site.
"""
import argparse
import itertools
import json
import os
import random
import re
import signal
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from concurrent.futures import ThreadPoolExecutor
from contextlib import contextmanager
from pathlib import Path

HERE = Path(__file__).resolve().parent
PHOTOS_PER_LISTING = 5

# Owners --------------------------------------------------------------------------------------------------------------

# .test addresses and numbers starting with 900 belong to nobody, so no real person gets a message.
# name, email name, what they rent out, brand used in the titles
OWNERS = [
    ("Domingos Cassule", "domingos.cassule", "HOTEL", "Ondaka"),
    ("Teresa Mbala", "teresa.mbala", "HOTEL", "Kianda Azul"),
    ("Armando Chilombo", "armando.chilombo", "HOTEL", "Mulemba Real"),
    ("Isabel Quissanga", "isabel.quissanga", "HOTEL", "Sol do Kwanza"),
    ("Fernando Tchipilica", "fernando.tchipilica", "HOTEL", "Embondeiro"),
    ("Luzia Capemba", "luzia.capemba", "HOTEL", "Acácia Rubra"),
    ("Paulo Ndongala", "paulo.ndongala", "HOTEL", "Tchitundo"),
    ("Marta Sapalo", "marta.sapalo", "HOTEL", "Onjango"),
    ("Joaquim Kalunga", "joaquim.kalunga", "HOME", None),
    ("Ana Bela Muhongo", "anabela.muhongo", "HOME", None),
    ("Edson Cativa", "edson.cativa", "HOME", None),
    ("Rosa Tchilumba", "rosa.tchilumba", "HOME", None),
    ("Mário Kassoma", "mario.kassoma", "HOME", None),
    ("Celeste Ngunza", "celeste.ngunza", "HOME", None),
    ("Adilson Bumba", "adilson.bumba", "HOME", None),
    ("Helena Catumbela", "helena.catumbela", "HOME", None),
    ("Manuel Sachipengo", "manuel.sachipengo", "GUESTHOUSE", "Sachipengo"),
    ("Conceição Lukamba", "conceicao.lukamba", "GUESTHOUSE", "Tia São"),
    ("Bernardo Kiala", "bernardo.kiala", "GUESTHOUSE", "Kiala"),
    ("Esperança Tomás", "esperanca.tomas", "GUESTHOUSE", "Esperança"),
    ("Zeferino Hossi", "zeferino.hossi", "GUESTHOUSE", "Hossi"),
    ("Graça Panzo", "graca.panzo", "GUESTHOUSE", "Avó Graça"),
    ("Osvaldo Kapitango", "osvaldo.kapitango", "GUESTHOUSE", "Kapitango"),
    ("Joana Futi", "joana.futi", "GUESTHOUSE", "Futi"),
]
LISTINGS_PER_OWNER = {"HOTEL": 5, "HOME": 6, "GUESTHOUSE": 5}
EMAIL_DOMAIN = "kubata.test"

# Places --------------------------------------------------------------------------------------------------------------

# province, city, neighbourhood, latitude, longitude, by the sea, price level
PLACES = [
    ("Luanda", "Luanda", "Ilha de Luanda", -8.7905, 13.2235, True, 1.5),
    ("Huíla", "Lubango", "Centro", -14.9170, 13.4920, False, 0.9),
    ("Benguela", "Benguela", "Praia Morena", -12.5785, 13.4020, True, 1.1),
    ("Luanda", "Talatona", "Talatona", -8.9180, 13.1850, False, 1.5),
    ("Namibe", "Moçâmedes", "Centro", -15.1950, 12.1530, True, 0.9),
    ("Huambo", "Huambo", "Cidade Alta", -12.7760, 15.7390, False, 0.8),
    ("Luanda", "Luanda", "Miramar", -8.8080, 13.2480, False, 1.4),
    ("Benguela", "Lobito", "Restinga", -12.3350, 13.5580, True, 1.1),
    ("Malanje", "Malanje", "Centro", -9.5400, 16.3410, False, 0.7),
    ("Cabinda", "Cabinda", "Centro", -5.5600, 12.1930, True, 1.0),
    ("Luanda", "Luanda", "Maianga", -8.8300, 13.2330, False, 1.2),
    ("Cuanza Sul", "Sumbe", "Marginal", -11.2060, 13.8440, True, 0.8),
    ("Uíge", "Uíge", "Centro", -7.6090, 15.0610, False, 0.7),
    ("Luanda", "Luanda", "Alvalade", -8.8390, 13.2420, False, 1.4),
    ("Huíla", "Lubango", "Nossa Senhora do Monte", -14.9300, 13.4780, False, 0.9),
    ("Zaire", "Soyo", "Centro", -6.1340, 12.3690, True, 0.9),
    ("Bié", "Cuito", "Centro", -12.3830, 16.9330, False, 0.7),
    ("Luanda", "Kilamba", "Quarteirão X", -8.9960, 13.2700, False, 0.9),
    ("Lunda Sul", "Saurimo", "Centro", -9.6610, 20.3920, False, 0.8),
    ("Zaire", "Mbanza Kongo", "Centro Histórico", -6.2670, 14.2400, False, 0.7),
    ("Luanda", "Luanda", "Ingombota", -8.8150, 13.2350, False, 1.3),
    ("Cunene", "Ondjiva", "Centro", -17.0670, 15.7330, False, 0.7),
    ("Cuanza Norte", "Ndalatando", "Centro", -9.2980, 14.9120, False, 0.7),
    ("Moxico", "Luena", "Centro", -11.7830, 19.9170, False, 0.7),
    ("Lunda Norte", "Dundo", "Centro", -7.3800, 20.8350, False, 0.8),
]
STREETS = ["Rua da Missão", "Avenida 4 de Fevereiro", "Rua Rainha Njinga", "Rua dos Coqueiros", "Avenida da Independência",
           "Rua Amílcar Cabral", "Rua 11 de Novembro", "Largo da Paz", "Rua das Acácias", "Rua do Comércio"]

# Photos --------------------------------------------------------------------------------------------------------------

# Pexels photo numbers, free to use without credit (https://www.pexels.com/license/). Each was looked at and sorted.
PHOTOS = {
    "hotel_sea": [1268871, 2096983, 2506988, 2373201, 2034335, 3155666],
    "hotel": [189296, 70441, 258154, 1838640, 261102, 338504, 87223, 1134176, 2587054, 2869215],
    "hotel_common": [1001965, 2507010, 3316922, 2290753, 260922, 1267320, 271613],
    "hotel_room": [97083, 164595, 237371, 271618, 271619, 271624, 271616, 2736388, 3144580, 3688261, 6585757, 262048,
                   279746, 271614],
    "bathroom": [1457847, 1909791, 1910472, 6585758, 271631],
    "house": [106399, 323780, 1115804, 164558, 5563472, 259588, 323772, 206172, 280222, 1974596, 323773, 1396122, 323775,
              1438832, 323774, 209296, 323776, 1475938, 323778, 1396132, 323779, 323781],
    "living": [1571460, 271795, 1457842, 276724, 1643383, 279719, 1428348, 1571453, 2029665, 5998138, 271627, 1571468,
               4857775, 271632, 2029667, 276583, 1571458, 271634, 1571463, 271648],
    "kitchen": [1080721, 1643384, 2062426, 2635038, 2724749, 534151, 2089698, 1599791, 271647],
    "bedroom": [90317, 1454806, 1743231, 2029694, 2029722, 2029731, 3201763, 271644, 2631746, 3754595],
    "guesthouse": [2102587, 208736, 2119713, 2360673, 1795508, 323773, 5563472, 206172, 1974596, 1396132],
    "guesthouse_common": [271626, 271615, 827518, 1129413, 1080696, 271625, 271648],
    "guesthouse_room": [271612, 271643, 279746, 97083, 2029694, 2029722, 90317, 3754595, 271644, 2029731],
}
PHOTO_URL = "https://images.pexels.com/photos/{0}/pexels-photo-{0}.jpeg?auto=compress&cs=tinysrgb&w=1280&h=854&fit=crop"

# Listings ------------------------------------------------------------------------------------------------------------

HOTEL_ROOMS = [
    ("Quarto Individual", "Quarto acolhedor com secretária e casa de banho privativa.", 1, "1 cama de solteiro", 0.75),
    ("Quarto Duplo", "Quarto confortável com cama de casal, ar condicionado e televisão.", 2, "1 cama de casal", 1.0),
    ("Quarto Twin", "Duas camas de solteiro, ideal para colegas ou amigos em viagem.", 2, "2 camas de solteiro", 1.05),
    ("Suite Júnior", "Espaço amplo com zona de estar e vista para a cidade.", 3, "1 cama king e 1 sofá-cama", 1.7),
    ("Suite Familiar", "Dois ambientes para a família ficar junta, com frigobar.", 4, "1 cama de casal e 2 de solteiro", 2.1),
]
GUESTHOUSE_ROOMS = [
    ("Quarto Simples", "Quarto simples e limpo, com ventoinha e mosquiteiro.", 1, "1 cama de solteiro", 0.8),
    ("Quarto de Casal", "Quarto com cama de casal, ar condicionado e casa de banho privativa.", 2, "1 cama de casal", 1.0),
    ("Quarto Familiar", "Espaço para pais e filhos, com armário grande.", 4, "1 cama de casal e 1 beliche", 1.5),
]
HOTEL_NAMES = ["Hotel {b} {c}", "{b} Palace {c}", "{b} Business {c}", "Hotel {b} Garden {c}", "{b} Suites {c}"]
GUESTHOUSE_NAMES = ["Pensão {b} – {c}", "Casa de Hóspedes {b}, {c}", "Guest House {b} {c}", "Hospedaria {b} – {c}",
                    "Residencial {b} {c}"]
# title, bedrooms, bathrooms, guests, price per night, cover
HOMES = [
    ("Apartamento T2 moderno em {n}", 2, 1, 4, 45000, "living"),
    ("Vivenda T4 com quintal em {n}", 4, 3, 8, 95000, "house"),
    ("Estúdio acolhedor em {n}", 0, 1, 2, 28000, "living"),
    ("Casa T3 para famílias em {n}", 3, 2, 6, 62000, "house"),
    ("Apartamento T3 mobilado em {n}", 3, 2, 6, 58000, "living"),
    ("Moradia T5 espaçosa em {n}", 5, 4, 10, 140000, "house"),
]
INTRO = {
    "HOTEL": ["Um hotel tranquilo {em}, a poucos minutos dos principais serviços e restaurantes.",
              "Hospitalidade angolana e conforto moderno {em}, para trabalho ou férias.",
              "Ponto de partida ideal para conhecer {c}, com recepção aberta 24 horas."],
    "HOME": ["Casa completa só para si {em}, com tudo o que precisa para uma estadia longa ou curta.",
             "Espaço luminoso e bem equipado {em}, numa rua calma e segura.",
             "Sinta-se em casa {em}: cozinha equipada, boa internet e vizinhança simpática."],
    "GUESTHOUSE": ["Ambiente familiar {em}, com pequeno-almoço caseiro e conversa boa.",
                   "Quartos simples e limpos {em}, geridos pela família há vários anos.",
                   "Boa opção económica {em}, perto de transportes e do mercado."],
}
DETAILS = ["Temos gerador e tanque de água, por isso não falta luz nem água.",
           "O aeroporto fica a uma curta viagem de carro e podemos ajudar com o transporte.",
           "Há lojas, farmácia e bancos por perto.",
           "Os anfitriões falam português e inglês e ajudam a organizar passeios."]
SAMPLE_NOTE = "Anúncio de demonstração para testes: este alojamento não existe."
RULES = ["Não fumar dentro dos quartos. Silêncio a partir das 22h.", "Não são permitidas festas. Animais só com aviso prévio.",
         "Apresentar documento de identificação na chegada. Visitas até às 21h."]
AMENITIES = {
    "HOTEL": (["WIFI", "AIR_CONDITIONING", "TV", "HOT_WATER", "GENERATOR", "SECURITY_24H", "BREAKFAST"],
              ["PARKING", "POOL", "RESTAURANT", "WORKSPACE", "WHEELCHAIR_ACCESS", "WATER_TANK"]),
    "HOME": (["WIFI", "KITCHEN", "TV", "HOT_WATER", "WATER_TANK"],
             ["AIR_CONDITIONING", "PARKING", "GENERATOR", "WASHING_MACHINE", "WORKSPACE", "PETS_ALLOWED", "SECURITY_24H"]),
    "GUESTHOUSE": (["WIFI", "HOT_WATER", "BREAKFAST", "WATER_TANK"],
                   ["AIR_CONDITIONING", "PARKING", "TV", "GENERATOR", "KITCHEN", "PETS_ALLOWED"]),
}


def build_plan():
    """Every owner with their listings. Always the same result, so a second run recognises what the first one made."""
    rng = random.Random(2026)
    cycles = {}

    def photo(pool, used):
        cycle = cycles.setdefault(pool, itertools.cycle(PHOTOS[pool]))
        while (number := next(cycle)) in used:
            pass
        used.append(number)

    owners = []
    for i, (name, mailbox, kind, brand) in enumerate(OWNERS):
        owners.append({"name": name, "email": f"{mailbox}@{EMAIL_DOMAIN}", "phone": f"+244900000{i + 1:03}",
                       "kind": kind, "brand": brand, "listings": []})
    # One listing per owner at a time, so covers and types are mixed in the newest-first search results
    for n in range(max(LISTINGS_PER_OWNER.values())):
        for i, owner in enumerate(owners):
            kind = owner["kind"]
            if n >= LISTINGS_PER_OWNER[kind]:
                continue
            province, city, area, lat, lon, sea, level = PLACES[(i * 7 + n * 3) % len(PLACES)]
            has_area = not area.startswith(("Centro", "Marginal", "Quarteirão")) and area != city
            where = f"{area}, {city}" if has_area else city
            used, rooms, home = [], [], {}
            price = 0
            if kind == "HOME":
                title, bedrooms, bathrooms, guests, price, cover = HOMES[(n + i) % len(HOMES)]
                title = title.format(n=where)
                home = {"maxGuests": guests, "bedrooms": bedrooms, "bathrooms": bathrooms}
                pools = [cover, "living", "kitchen", "bedroom", "bathroom"]
            elif kind == "HOTEL":
                title = HOTEL_NAMES[n].format(b=owner["brand"], c=city)
                price = rng.randrange(55, 95) * 1000
                rooms = sorted(rng.sample(HOTEL_ROOMS, 3), key=lambda r: r[4])
                pools = ["hotel_sea" if sea else "hotel", "hotel_room", "hotel_common", "hotel_room", "bathroom"]
            else:
                title = GUESTHOUSE_NAMES[n].format(b=owner["brand"], c=city)
                price = rng.randrange(18, 34) * 1000
                rooms = GUESTHOUSE_ROOMS[:rng.choice([2, 3])]
                pools = ["guesthouse", "guesthouse_room", "guesthouse_common", "guesthouse_room", "bathroom"]
            for pool in pools[:PHOTOS_PER_LISTING]:
                photo(pool, used)
            always, sometimes = AMENITIES[kind]
            amenities = always + rng.sample(sometimes, 3) + (["SEA_VIEW"] if sea else [])
            intro = rng.choice(INTRO[kind]).format(em=f"em {where}", c=city)

            def money(factor):
                return max(1000, round(price * level * factor / 500) * 500)

            def pricing(factor):
                return {"basePrice": money(factor), "weekendPrice": money(factor * 1.15) if rng_weekend else None,
                        "minStay": 2 if kind == "HOME" and n % 2 else 1,
                        "cleaningFee": money(0.1) if kind == "HOME" else 0}

            rng_weekend = rng.random() < 0.6
            owner["listings"].append({
                "photos": used,
                "pricing": None if rooms else pricing(1),
                "rooms": [({"name": r[0], "description": r[1], "capacity": r[2], "beds": r[3],
                            "unitCount": rng.randrange(4, 16) if kind == "HOTEL" else rng.randrange(1, 4)}, pricing(r[4]))
                          for r in rooms],
                "property": {
                    "type": kind, "title": title,
                    "description": " ".join([intro, *rng.sample(DETAILS, 2)]) + "\n\n" + SAMPLE_NOTE,
                    "houseRules": rng.choice(RULES), "province": province, "city": city, "neighbourhood": area,
                    "address": f"{rng.choice(STREETS)}, n.º {rng.randrange(1, 220)}",
                    "latitude": round(lat + rng.uniform(-0.002, 0.002), 6),
                    "longitude": round(lon + rng.uniform(-0.002, 0.002), 6),
                    "checkInFrom": rng.choice(["13:00", "14:00", "15:00"]),
                    "checkOutUntil": rng.choice(["10:00", "11:00", "12:00"]),
                    "cancellationPolicy": rng.choice(["FLEXIBLE", "MODERATE", "STRICT"]),
                    "amenities": sorted(set(amenities)), "whatsapp": owner["phone"] if n % 2 == 0 else None, **home},
            })
    return owners


# API -----------------------------------------------------------------------------------------------------------------

class ApiError(Exception):
    def __init__(self, method, path, status, body):
        super().__init__(f"{method} {path} answered {status}: {body[:300]}")
        self.status = status


class Api:
    def __init__(self, base, token=None):
        self.base, self.token = base, token

    def call(self, method, path, data=None, files=None):
        headers = {"Accept": "application/json"}
        body = None
        if files:
            boundary = uuid.uuid4().hex
            headers["Content-Type"] = f"multipart/form-data; boundary={boundary}"
            body = b"".join(f'--{boundary}\r\nContent-Disposition: form-data; name="{field}"; filename="{filename}"\r\n'
                            f"Content-Type: {kind}\r\n\r\n".encode() + content + b"\r\n"
                            for field, filename, kind, content in files) + f"--{boundary}--\r\n".encode()
        elif data is not None:
            headers["Content-Type"] = "application/json"
            body = json.dumps(data).encode()
        if self.token:
            headers["Authorization"] = f"Bearer {self.token}"
        request = urllib.request.Request(self.base + path, data=body, headers=headers, method=method)
        try:
            with urllib.request.urlopen(request, timeout=60) as response:
                text = response.read()
        except urllib.error.HTTPError as error:
            raise ApiError(method, path, error.code, error.read().decode(errors="replace")) from None
        return json.loads(text) if text else None

    def login(self, identifier, password):
        answer = self.call("POST", "/api/v1/auth/login", {"identifier": identifier, "password": password})
        return Api(self.base, answer["accessToken"]), answer["user"]


def read_env(path):
    values = {}
    if path.exists():
        for line in path.read_text().splitlines():
            key, sep, value = line.partition("=")
            if sep and not key.lstrip().startswith("#"):
                value = value.strip()
                if value[:1] in "'\"" and value[:1] and value.endswith(value[0]) and len(value) > 1:
                    value = value[1:-1]
                values[key.strip()] = value
    return values


def download(number, folder):
    path = folder / f"{number}.jpg"
    if path.exists():
        return
    for attempt in range(4):
        try:
            request = urllib.request.Request(PHOTO_URL.format(number), headers={"User-Agent": "Mozilla/5.0"})
            with urllib.request.urlopen(request, timeout=60) as response:
                content = response.read()
            if not content.startswith(b"\xff\xd8\xff"):
                raise ValueError("not a JPEG")
            partial = path.with_suffix(".part")
            partial.write_bytes(content)
            partial.rename(path)
            return
        except (OSError, ValueError) as error:
            if attempt == 3:
                sys.exit(f"Could not download photo {number}: {error}. Nothing is lost; run the script again.")
            time.sleep(2 * (attempt + 1))


def sample_pdf(text):
    """A one-page PDF standing in for an identity document."""
    stream = f"BT /F1 20 Tf 60 760 Td ({text}) Tj ET".encode("ascii")
    objects = [b"<</Type/Catalog/Pages 2 0 R>>", b"<</Type/Pages/Kids[3 0 R]/Count 1>>",
               b"<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]/Contents 4 0 R/Resources<</Font<</F1 5 0 R>>>>>>",
               b"<</Length %d>>stream\n%s\nendstream" % (len(stream), stream),
               b"<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>"]
    out, offsets = b"%PDF-1.4\n", []
    for i, obj in enumerate(objects, 1):
        offsets.append(len(out))
        out += b"%d 0 obj%s\nendobj\n" % (i, obj)
    xref = len(out)
    out += b"xref\n0 6\n0000000000 65535 f \n" + b"".join(b"%010d 00000 n \n" % o for o in offsets)
    return out + b"trailer<</Size 6/Root 1 0 R>>\nstartxref\n%d\n%%%%EOF" % xref


def confirm_phone(api, phone, log_command):
    """There is no SMS provider on the test server: the code is written to the backend's log."""
    try:
        api.call("POST", "/api/v1/me/phone/send-code")
    except ApiError as error:
        if error.status != 429:  # 429: sent less than a minute ago, so it is still in the log
            raise
    for _ in range(5):
        time.sleep(0.5)
        try:
            log = subprocess.run(log_command, shell=True, cwd=HERE, capture_output=True, text=True, timeout=30).stdout
        except subprocess.TimeoutExpired:
            return False
        codes = re.findall(re.escape(phone) + r":.*?(\d{6})\b", log)
        if codes:
            api.call("POST", "/api/v1/me/phone/verify", {"code": codes[-1]})
            return True
    return False


def save_mail(admin, view, **changes):
    """Without a password in the request the API keeps the saved one, as long as the username stays the same."""
    fields = ("host", "port", "security", "username", "fromName", "fromAddress")
    return admin.call("PUT", "/api/v1/admin/mail-settings", {**{f: view[f] for f in fields}, **changes})


def restore_mail(admin, original, note):
    now = save_mail(admin, original)
    if any(now[key] != original[key] for key in original if key != "savedAt"):
        sys.exit(f"The email settings did not come back as they were. Check Admin > Email: it should use {original['host']}.")
    note.unlink()
    print(f"Email goes through {original['host']} again.", flush=True)


@contextmanager
def real_email_bypassed(admin, mailpit_port):
    """Sends email to Mailpit for as long as this lasts, if an admin has set another server in the app."""
    # Remembers the settings (never the password) in case the script is killed. Git and rsync skip .env.* files.
    note = HERE / ".env.seed-mail"
    if note.exists():
        restore_mail(admin, json.loads(note.read_text()), note)
    original = admin.call("GET", "/api/v1/admin/mail-settings")
    if not original["savedAt"] or (original["host"] in ("127.0.0.1", "localhost") and original["port"] == mailpit_port):
        yield
        return
    note.write_text(json.dumps(original))
    try:
        save_mail(admin, original, host="127.0.0.1", port=mailpit_port, security="NONE")
        print(f"Email goes to Mailpit instead of {original['host']} while this runs.", flush=True)
        yield
    finally:
        time.sleep(10)  # the last emails go out in the background
        restore_mail(admin, original, note)


def seed_owner(base, admin, owner, password, log_command):
    try:
        answer = Api(base).call("POST", "/api/v1/auth/register", {
            "fullName": owner["name"], "email": owner["email"], "phone": owner["phone"], "password": password,
            "accountType": "HOST"})
        api, user = Api(base, answer["accessToken"]), answer["user"]
    except ApiError as error:
        if error.status != 409:
            raise
        api, user = Api(base).login(owner["email"], password)
    phone_ok = user["phoneVerified"] or confirm_phone(api, owner["phone"], log_command)

    status = api.call("GET", "/api/v1/host/verification")["status"]
    if status in (None, "REJECTED"):
        api.call("POST", "/api/v1/host/verification?idType=BI", files=[
            ("id", "bi.pdf", "application/pdf", sample_pdf("DOCUMENTO DE TESTE - BI")),
            ("proof", "comprovativo.pdf", "application/pdf", sample_pdf("DOCUMENTO DE TESTE - COMPROVATIVO"))])
        status = "PENDING"
    if status == "PENDING":
        admin.call("POST", f"/api/v1/admin/verifications/{user['id']}/approve")
    return api, phone_ok


def seed_listing(api, admin, listing, existing, folder):
    """Creates the listing, or carries on where an interrupted run stopped."""
    found = existing.get(listing["property"]["title"])
    if found and found["status"] not in ("DRAFT", "PENDING_REVIEW"):
        return False
    if not found:
        found = api.call("POST", "/api/v1/host/properties", listing["property"])
    path = f"/api/v1/host/properties/{found['id']}"
    if found["status"] == "DRAFT":
        rooms = {r["name"]: r["id"] for r in found["roomTypes"]}
        for room, pricing in listing["rooms"]:
            room_id = rooms.get(room["name"]) or api.call("POST", f"{path}/room-types", room)["id"]
            api.call("PUT", f"{path}/pricing", {"roomTypeId": room_id, **pricing})
        if listing["pricing"]:
            api.call("PUT", f"{path}/pricing", listing["pricing"])
        for number in listing["photos"][len(found["photos"]):]:
            content = (folder / f"{number}.jpg").read_bytes()
            api.call("POST", f"{path}/photos", files=[("file", f"{number}.jpg", "image/jpeg", content)])
        api.call("POST", f"{path}/submit")
    admin.call("POST", f"/api/v1/admin/properties/{found['id']}/approve")
    return True


def main():
    env = {**read_env(HERE / ".env"), **os.environ}
    parser = argparse.ArgumentParser(description="Fills the test server with sample owners and listings.")
    parser.add_argument("--url", default=f"http://127.0.0.1:{env.get('API_PORT') or 8080}", help="API address on this machine")
    parser.add_argument("--password", default="teste@123!", help="password for every sample owner")
    parser.add_argument("--log-command", default="docker compose logs --no-color --since 15m backend",
                        help="prints the backend's log, where the phone codes are")
    parser.add_argument("--photo-cache", type=Path, default=Path(tempfile.gettempdir()) / "kubata-seed-photos")
    args = parser.parse_args()

    if urllib.parse.urlsplit(args.url).hostname not in ("127.0.0.1", "localhost", "::1"):
        sys.exit("Run this on the test server itself; it only talks to an API on the same machine.")
    if not env.get("ADMIN_EMAIL") or not env.get("ADMIN_PASSWORD"):
        sys.exit("ADMIN_EMAIL and ADMIN_PASSWORD are needed, in .env or in the environment.")
    base = args.url.rstrip("/")
    try:
        admin, _ = Api(base).login(env["ADMIN_EMAIL"], env["ADMIN_PASSWORD"])
    except ApiError as error:
        if error.status == 401:
            sys.exit("The admin login was refused. If the password was changed in the app, run:\n"
                     "  ADMIN_PASSWORD='the current one' python3 seed.py")
        raise
    except OSError as error:
        sys.exit(f"The API at {base} does not answer ({error}). Is the server deployed and running?")
    owners = build_plan()
    args.photo_cache.mkdir(parents=True, exist_ok=True)
    numbers = sorted({n for o in owners for item in o["listings"] for n in item["photos"]})
    print(f"Downloading {len(numbers)} photos to {args.photo_cache}...", flush=True)
    with ThreadPoolExecutor(6) as pool:
        list(pool.map(lambda n: download(n, args.photo_cache), numbers))

    sessions, unconfirmed = [], []
    made = 0
    total = sum(len(o["listings"]) for o in owners)
    # Being stopped still puts the email settings back
    for stop in (signal.SIGTERM, signal.SIGHUP):
        signal.signal(stop, lambda *_: sys.exit("Stopped. Run the script again to finish."))
    with real_email_bypassed(admin, int(env.get("MAILPIT_SMTP_PORT") or 1025)):
        for owner in owners:
            api, phone_ok = seed_owner(base, admin, owner, args.password, args.log_command)
            if not phone_ok:
                unconfirmed.append(owner["email"])
            existing = {p["title"]: p for p in api.call("GET", "/api/v1/host/properties")}
            sessions.append((owner, api, existing))
            print(f"Owner ready: {owner['name']} <{owner['email']}>", flush=True)

        for n in range(max(LISTINGS_PER_OWNER.values())):
            for owner, api, existing in sessions:
                if n < len(owner["listings"]):
                    made += seed_listing(api, admin, owner["listings"][n], existing, args.photo_cache)
            print(f"Listings: round {n + 1} of {max(LISTINGS_PER_OWNER.values())} done", flush=True)

    print(f"\nDone: {len(owners)} owners, {total} listings ({made} new). Password for all: {args.password}\n")
    for owner in owners:
        print(f"{owner['kind']:<11} {owner['name']:<22} {owner['email']:<36} {owner['phone']}  {len(owner['listings'])} listings")
    if unconfirmed:
        print(f"\n{len(unconfirmed)} owners still have to confirm their phone in the app, because no code was found in the "
              "log. Their listings are live; they only cannot book stays themselves.")


if __name__ == "__main__":
    main()
