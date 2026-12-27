export interface Car {
  id: number;
  titre: string;
  prix: number;
  vendeurId: number;
  statut: string;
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
export interface Thread {
  id: number;
  annonceTitre: string;
  statut: string;
  dernierMessage?: Message;
}
export interface Message {
  id: number;
  auteurId: number;
  contenu: string;
  type: string;
}
export interface Offer {
  id: number;
  montant: number;
  statut: string;
  message: string;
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

function failure(status: number, data: { message?: string; detail?: string } | null) {
  if (status === 401) return new ApiError('Session expirée. Reconnectez-vous.', status);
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
