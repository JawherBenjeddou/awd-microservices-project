// Node 20+. Read-only by default. --workflow creates a sale, a booking and a review.
// --rental publishes a rental vehicle, books it twice, pays, checks it in and out with a damage,
// cancels the second booking, then withdraws the vehicle (MS2 with MS5, MS6 and RabbitMQ).
// --suspension suspends then reactivates the garage "Garage du Port" (MS5 → RabbitMQ → MS3):
// its open requests and appointments are cancelled, so it is a separate option.
import assert from "node:assert/strict";
import { setTimeout as wait } from "node:timers/promises";

const base = process.env.AUTOWORLD_URL || "http://localhost:4200";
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

assert.equal((await fetch(api + "listings")).status, 401);
const user = await login("user", process.env.AWD_USER_PASSWORD || "password");
const admin = await login("admin", process.env.AWD_ADMIN_PASSWORD || "admin");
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
assert.ok(Array.isArray(await call(user, "bookings/history")));
console.log("Rental: 401 without token, fleet reserved to agencies, payments reserved to MS2 OK");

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
await call(
  admin,
  path + "/quote",
  "POST",
  { parts: [{ partId: 102, quantity: 1 }] },
  201,
);
await call(user, "quotes/" + repair.id + "/decision", "PUT", {
  accepted: true,
});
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
