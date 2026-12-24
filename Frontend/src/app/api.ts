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

export async function request<T>(
  token: string,
  path: string,
  method = 'GET',
  body?: unknown,
): Promise<T> {
  const result = await fetch('/api/' + path, {
    method,
    headers: {
      Authorization: 'Bearer ' + token,
      'Content-Type': 'application/json',
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const data = await result.json().catch(() => null);
  if (!result.ok) {
    if (result.status === 401) throw Error('Session expirée. Reconnectez-vous.');
    throw Error(
      data?.message ||
        data?.detail ||
        (
          {
            403: 'Accès réservé au propriétaire ou au professionnel.',
            404: 'Élément introuvable.',
            409: 'Cette action est déjà effectuée ou indisponible.',
            503: 'Service indisponible. Réessayez dans un instant.',
          } as Record<number, string>
        )[result.status] ||
        'Vérifiez les informations saisies.',
    );
  }
  return data;
}
