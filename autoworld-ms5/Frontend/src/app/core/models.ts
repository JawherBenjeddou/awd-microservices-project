export type TypeCompte = 'PARTICULIER' | 'PROFESSIONNEL';
export type TypePro = 'CONCESSIONNAIRE' | 'AGENCE_LOCATION' | 'GARAGE' | 'VENDEUR_PIECES';
export type StatutVerification = 'EN_ATTENTE' | 'VERIFIE' | 'REJETE' | 'SUSPENDU';
export type TypeDocument = 'REGISTRE_COMMERCE' | 'PATENTE' | 'PIECE_IDENTITE';
export type DayOfWeek = 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';

export interface Profile {
  id: number;
  keycloakId: string;
  nom: string;
  prenom: string;
  email: string;
  ville?: string;
  telephone?: string;
  typeCompte: TypeCompte;
  profilProId?: number | null;
  createdAt: string;
}

export interface CreateProfileRequest {
  nom: string;
  prenom: string;
  email?: string;
  ville?: string;
  telephone?: string;
  typeCompte?: TypeCompte;
}

export interface Vehicle {
  id: number;
  proprietaireId: number;
  immatriculation: string;
  vin?: string | null;
  marque: string;
  modele: string;
  annee?: number | null;
  kilometrage?: number | null;
}

export type VehicleRequest = Omit<Vehicle, 'id' | 'proprietaireId'>;

export interface DocumentVerification {
  id: number;
  type: TypeDocument;
  nomFichier: string;
  contentType: string;
  fichierUrl: string;
  dateDepot: string;
}

export interface Horaire {
  jour: DayOfWeek;
  ouverture: string;
  fermeture: string;
}

export interface Promotion {
  id: number;
  titre: string;
  description?: string;
  pourcentageRemise?: number | null;
  debut: string;
  fin: string;
  active: boolean;
  enCours: boolean;
}

export interface PromotionRequest {
  titre: string;
  description?: string;
  pourcentageRemise?: number | null;
  debut: string;
  fin: string;
}

export interface Pro {
  id: number;
  proprietaireId: number;
  raisonSociale: string;
  type: TypePro;
  description?: string;
  adresse?: string;
  ville: string;
  telephone?: string;
  latitude?: number | null;
  longitude?: number | null;
  noteMoyenne: number;
  nombreAvis: number;
  statut: StatutVerification;
  motifDecision?: string | null;
  dateDecision?: string | null;
  createdAt: string;
  documents: DocumentVerification[];
  horaires: Horaire[];
  promotions: Promotion[];
}

export interface ProRequest {
  raisonSociale: string;
  type: TypePro;
  description?: string;
  adresse?: string;
  ville: string;
  telephone?: string;
  latitude?: number | null;
  longitude?: number | null;
}

export interface ProSummary {
  id: number;
  raisonSociale: string;
  type: TypePro;
  ville: string;
  adresse?: string;
  telephone?: string;
  latitude?: number | null;
  longitude?: number | null;
  noteMoyenne: number;
  nombreAvis: number;
  statut: StatutVerification;
  distanceKm?: number | null;
}

export interface SearchParams {
  type?: TypePro | '';
  ville?: string;
  lat?: number | null;
  lng?: number | null;
  radiusKm?: number | null;
}

// ---------- French labels ----------
export const TYPE_PRO_LABELS: Record<TypePro, string> = {
  CONCESSIONNAIRE: 'Concessionnaire',
  AGENCE_LOCATION: 'Agence de location',
  GARAGE: 'Garage',
  VENDEUR_PIECES: 'Vendeur de pièces',
};

export const STATUT_LABELS: Record<StatutVerification, string> = {
  EN_ATTENTE: 'En attente',
  VERIFIE: 'Vérifié',
  REJETE: 'Rejeté',
  SUSPENDU: 'Suspendu',
};

export const DOCUMENT_LABELS: Record<TypeDocument, string> = {
  REGISTRE_COMMERCE: 'Registre de commerce',
  PATENTE: 'Patente',
  PIECE_IDENTITE: "Pièce d'identité",
};

export const DAYS: { value: DayOfWeek; label: string }[] = [
  { value: 'MONDAY', label: 'Lundi' },
  { value: 'TUESDAY', label: 'Mardi' },
  { value: 'WEDNESDAY', label: 'Mercredi' },
  { value: 'THURSDAY', label: 'Jeudi' },
  { value: 'FRIDAY', label: 'Vendredi' },
  { value: 'SATURDAY', label: 'Samedi' },
  { value: 'SUNDAY', label: 'Dimanche' },
];

export const TYPE_PRO_OPTIONS = Object.entries(TYPE_PRO_LABELS).map(([value, label]) => ({ value: value as TypePro, label }));
export const DOCUMENT_OPTIONS = Object.entries(DOCUMENT_LABELS).map(([value, label]) => ({ value: value as TypeDocument, label }));
