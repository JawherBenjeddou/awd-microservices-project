const { vehicleSalesUrl } = require('../../config/env');
const { resolveServiceUrl } = require('../../services/serviceDiscovery');
const { HttpError } = require('../../services/httpError');

// Synchronous calls from MS6 to MS1 (vehicle-sales-service), found in Eureka.
const MS1 = 'VEHICLE-SALES-SERVICE';
const TIMEOUT_MS = 3000;

// GET /api/listings/{id} on MS1. Returns the listing, null if MS1 says 404, and throws a 503
// HttpError if MS1 cannot be reached.
async function trouverAnnonce(annonceId, authorization) {
  const baseUrl = resolveServiceUrl(MS1, vehicleSalesUrl);
  let response;
  try {
    response = await fetch(`${baseUrl}/api/listings/${annonceId}`, { headers: { Authorization: authorization }, signal: AbortSignal.timeout(TIMEOUT_MS) });
  } catch (error) {
    throw new HttpError(503, `Le service MS1 Vente est indisponible (${error.name})`, { service: 'MS1 Vente' });
  }
  if (response.status === 404) {
    return null;
  }
  if (!response.ok) {
    throw new HttpError(503, `Le service MS1 Vente a repondu HTTP ${response.status}`, { service: 'MS1 Vente' });
  }
  console.log(`[sync] MS6 -> MS1 GET ${baseUrl}/api/listings/${annonceId} : ${response.status}`);
  return response.json();
}

module.exports = { trouverAnnonce };
