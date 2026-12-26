import { Routes } from '@angular/router';
import { adminGuard } from './core/guards';

export const routes: Routes = [
  { path: '', loadComponent: () => import('./pages/home.page').then((m) => m.HomePage), title: 'AutoWorld · Accueil' },
  { path: 'profil', loadComponent: () => import('./pages/profile.page').then((m) => m.ProfilePage), title: 'Mon profil' },
  { path: 'vehicules', loadComponent: () => import('./pages/vehicles.page').then((m) => m.VehiclesPage), title: 'Mes véhicules' },
  { path: 'espace-pro', loadComponent: () => import('./pages/pro-space.page').then((m) => m.ProSpacePage), title: 'Espace pro' },
  { path: 'recherche', loadComponent: () => import('./pages/search.page').then((m) => m.SearchPage), title: 'Trouver un pro' },
  { path: 'pros/:id', loadComponent: () => import('./pages/pro-detail.page').then((m) => m.ProDetailPage), title: 'Fiche pro' },
  {
    path: 'admin',
    canActivate: [adminGuard],
    loadComponent: () => import('./pages/admin.page').then((m) => m.AdminPage),
    title: 'Vérification des pros',
  },
  { path: '**', redirectTo: '' },
];
