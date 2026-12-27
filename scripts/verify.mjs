// Node 20+. Read-only by default. --workflow creates a sale, a booking and a review.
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
