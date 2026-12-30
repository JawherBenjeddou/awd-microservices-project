export interface Car {
  id: number;
  titre: string;
  prix: number;
  vendeurId: number;
  statut: string;
  /** Set by MS1 once the moderation has removed the listing: its seller can no longer edit it. */
  retireeParModeration?: boolean | null;
  description: string;
  negociable: boolean;
  photos: { url: string }[];
  vehicule: {
    marque: string;
    modele: string;
    annee: number;
    kilometrage: number;
    carburant: string;
    immatriculation: string;
  };
}
export interface Service {
  id: string;
  garageId: string;
  name: string;
  basePrice: number;
  estimatedDurationMinutes: number;
  active: boolean;
}
export interface Booking {
  id: string;
  garageId: string;
  garageServiceName: string;
  scheduledAt: string;
  status: string;
  repairRequestId: string;
  vehicleBrand: string;
  vehicleModel: string;
  vehicleYear?: number | null;
  notes: string;
  mileageKm: number;
}
export interface Repair {
  id: string;
  problemDescription: string;
  status: string;
  quotedPrice: number;
  garageComment: string;
  vehicleListingId: number;
}
/** Part of MS4 that fits the vehicle of an appointment (GET parts/compatible). */
export interface CompatiblePart {
  partId: number;
  name: string;
  price: number;
  stock: number;
}
/** Notification MS6 keeps for the signed-in user; "ecran" names the screen it is about. */
export interface Notice {
  id: number;
  type: string;
  titre: string;
  message: string;
  ecran?: string | null;
  lue: boolean;
  creeLe: string;
}
/** Report of a listing, sent to the moderation of MS6. */
export interface Report {
  id: number;
  annonceId: number;
  annonceTitre: string;
  vendeurId: number;
  auteurId: string;
  motif: string;
  description?: string | null;
  statut: 'EN_ATTENTE' | 'ACCEPTE' | 'REJETE';
  commentaire?: string | null;
  decideLe?: string | null;
  creeLe: string;
}
/** Reasons MS6 accepts for a report, worded for the form. */
export const reasons: Record<string, string> = {
  FRAUDE: 'Fraude ou arnaque',
  PRIX_ABUSIF: 'Prix abusif',
  CONTENU_INAPPROPRIE: 'Contenu inapproprié',
  DOUBLON: 'Annonce en double',
  VEHICULE_INDISPONIBLE: 'Véhicule déjà vendu ou indisponible',
  AUTRE: 'Autre',
};
/** Conversation of the inbox: MS6 adds the caller's role and the live state of the listing (MS1). */
export interface Thread {
  id: number;
  annonceTitre: string;
  statut: string;
  role?: 'VENDEUR' | 'ACHETEUR';
  dernierMessageLe?: string;
  dernierMessage?: Message;
  annonce?: { id: number; titre: string; prix: number; statut: string } | null;
  /** NON: sold, withdrawn or deleted, MS6 refuses any new message. INCONNU: MS1 did not answer. */
  annonceDisponible?: 'OUI' | 'NON' | 'INCONNU';
}
export interface Message {
  id: number;
  auteurId: number;
  contenu: string;
  type: string;
  envoyeLe?: string;
}
export interface Offer {
  id: number;
  montant: number;
  statut: string;
  message: string;
  dateOffre?: string;
}
/** Maintenance report MS1 builds from the repair requests of MS3. */
export interface History {
  nombreInterventions: number;
  coutTotalEntretien: number;
  /** 0 to 100, null when the garages of the network never saw the vehicle. */
  scoreFiabilite: number | null;
  niveauFiabilite: string;
  recommandation: string;
  interventions: {
    id: string;
    date?: string;
    description?: string;
    prestation?: string;
    statut: string;
    prix?: number | null;
  }[];
}

/** French wording of the statuses and enum values the services return. */
const labels: Record<string, string> = {
  // MS1: listing, offer, fuel, reliability level
  BROUILLON: 'Brouillon',
  PUBLIEE: 'Disponible',
  RESERVEE: 'Réservée',
  VENDUE: 'Vendue',
  RETIREE: 'Retirée',
  EN_ATTENTE: 'En attente',
  ACCEPTEE: 'Acceptée',
  REFUSEE: 'Refusée',
  EXPIREE: 'Expirée',
  ESSENCE: 'Essence',
  DIESEL: 'Diesel',
  HYBRIDE: 'Hybride',
  ELECTRIQUE: 'Électrique',
  GPL: 'GPL',
  EXCELLENT: 'Excellent',
  BON: 'Bon',
  A_SURVEILLER: 'À surveiller',
  RISQUE: 'Risqué',
  // MS3: appointment and repair request
  REQUESTED: 'Demandé',
  CONFIRMED: 'Confirmé',
  IN_PROGRESS: 'En cours',
  COMPLETED: 'Terminé',
  CANCELLED: 'Annulé',
  NO_SHOW: 'Absent',
  SUBMITTED: 'Demande envoyée',
  QUOTED: 'Devis proposé',
  ACCEPTED: 'Devis accepté',
  REJECTED: 'Devis refusé',
  // MS6: conversation, report
  OUVERTE: 'Ouverte',
  ARCHIVEE: 'Archivée',
  ACCEPTE: 'Accepté · annonce retirée',
  REJETE: 'Rejeté',
};
/** An unknown value is shown as it is: a new status of a service never breaks a screen. */
export const label = (value?: string | null) => (value ? (labels[value] ?? value) : '');

