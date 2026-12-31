// Node 20+. Read-only by default. --workflow creates a sale, a booking and a review.
// --rental publishes a rental vehicle, books it twice, pays, checks it in and out with a damage,
// cancels the second booking, then withdraws the vehicle (MS2 with MS5, MS6 and RabbitMQ).
// --parts publishes a part offer attached to a new listing, orders it, pays (MS6), ships and
// receives it, then reports the listing and lets the administrator remove it (MS4 with MS1, MS6
// and RabbitMQ). The demo stock is not touched: the scenario only buys from its own offer.
// --suspension suspends then reactivates the garage "Garage du Port" (MS5 → RabbitMQ → MS3):
// its open requests and appointments are cancelled, so it is a separate option.
import assert from "node:assert/strict";
import { request } from "node:http";
import { setTimeout as wait } from "node:timers/promises";

const base = process.env.AUTOWORLD_URL || "http://localhost:4200";
// The Swagger portal and the OpenAPI documents are served by the Gateway itself.
const gateway = process.env.AUTOWORLD_GATEWAY || "http://localhost:8080";
const api = base + "/api/";
async function login(username, password) {
  const result = await fetch(
    base + "/realms/autoworld/protocol/openid-connect/token",
    {
      method: "POST",
      body: new URLSearchParams({
        username,
        password,
        grant_type: "password",
        client_id: "autoworld-client",
      }),
    },
  );
  assert.equal(
    result.status,
    200,
    "Keycloak login for " + username + " returned " + result.status,
  );
  return (await result.json()).access_token;
}
async function call(token, path, method = "GET", body, expected = 200) {
  const response = await fetch(api + path, {
    method,
    headers: {
      Authorization: "Bearer " + token,
      "Content-Type": "application/json",
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await response.text();
  assert.equal(
    response.status,
    expected,
    method +
      " " +
      path +
      " returned " +
      response.status +
      " " +
      text.slice(0, 300),
  );
  return text && JSON.parse(text);
}
/** Status of a GET sent straight to the Gateway with extra headers; fetch refuses to send "Connection". */
function statusWith(token, path, headers) {
  return new Promise((resolve, reject) => {
    const url = new URL(gateway + "/api/" + path);
    request(
      { host: url.hostname, port: url.port, path: url.pathname, headers: { Authorization: "Bearer " + token, ...headers } },
      (response) => {
        response.resume();
        resolve(response.statusCode);
      },
    )
      .on("error", reject)
      .end();
  });
}

assert.equal((await fetch(api + "listings")).status, 401);
const user = await login("user", process.env.AWD_USER_PASSWORD || "password");
const admin = await login("admin", process.env.AWD_ADMIN_PASSWORD || "admin");
async function expectNotification(referenceId, type) {
  const path = "interactions/notifications";
  const matches = (n) => n.referenceId === referenceId && n.type === type;
  for (let i = 0; i < 30; i++) {
    const row = (await call(user, path)).find(matches);
    if (row) {
      assert.ok(!(await call(admin, path)).some(matches), "Private notification leaked");
      console.log(type, referenceId, row.message);
      return;
    }
    await wait(500);
  }
  assert.fail("Missing notification " + type + " for " + referenceId);
}

// Creates a short-notice appointment and cancels it on the demo account.
if (process.argv.includes("--notifications")) {
  const service = (await call(user, "garage-services")).find((s) => s.active);
  const appointment = await call(user, "appointments", "POST", {
    garageServiceId: service.id, garageId: service.garageId,
    scheduledAt: new Date(Date.now() + 12 * 3600000).toISOString().slice(0, 19),
    vehicle: { vehicleBrand: "Demo", vehicleModel: "MS3", vehicleYear: 2023 },
    notes: "Test notifications MS3",
  }, 201);
  try {
    await expectNotification(appointment.id, "repair.appointment.reminder");
  } finally {
    await call(user, "appointments/" + appointment.id + "/cancel", "PUT");
  }
  await expectNotification(appointment.id, "repair.appointment.cancelled");
  if (!process.argv.includes("--workflow")) process.exit(0);
}
await call(user, "garage-services", "POST", {}, 403);
console.log("Keycloak and Gateway: 401, login and 403 OK");
for (const [route, ports] of [
  ["listings", ["8081", "8091"]],
  ["garage-services", ["8083", "8093"]],
  ["rentals/vehicles", ["8082", "8083"]],
]) {
  const seen = [];
  for (let i = 0; i < 16; i++) {
    const res = await fetch(api + route, {
      headers: { Authorization: "Bearer " + user },
    });
    if (res.ok) seen.push(res.headers.get("x-instance-port"));
    await res.arrayBuffer();
    if (ports.every((p) => seen.includes(p)) && seen.length >= 6) break;
    await wait(800);
  }
  console.log(route, seen.join(" → "));
  assert.deepEqual(
    [...new Set(seen)].sort(),
    ports,
    "Check both replicas in Eureka",
  );
}
// MS5: each demo account owns the profile named by "profile_id" in its token.
assert.equal((await call(user, "profiles/me")).id, 2);
assert.equal((await call(admin, "profiles/me")).profilProId, 1);
assert.equal(await call(user, "profiles/1/pro-verified"), true);
assert.equal(await call(user, "profiles/2/pro-verified"), false);
await call(user, "pros/all", "GET", undefined, 403);
const tunis = "pros/search?type=GARAGE&lat=36.8065&lng=10.1815&radiusKm=30";
const near = await call(user, tunis);
assert.ok(
  near.some((p) => p.raisonSociale === "Atelier Atlas" && p.distanceKm < 5),
  "PostGIS search around Tunis must find Atelier Atlas",
);
assert.ok(!near.some((p) => p.ville === "Sousse"), "Sousse is out of the radius");
console.log("Profiles: linked accounts, verified seller and PostGIS search OK");

// MS2: secured like the others, and only MS2 may open or refund a payment in MS6.
assert.equal((await fetch(api + "rentals/vehicles")).status, 401);
// Just after "docker compose up", the Gateway may not have read MS2 from Eureka yet.
for (let i = 0; i < 60; i++) {
  const res = await fetch(api + "rentals/vehicles", {
    headers: { Authorization: "Bearer " + user },
  });
  await res.arrayBuffer();
  if (res.status !== 503) break;
  await wait(1000);
}
assert.ok(Array.isArray(await call(user, "rentals/vehicles")));
await call(user, "rentals/vehicles", "POST", {}, 403);
await call(user, "payments", "POST", {}, 403);
await call(user, "payments/1/refund", "POST", {}, 403);
// MS6 would answer the same route under another spelling: the Gateway refuses that one too.
await call(user, "payments/1/REFUND", "POST", {}, 403);
await call(user, "payments/1/Refund/", "POST", {}, 403);
assert.ok(Array.isArray(await call(user, "bookings/history")));
console.log("Rental: 401 without token, fleet reserved to agencies, payments reserved to MS2 and MS4 OK");

// MS4: secured like the others; the catalogue is searched by text or by vehicle.
assert.equal((await fetch(api + "parts/search")).status, 401);
assert.equal((await fetch(api + "parts-orders")).status, 401);
for (let i = 0; i < 60; i++) {
  const res = await fetch(api + "parts/search", {
    headers: { Authorization: "Bearer " + user },
  });
  await res.arrayBuffer();
  if (res.status !== 503) break;
  await wait(1000);
}
const references = (parts) => parts.map((p) => p.reference);
assert.ok((await call(user, "parts/search")).length >= 10, "The demo catalogue has ten parts");
const forBmw = references(await call(user, "parts/search?marque=bmw&modele=m3&annee=2018"));
assert.ok(forBmw.includes("FLT-002") && !forBmw.includes("FLT-001"));
assert.ok(forBmw.includes("HUI-001"), "A universal part fits every vehicle");
assert.deepEqual(references(await call(user, "parts/search?q=batterie")), ["BAT-001"]);
await call(user, "parts/search?marque=BMW", "GET", undefined, 400);
// Contract of MS3: the parts that fit a vehicle, then the price and the stock of the chosen ones.
const fitting = (await call(user, "parts/compatible?marque=BMW&modele=M3&annee=2018")).items;
assert.ok(fitting.length && fitting.every((i) => i.partId && i.name && i.price > 0));
const inStock = fitting.find((i) => i.stock > 0);
assert.ok(inStock, "MS4 must have a part in stock for a BMW M3 2018");
const availability = await call(user, "parts/availability", "POST", {
  items: [{ partId: inStock.partId, quantity: 1 }],
});
assert.deepEqual([availability.allAvailable, availability.total], [true, inStock.price]);
await call(user, "parts/availability", "POST", { items: [{ partId: 999999, quantity: 1 }] }, 404);
// MS4 -> MS1 (OpenFeign, with the token of the user): the vehicle of a listing decides.
const partId = async (reference) => (await call(user, "parts/search?reference=" + reference))[0].id;
const m3 = (await call(user, "listings")).find(
  (l) =>
    l.vehicule.marque === "BMW" &&
    l.vehicule.modele === "M3" &&
    l.vehicule.annee >= 2014 &&
    l.vehicule.annee <= 2020,
);
if (m3) {
  const fits = await call(user, "parts/" + (await partId("FLT-002")) + "/compatibility?listingId=" + m3.id);
  assert.deepEqual([fits.fournisseur, fits.marque, fits.modele], ["vehicle-sales-service", "BMW", "M3"]);
  await call(user, "parts/" + (await partId("FLT-001")) + "/compatibility?listingId=" + m3.id, "GET", undefined, 409);
}
// An order belongs to its buyer; listing every order and shipping are for the administrator.
await call(user, "parts-orders", "GET", undefined, 403);
await call(user, "parts-orders/history?acheteurId=1", "GET", undefined, 403);
assert.ok(Array.isArray(await call(user, "parts-orders/history?acheteurId=2")));
assert.ok(Array.isArray(await call(admin, "parts-orders")));
await call(user, "parts-orders", "POST", { acheteurId: 1, lignes: [{ offreId: 1, quantite: 1 }] }, 403);
await call(user, "parts/offers", "POST", { pieceId: 1, vendeurId: 1, etat: "NEUVE", prix: 10, stock: 1 }, 403);
console.log("Parts: 401 without token, search by text and by vehicle, MS3 contract, MS1 lookup, ownership OK");

// MS6: notifications, reports and statistics. MS6 reads no token: it trusts the Gateway headers.
for (const path of ["notifications", "reports", "admin/stats"])
  assert.equal((await fetch(api + path)).status, 401);
assert.ok(Array.isArray(await call(user, "notifications")));
assert.equal(typeof (await call(user, "notifications/unread-count")).nonLues, "number");
assert.ok(
  (await call(user, "reports")).every((r) => String(r.auteurId) === "2"),
  "A user only reads their own reports",
);
await call(user, "reports", "POST", { annonceId: 999999, motif: "FRAUDE" }, 404);
await call(user, "reports", "POST", { annonceId: 1, motif: "INCONNU" }, 400);
await call(user, "reports/1/decision", "PUT", { decision: "RETIRER" }, 403);
await call(user, "admin/stats", "GET", undefined, 403);
const stats = await call(admin, "admin/stats");
for (const block of ["messagerie", "paiements", "avis", "notifications", "signalements"])
  assert.equal(typeof stats[block], "object", "admin/stats must describe " + block);
// Identity headers typed by a client are dropped: only the token says who calls.
const forged = await fetch(api + "admin/stats", {
  headers: {
    Authorization: "Bearer " + user,
    "X-User-Roles": "ADMIN",
    "X-Profile-Id": "1",
    "X-User-Id": "someone-else",
  },
});
assert.equal(forged.status, 403, "Forged identity headers must be ignored");
console.log("Interactions: notifications, reports and statistics secured by the Gateway headers OK");

// Documentation: the Gateway lists the six services and serves each OpenAPI document.
const portal = await fetch(gateway + "/v3/api-docs/swagger-config").catch(() => null);
if (portal?.ok) {
  const documents = (await portal.json()).urls;
  assert.deepEqual(
    documents.map((d) => d.name.slice(0, 3)),
    ["MS1", "MS2", "MS3", "MS4", "MS5", "MS6"],
  );
  for (const document of documents) {
    const openapi = await (await fetch(gateway + document.url)).json();
    assert.ok(Object.keys(openapi.paths).length > 5, document.name + " has no documented path");
  }
  // Of MS6, which has no security of its own, only the document is reachable without a token.
  assert.equal((await fetch(gateway + "/interactions/api/payments")).status, 401);
  console.log("Swagger: MS1 to MS6 documented through the Gateway OK");
} else console.log("Swagger: Gateway not reachable on " + gateway + ", skipped");

if (process.argv.includes("--parts")) {
  const stamp = Date.now();
  const until = async (read, ok, label) => {
    for (let i = 0; i < 40; i++) {
      const value = await read();
      if (ok(value)) return value;
      await wait(500);
    }
    throw Error(label);
  };
  const car = await call(
    admin,
    "listings",
    "POST",
    {
      vendeurId: 1,
      titre: "Validation pièces " + stamp,
      prix: 39000,
      negociable: true,
      statut: "PUBLIEE",
      vehicule: {
        marque: "BMW",
        modele: "M3",
        annee: 2018,
        kilometrage: 72000,
        carburant: "ESSENCE",
        immatriculation: "P" + stamp,
      },
    },
    201,
  );
  // The seller attaches a used part to the listing: every order below buys from this offer.
  const filter = await partId("FLT-002");
  const offered = { pieceId: filter, vendeurId: 1, etat: "OCCASION", prix: 19.5, stock: 3, listingId: car.id };
  const offer = await call(admin, "parts/offers", "POST", offered, 201);
  const stock = async () =>
    (await call(user, "parts/" + filter)).offres.find((o) => o.id === offer.id)?.stock;
  const order = (token, acheteurId, quantite, expected = 201) =>
    call(token, "parts-orders", "POST", { acheteurId, lignes: [{ offreId: offer.id, quantite }] }, expected);
  const read = (token, id) => call(token, "parts-orders/" + id);
  const payment = async (token, id) => (await call(token, "payments")).find((p) => p.paiementId === id);
  const pay = (token, id, expected = 200) =>
    call(token, "payments/" + id + "/pay", "POST", { methode: "E_DINAR" }, expected);

  await order(user, 2, 4, 409);
  // MS4 records the order and opens its payment in MS6 (OpenFeign); nothing is taken yet.
  const first = await order(user, 2, 2);
  assert.deepEqual([first.statut, Number(first.total)], ["EN_ATTENTE_PAIEMENT", 39]);
  assert.ok(first.paiementId, "MS6 must have opened the payment (MS4 -> MS6)");
  const opened = await payment(user, first.paiementId);
  assert.deepEqual([opened.objet, opened.commandeId, opened.statut, opened.total], ["PIECES", first.id, "PENDING", 39]);
  assert.equal(await stock(), 3, "The stock is taken when the payment is confirmed, not before");
  await read(admin, first.id);
  // Only its customer pays; MS6 asks MS4, then publishes PaymentCompleted and MS4 takes the stock.
  await pay(admin, first.paiementId, 403);
  assert.equal((await pay(user, first.paiementId)).statut, "COMPLETED");
  await until(() => read(user, first.id), (o) => o.statut === "PAYEE", "PaymentCompleted must reach MS4");
  assert.equal(await stock(), 1);
  // Paid twice: MS6 publishes again, MS4 recognises the payment and takes nothing more.
  await pay(user, first.paiementId);
  await wait(1500);
  assert.equal(await stock(), 1, "A repeated PaymentCompleted must not take the stock twice");
  // A buyer cannot take their money back and keep the order: the refund belongs to MS4.
  await call(user, "payments/" + first.paiementId + "/REFUND", "POST", {}, 403);
  assert.equal((await payment(user, first.paiementId)).statut, "COMPLETED");
  await call(user, "parts-orders/" + first.id + "/cancel", "PUT", undefined, 409);

  // An unpaid order is cancelled by its buyer: its payment is closed in MS6.
  const dropped = await order(user, 2, 1);
  await call(admin, "parts-orders/" + dropped.id + "/cancel", "PUT");
  assert.equal((await read(user, dropped.id)).statut, "ANNULEE");
  assert.equal((await payment(user, dropped.paiementId)).statut, "CANCELLED");
  await pay(user, dropped.paiementId, 409);

  // Last unit: two buyers order it. The first payment wins, the other order is cancelled and
  // its payment refunded.
  const mine = await order(user, 2, 1);
  const theirs = await order(admin, 1, 1);
  await call(user, "parts-orders/" + theirs.id, "GET", undefined, 403);
  // Nor the payment of somebody else, even by asking the Gateway to drop the header that names
  // the caller ("Connection" lists headers a proxy must not forward).
  await call(user, "payments/" + theirs.paiementId, "GET", undefined, 403);
  const dropProfile = { Connection: "keep-alive, X-Profile-Id" };
  assert.equal(
    await statusWith(user, "payments/" + theirs.paiementId, dropProfile),
    403,
    "The Gateway must keep the identity headers it writes",
  );
  assert.equal(await statusWith(admin, "payments/" + theirs.paiementId, dropProfile), 200);
  await pay(user, mine.paiementId);
  await until(() => read(user, mine.id), (o) => o.statut === "PAYEE", "The first payment must win");
  await pay(admin, theirs.paiementId);
  await until(() => read(admin, theirs.id), (o) => o.statut === "ANNULEE", "An order paid after the stock is gone must be cancelled");
  assert.equal((await payment(admin, theirs.paiementId)).statut, "REFUNDED");
  assert.equal(await stock(), 0);
  await order(user, 2, 1, 409);

  // Shipping is for the administrator; MS4 publishes PartOrderShipped and MS6 notifies the buyer.
  const shipment = (id) => ({
    transporteur: "Aramex",
    numeroSuivi: "VAL-" + stamp + "-" + id,
    livraisonPrevue: new Date(Date.now() + 3 * 86_400_000).toISOString().slice(0, 10),
  });
  const notified = (token, pattern) =>
    until(
      () => call(token, "notifications"),
      (list) => list.some((n) => pattern.test(n.message)),
      "Missing notification " + pattern,
    ).then((list) => list.find((n) => pattern.test(n.message)));
  const seen = [];
  await call(user, "parts-orders/" + first.id + "/ship", "PUT", shipment(first.id), 403);
  await call(user, "parts-orders/" + first.id + "/deliver", "PUT", undefined, 409);
  for (const o of [first, mine]) {
    const shipped = await call(admin, "parts-orders/" + o.id + "/ship", "PUT", shipment(o.id));
    assert.deepEqual([shipped.statut, shipped.expedition.numeroSuivi], ["EXPEDIEE", shipment(o.id).numeroSuivi]);
    const note = await notified(user, new RegExp("VAL-" + stamp + "-" + o.id + "\\b"));
    assert.deepEqual([note.type, note.ecran, note.lue], ["PartOrderShipped", "Pièces", false]);
    seen.push([user, note]);
    assert.equal((await call(user, "parts-orders/" + o.id + "/deliver", "PUT")).statut, "LIVREE");
  }
  await call(admin, "parts-orders/" + first.id + "/ship", "PUT", shipment(first.id), 409);
  assert.ok((await call(admin, "parts-orders?statut=LIVREE")).some((o) => o.id === first.id));
  assert.equal(
    (await call(user, "parts-orders/history?acheteurId=2")).filter((o) =>
      [first.id, dropped.id, mine.id].includes(o.id),
    ).length,
    3,
  );
  console.log(
    "Parts: offer on a listing, order, MS6 payment, RabbitMQ confirmation, last unit refunded, shipment and notification OK",
  );

  // Moderation of MS6. A seller cannot report their own listing; one open report per user.
  const report = (motif, expected = 201) =>
    call(user, "reports", "POST", { annonceId: car.id, motif, description: "Validation " + stamp }, expected);
  const decide = (token, id, decision, expected = 200) =>
    call(token, "reports/" + id + "/decision", "PUT", { decision, commentaire: "Validation " + stamp }, expected);
  await call(admin, "reports", "POST", { annonceId: car.id, motif: "FRAUDE" }, 409);
  const rejected = await report("PRIX_ABUSIF");
  assert.deepEqual([rejected.statut, rejected.annonceTitre, rejected.vendeurId], ["EN_ATTENTE", car.titre, 1]);
  await report("DOUBLON", 409);
  assert.ok((await call(admin, "reports?statut=EN_ATTENTE")).some((r) => r.id === rejected.id));
  await decide(user, rejected.id, "RETIRER", 403);
  // Rejected: the listing stays on the market and the author is told.
  assert.equal((await decide(admin, rejected.id, "REJETER")).statut, "REJETE");
  await decide(admin, rejected.id, "RETIRER", 409);
  seen.push([user, await notified(user, new RegExp("« " + car.titre + " » reste en ligne"))]);
  assert.equal((await call(user, "listings/" + car.id)).statut, "PUBLIEE");
  // Accepted: MS6 publishes ListingRemoved. MS1 withdraws the listing, MS4 the attached offer.
  const accepted = await report("FRAUDE");
  assert.equal((await decide(admin, accepted.id, "RETIRER")).statut, "ACCEPTE");
  await until(() => call(user, "listings/" + car.id), (l) => l.statut === "RETIREE", "MS1 must withdraw the listing");
  // "Retirée" is also how a seller pauses a listing: this one cannot be put back on the market.
  const withdrawn = await call(admin, "listings/" + car.id);
  assert.equal(withdrawn.retireeParModeration, true);
  const again = { vendeurId: 1, titre: withdrawn.titre, prix: withdrawn.prix, negociable: true, statut: "PUBLIEE", vehicule: withdrawn.vehicule };
  await call(admin, "listings/" + car.id, "PUT", again, 409);
  assert.equal((await call(admin, "listings/" + car.id)).statut, "RETIREE");
  await until(stock, (s) => s === undefined, "MS4 must deactivate the offer attached to the listing");
  await call(admin, "parts/offers", "POST", offered, 409);
  await report("FRAUDE", 409);
  const told = await notified(admin, new RegExp("« " + car.titre + " » a été retirée du marché : Validation"));
  assert.deepEqual([told.type, told.ecran], ["ListingRemoved", "Marché"]);
  seen.push([admin, told]);
  seen.push([user, await notified(user, new RegExp("« " + car.titre + " » a été retirée du marché\\. Merci"))]);
  // The scenario leaves the unread counters as it found them.
  for (const [token, note] of seen) await call(token, "notifications/" + note.id + "/read", "PUT");
  await call(admin, "notifications/" + seen[0][1].id + "/read", "PUT", undefined, 404);
  console.log(
    "Moderation: report, rejection, removal applied by MS1 and MS4 through RabbitMQ, notifications OK",
  );
}

if (process.argv.includes("--rental")) {
  const stamp = Date.now();
  const agency = (await call(admin, "pros/search?type=AGENCE_LOCATION")).find(
    (p) => p.raisonSociale === "AutoLoc Tunis",
  );
  assert.ok(agency, "MS5 must list the verified agency AutoLoc Tunis");
  const vehicle = (agenceId) => ({
    agenceId,
    marque: "Validation",
    modele: String(stamp),
    annee: 2024,
    categorie: "SUV",
    nbPlaces: 5,
    ville: "Tunis",
  });
  // A verified garage is not a rental agency: MS2 asks MS5 and refuses.
  const garage = (await call(admin, "pros/search?type=GARAGE"))[0];
  await call(admin, "rentals/vehicles", "POST", vehicle(garage.id), 403);
  const car = await call(admin, "rentals/vehicles", "POST", vehicle(agency.id), 201);
  const carPath = "rentals/vehicles/" + car.id;
  const price = { prixJour: 100, prixSemaine: 600, caution: 500, kmInclusParJour: 200 };
  await call(admin, carPath + "/pricing", "PUT", price);
  // Changing the price of a vehicle that already has one must work too.
  assert.equal((await call(admin, carPath + "/pricing", "PUT", price)).tarif.prixJour, 100);
  await call(user, carPath + "/pricing", "PUT", price, 403);

  const date = (offset) =>
    new Date(Date.now() + offset * 86_400_000).toISOString().slice(0, 10);
  const range = (from, to) => "&dateDebut=" + date(from) + "&dateFin=" + date(to);
  const search = (from, to) =>
    call(user, "rentals/vehicles/search?ville=tunis&categorie=SUV" + range(from, to));
  assert.ok((await search(0, 3)).some((v) => v.id === car.id));
  // MS2 -> MS5 with the token of the customer (OpenFeign through the circuit breaker).
  const seen = await call(user, carPath + "/agency");
  assert.deepEqual([seen.nom, seen.verified], ["AutoLoc Tunis", true]);

  const book = (from, to, expected = 201) =>
    call(
      user,
      "bookings",
      "POST",
      { vehiculeId: car.id, clientId: "999", dateDebut: date(from), dateFin: date(to) },
      expected,
    );
  await book(-1, 2, 400);
  // Starts today: MS2 hands a vehicle over from the first day of the booking only.
  const first = await book(0, 3);
  assert.equal(first.clientId, "2", "The customer is the profile of the token");
  assert.equal(first.statut, "EN_ATTENTE_PAIEMENT");
  assert.equal(Number(first.montantTotal), 300);
  assert.ok(first.paiementId, "MS6 must have opened the payment (MS2 -> MS6)");
  await book(1, 4, 409);
  assert.ok(!(await search(0, 3)).some((v) => v.id === car.id), "Booked dates are not offered");

  const booking = (id) => call(user, "bookings/" + id);
  const until = async (id, statut) => {
    for (let i = 0; i < 30 && (await booking(id)).statut !== statut; i++) await wait(500);
    assert.equal((await booking(id)).statut, statut);
  };
  const payment = async (id) =>
    (await call(user, "payments")).find((p) => p.reservationId === id);
  // Only its customer pays; MS6 publishes payment.completed and MS2 confirms the booking.
  await call(admin, "payments/" + first.paiementId + "/pay", "POST", {}, 403);
  const paid = await call(user, "payments/" + first.paiementId + "/pay", "POST", { methode: "CARTE" });
  assert.deepEqual([paid.statut, paid.total, paid.cautionStatut], ["COMPLETED", 800, "BLOQUEE"]);
  await until(first.id, "CONFIRMEE");

  // GET details: MS2 reads the agency in MS5 and the payment in MS6.
  const file = await call(user, "bookings/" + first.id + "/details");
  assert.deepEqual(
    [file.agence.nom, file.paiement.statut, file.prochaineEtape, file.avertissements],
    ["AutoLoc Tunis", "COMPLETED", "RETIRER_LE_VEHICULE", []],
  );

  const state = { kilometrage: 12000, niveauCarburant: 90 };
  await call(user, "bookings/" + first.id + "/checkin", "POST", state, 403);
  await call(admin, "bookings/" + first.id + "/checkin", "POST", state, 201);
  const running = await booking(first.id);
  assert.equal(running.statut, "EN_COURS");
  assert.ok(running.contrat.signe, "The contract is signed at check-in");
  await call(
    admin,
    "bookings/" + first.id + "/checkout",
    "POST",
    { kilometrage: 11000, niveauCarburant: 60 },
    400,
  );
  await call(
    admin,
    "bookings/" + first.id + "/checkout",
    "POST",
    { kilometrage: 12450, niveauCarburant: 60, dommages: "Rayure portière avant droite" },
    201,
  );
  assert.equal((await booking(first.id)).statut, "TERMINEE");
  // damage.reported (MS2 -> RabbitMQ -> MS6): the deposit is kept.
  for (let i = 0; i < 30 && (await payment(first.id)).cautionStatut !== "RETENUE"; i++)
    await wait(500);
  assert.equal((await payment(first.id)).cautionStatut, "RETENUE");

  // A paid booking that is cancelled is refunded (MS2 -> MS6).
  const second = await book(50, 52);
  await call(user, "payments/" + second.paiementId + "/pay", "POST", {});
  await until(second.id, "CONFIRMEE");
  await call(admin, "bookings/" + second.id + "/checkin", "POST", state, 409);
  // PUT vehicle: MS5 checks the new agency, MS6 refunds the first payment and opens another one.
  const other = await call(admin, "rentals/vehicles", "POST", vehicle(agency.id), 201);
  const otherPath = "rentals/vehicles/" + other.id;
  await call(admin, otherPath + "/pricing", "PUT", { ...price, prixJour: 150 });
  const changed = await call(user, "bookings/" + second.id + "/vehicle", "PUT", { vehiculeId: other.id });
  assert.deepEqual(
    [changed.vehiculeId, changed.statut, Number(changed.montantTotal)],
    [other.id, "EN_ATTENTE_PAIEMENT", 300],
  );
  assert.notEqual(changed.paiementId, second.paiementId);
  assert.equal((await call(user, "payments/" + second.paiementId)).statut, "REFUNDED");
  await call(user, "payments/" + changed.paiementId + "/pay", "POST", {});
  await until(second.id, "CONFIRMEE");
  assert.equal((await call(user, "bookings/" + second.id, "DELETE")).statut, "ANNULEE");
  assert.equal((await call(user, "payments/" + changed.paiementId)).statut, "REFUNDED");
  // An unpaid booking that is cancelled can no longer be paid.
  const third = await book(60, 61);
  await call(user, "bookings/" + third.id, "DELETE");
  await call(user, "payments/" + third.paiementId + "/pay", "POST", {}, 409);

  assert.ok((await call(admin, "bookings")).some((b) => b.id === first.id));
  assert.equal((await call(user, "bookings/history")).filter((b) => b.vehiculeId === car.id).length, 2);

  // professional.verified (MS5 -> RabbitMQ -> MS2): a suspended agency leaves the search and its
  // unpaid bookings are cancelled; everything comes back when MS5 reactivates it.
  const unpaid = await book(70, 72);
  const verification = "pros/" + agency.id + "/verification";
  await call(admin, verification, "PUT", { statut: "SUSPENDU", motif: "Contrôle MS2" });
  try {
    await until(unpaid.id, "ANNULEE");
    assert.ok(!(await search(80, 82)).some((v) => v.id === car.id));
    await book(80, 82, 409);
  } finally {
    await call(admin, verification, "PUT", { statut: "VERIFIE" });
  }
  for (let i = 0; i < 30 && !(await search(80, 82)).some((v) => v.id === car.id); i++) await wait(500);
  assert.ok((await search(80, 82)).some((v) => v.id === car.id));

  await call(admin, carPath + "/permanent", "DELETE", undefined, 409);
  await call(admin, carPath, "DELETE", undefined, 204);
  await call(admin, otherPath, "DELETE", undefined, 204);
  console.log(
    "Rental: agency check, booking, payment, RabbitMQ confirmation, file (MS5 + MS6), vehicle change, check-in/out, damage, refund and agency suspension OK",
  );
}

if (process.argv.includes("--suspension")) {
  const port = "aaaaaaaa-0000-0000-0000-000000000002";
  const garage = (await call(admin, "pros/all")).find((p) => p.publicId === port);
  const active = async () =>
    (await call(user, "garage-services")).some(
      (s) => s.garageId === port && s.active,
    );
  const expect = async (state, label) => {
    for (let i = 0; i < 30 && (await active()) !== state; i++) await wait(500);
    assert.equal(await active(), state, label);
  };
  const decide = (statut, motif) =>
    call(admin, "pros/" + garage.id + "/verification", "PUT", { statut, motif });
  if (garage.statut === "VERIFIE") await decide("SUSPENDU", "Contrôle annuel");
  assert.equal((await call(user, "business-profiles/" + port)).status, "SUSPENDED");
  await expect(false, "MS3 must deactivate the services of a suspended garage");
  await decide("VERIFIE");
  await expect(true, "MS3 must reactivate the services");
  console.log("Suspension: MS5 event applied by MS3, then reverted OK");
}
if (!process.argv.includes("--workflow")) process.exit(0);

const stamp = Date.now();
const car = await call(
  admin,
  "listings",
  "POST",
  {
    vendeurId: 1,
    titre: "Validation " + stamp,
    prix: 40000,
    negociable: true,
    statut: "PUBLIEE",
    vehicule: {
      marque: "BMW",
      modele: "M3",
      annee: 2018,
      kilometrage: 65000,
      carburant: "ESSENCE",
      immatriculation: String(stamp),
    },
  },
  201,
);
assert.equal(car.statut, "PUBLIEE");
const listing = "listings/" + car.id;
await call(
  user,
  listing + "/offers",
  "POST",
  { acheteurId: 1, montant: 35000 },
  403,
);
const thread = await call(user, listing + "/contact", "POST", {
  acheteurId: 2,
  message: "Essai possible ?",
});
const messages =
  "interactions/messagerie/conversations/" +
  thread.conversationId +
  "/messages";
await call(admin, messages, "POST", { contenu: "Oui, demain." }, 201);
await call(
  user,
  listing + "/offers",
  "POST",
  { acheteurId: 2, montant: 34000 },
  201,
);
const offer = await call(
  user,
  listing + "/offers",
  "POST",
  { acheteurId: 2, montant: 35000 },
  201,
);
const all = await call(admin, listing + "/offers");
assert.equal(all.filter((o) => o.statut === "EN_ATTENTE").length, 1);
assert.equal(all.filter((o) => o.statut === "EXPIREE").length, 1);
for (let i = 0; i < 20; i++) {
  const box = await call(user, messages);
  if (
    box.messages.some(
      (m) => m.type === "SYSTEME" && m.contenu.includes("35000"),
    )
  )
    break;
  if (i === 19) throw Error("RabbitMQ offer message missing");
  await wait(500);
}
console.log("Sales, Feign, messages and RabbitMQ OK");
const service = (await call(user, "garage-services")).find((s) => s.active);
const date = new Date(Date.now() + 86400000 * 7).toISOString().slice(0, 10);
const slots = await call(
  user,
  "workshop/garages/" +
    service.garageId +
    "/slots?serviceId=" +
    service.id +
    "&date=" +
    date,
);
assert.ok(slots.length);
const common = { garageServiceId: service.id, garageId: service.garageId };
const booking = {
  ...common,
  vehicleListingId: car.id,
  scheduledAt: slots[0],
  notes: "Révision",
};
const attempts = await Promise.all(
  [1, 2].map(() =>
    fetch(api + "appointments", {
      method: "POST",
      headers: {
        Authorization: "Bearer " + user,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(booking),
    }),
  ),
);
assert.deepEqual(
  attempts.map((result) => result.status).sort(),
  [201, 409],
  "Only one concurrent reservation may succeed",
);
const appointment = await attempts.find((result) => result.ok).json();
const repair = await call(
  user,
  "repair-requests/" + appointment.repairRequestId,
);
assert.equal(
  (await call(user, "repair-requests")).filter(
    (r) => r.vehicleListingId === car.id,
  ).length,
  1,
);
const path = "appointments/" + appointment.id;
// MS3 -> MS4 (OpenFeign): a part that does not fit the vehicle is refused, a compatible one is
// priced from the stock of MS4.
await call(
  admin,
  path + "/quote",
  "POST",
  { parts: [{ partId: await partId("FLT-001"), quantity: 1 }] },
  409,
);
const quote = await call(
  admin,
  path + "/quote",
  "POST",
  { parts: [{ partId: inStock.partId, quantity: 1 }] },
  201,
);
assert.equal(Number(quote.partsTotal), inStock.price, "The quote must add the part priced by MS4");
await call(user, "quotes/" + repair.id + "/decision", "PUT", {
  accepted: true,
});
await expectNotification(repair.id, "repair.request.status-changed");
await call(admin, path + "/status", "PUT", { status: "IN_PROGRESS" });
await call(
  admin,
  listing + "/offers/" + offer.id + "/accepter",
  "PUT",
  {},
  409,
);
await call(
  admin,
  path + "/intervention",
  "POST",
  { work: "Révision et filtre", mileageKm: 65010 },
  201,
);
const review = {
  appointmentId: appointment.id,
  rating: 5,
  comment: "Service rapide",
};
const reviewCount = async () =>
  (await call(user, "pros/search?type=GARAGE")).find(
    (p) => p.publicId === service.garageId,
  ).nombreAvis;
const reviewsBefore = await reviewCount();
await call(user, "reviews", "POST", review, 201);
await call(user, "reviews", "POST", review, 409);
assert.ok(
  (await call(user, "reviews/garages/" + service.garageId + "/summary"))
    .count >= 1,
);
// MS6 published review.posted: MS5 counts one more review for this professional.
for (let i = 0; i < 20 && (await reviewCount()) <= reviewsBefore; i++)
  await wait(500);
assert.equal(await reviewCount(), reviewsBefore + 1, "MS5 rating not updated");
assert.equal(
  (await call(user, listing + "/historique-entretien")).interventionsTerminees,
  1,
);
await call(admin, listing + "/offers/" + offer.id + "/accepter", "PUT", {});
assert.equal(
  (await call(admin, listing + "/sold", "PUT", {})).statut,
  "VENDUE",
);
console.log(
  "Booking, quote with stock check, completed repair, verified review and sale OK",
);
