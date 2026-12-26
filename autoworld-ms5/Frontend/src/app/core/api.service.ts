import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import {
  CreateProfileRequest, DocumentVerification, Horaire, Pro, ProRequest, ProSummary, Profile,
  Promotion, PromotionRequest, SearchParams, StatutVerification, TypeDocument, Vehicle, VehicleRequest,
} from './models';

/** MS5 REST client (through the Gateway). */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly base = environment.apiUrl;

  // ---------- Profiles ----------
  createProfile(body: CreateProfileRequest): Observable<Profile> {
    return this.http.post<Profile>(`${this.base}/api/profiles`, body);
  }

  myProfile(): Observable<Profile> {
    return this.http.get<Profile>(`${this.base}/api/profiles/me`);
  }

  updateMyProfile(body: Pick<Profile, 'nom' | 'prenom' | 'ville' | 'telephone'>): Observable<Profile> {
    return this.http.put<Profile>(`${this.base}/api/profiles/me`, body);
  }

  // ---------- Vehicles ----------
  myVehicles(): Observable<Vehicle[]> {
    return this.http.get<Vehicle[]>(`${this.base}/api/my-vehicles`);
  }

  addVehicle(body: VehicleRequest): Observable<Vehicle> {
    return this.http.post<Vehicle>(`${this.base}/api/my-vehicles`, body);
  }

  updateVehicle(id: number, body: VehicleRequest): Observable<Vehicle> {
    return this.http.put<Vehicle>(`${this.base}/api/my-vehicles/${id}`, body);
  }

  deleteVehicle(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/api/my-vehicles/${id}`);
  }

  // ---------- Pros ----------
  createPro(body: ProRequest): Observable<Pro> {
    return this.http.post<Pro>(`${this.base}/api/pros`, body);
  }

  myPro(): Observable<Pro> {
    return this.http.get<Pro>(`${this.base}/api/pros/me`);
  }

  getPro(id: number): Observable<Pro> {
    return this.http.get<Pro>(`${this.base}/api/pros/${id}`);
  }

  updatePro(id: number, body: ProRequest): Observable<Pro> {
    return this.http.put<Pro>(`${this.base}/api/pros/${id}`, body);
  }

  uploadDocument(proId: number, type: TypeDocument, file: File): Observable<DocumentVerification> {
    const form = new FormData();
    form.append('type', type);
    form.append('file', file);
    return this.http.post<DocumentVerification>(`${this.base}/api/pros/${proId}/documents`, form);
  }

  /** Secured download (token required) → Blob, then opened with an object URL. */
  downloadDocument(fichierUrl: string): Observable<Blob> {
    return this.http.get(`${this.base}${fichierUrl}`, { responseType: 'blob' });
  }

  setHours(proId: number, hours: Horaire[]): Observable<Pro> {
    return this.http.put<Pro>(`${this.base}/api/pros/${proId}/hours`, hours);
  }

  addPromotion(proId: number, body: PromotionRequest): Observable<Promotion> {
    return this.http.post<Promotion>(`${this.base}/api/pros/${proId}/promotions`, body);
  }

  togglePromotion(proId: number, promoId: number): Observable<Promotion> {
    return this.http.patch<Promotion>(`${this.base}/api/pros/${proId}/promotions/${promoId}/toggle`, {});
  }

  deletePromotion(proId: number, promoId: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/api/pros/${proId}/promotions/${promoId}`);
  }

  searchPros(p: SearchParams): Observable<ProSummary[]> {
    let params = new HttpParams();
    if (p.type) params = params.set('type', p.type);
    if (p.ville) params = params.set('ville', p.ville);
    if (p.lat != null && p.lng != null) {
      params = params.set('lat', p.lat).set('lng', p.lng);
      if (p.radiusKm) params = params.set('radiusKm', p.radiusKm);
    }
    return this.http.get<ProSummary[]>(`${this.base}/api/pros/search`, { params });
  }

  // ---------- Admin ----------
  pendingPros(): Observable<Pro[]> {
    return this.http.get<Pro[]>(`${this.base}/api/pros/pending`);
  }

  decide(proId: number, statut: StatutVerification, motif?: string): Observable<Pro> {
    return this.http.put<Pro>(`${this.base}/api/pros/${proId}/verification`, { statut, motif });
  }
}