const dayFormat = new Intl.DateTimeFormat('fr-FR', {
  weekday: 'short',
  day: 'numeric',
  month: 'short',
  year: 'numeric',
});
const stampFormat = new Intl.DateTimeFormat('fr-FR', {
  day: 'numeric',
  month: 'short',
  hour: '2-digit',
  minute: '2-digit',
});
/**
 * Date written without a zone ("2027-01-06T08:00:00" or "2027-01-06"), shown as it was written:
 * "mer. 6 janv. 2027 · 08:00". Nothing is converted, so a slot keeps the hour the garage chose.
 */
export function when(value?: string | null) {
  if (!value) return '';
  const [year, month, day] = value.slice(0, 10).split('-').map(Number);
  const time = value.slice(11, 16);
  return dayFormat.format(new Date(year, month - 1, day)) + (time ? ' · ' + time : '');
}
/** Instant with its zone ("2026-12-30T20:12:07.000Z"), shown in the zone of the browser. */
export function stamp(value?: string | null) {
  return value ? stampFormat.format(new Date(value)) : '';
}

export function newCar(): Car {
  return {
    id: 0,
    titre: '',
    prix: 0,
    vendeurId: 0,
    statut: 'PUBLIEE',
    description: '',
    negociable: true,
    photos: [],
    vehicule: {
      marque: '',
      modele: '',
      annee: 2020,
      kilometrage: 0,
      carburant: 'ESSENCE',
      immatriculation: '',
    },
  };
}

/** What a screen kept in its own component needs from the shell (App). */
export interface Shell {
  session: { token: string; profile: number; pro: boolean; admin: boolean };
  busy: boolean;
  /** success: the notice shown when the action ends well; a function when it depends on the outcome. */
  run(action: () => Promise<unknown>, success?: string | (() => string)): Promise<void>;
  /** Opens the page of a listing in "Marché", from another screen. */
  show?(listingId: number): void;
}
/**
 * Reloads a list as soon as the shell is free. The shell ignores an action started while another
 * one runs: a second choice made quickly in a select (arrow keys) would otherwise leave the list
 * of the first choice under the value of the second. Only the last choice is applied.
 */
export function whenFree(
  owner: { shell: Shell; waiting?: ReturnType<typeof setTimeout> },
  reload: () => void,
) {
  clearTimeout(owner.waiting);
  if (owner.shell.busy) owner.waiting = setTimeout(() => whenFree(owner, reload), 100);
  else reload();
}

/** Failed call: the message is ready to display, the status lets a screen treat 404 as "nothing yet". */
export class ApiError extends Error {
  constructor(
    message: string,
    readonly status: number,
  ) {
    super(message);
  }
}

/** Listing and offer fields as MS1 names them in a validation error, worded for the form. */
const fields: Record<string, string> = {
  titre: 'titre',
  prix: 'prix',
  description: 'description',
  montant: 'montant',
  message: 'message',
  'vehicule.marque': 'marque',
  'vehicule.modele': 'modèle',
  'vehicule.annee': 'année',
  'vehicule.kilometrage': 'kilométrage',
  'vehicule.immatriculation': 'immatriculation',
};

function failure(
  status: number,
  data: { message?: string; detail?: string; fieldErrors?: Record<string, string> } | null,
) {
  if (status === 401) return new ApiError('Session expirée. Reconnectez-vous.', status);
  const invalid = Object.keys(data?.fieldErrors ?? {});
  if (invalid.length)
    return new ApiError(
      'Vérifiez : ' + invalid.map((field) => fields[field] ?? field).join(', ') + '.',
      status,
    );
  return new ApiError(
    data?.message ||
      data?.detail ||
      (
        {
          403: 'Accès réservé au propriétaire ou au professionnel.',
          404: 'Élément introuvable.',
          409: 'Cette action est déjà effectuée ou indisponible.',
          413: 'Fichier trop volumineux.',
          503: 'Service indisponible. Réessayez dans un instant.',
        } as Record<number, string>
      )[status] ||
      'Vérifiez les informations saisies.',
    status,
  );
}

/** A FormData body is sent as multipart (file upload); anything else as JSON. */
export async function request<T>(
  token: string,
  path: string,
  method = 'GET',
  body?: unknown,
): Promise<T> {
  const form = body instanceof FormData;
  const result = await fetch('/api/' + path, {
    method,
    headers: {
      Authorization: 'Bearer ' + token,
      ...(form ? {} : { 'Content-Type': 'application/json' }),
    },
    body: body === undefined ? undefined : form ? body : JSON.stringify(body),
  });
  const data = await result.json().catch(() => null);
  if (!result.ok) throw failure(result.status, data);
  return data;
}

/** Protected file (verification document): fetched with the token, then opened from memory. */
export async function download(token: string, path: string): Promise<Blob> {
  const result = await fetch('/api/' + path, { headers: { Authorization: 'Bearer ' + token } });
  if (!result.ok) throw failure(result.status, await result.json().catch(() => null));
  return result.blob();
}
