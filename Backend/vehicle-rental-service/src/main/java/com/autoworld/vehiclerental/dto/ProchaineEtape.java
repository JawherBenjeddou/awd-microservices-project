package com.autoworld.vehiclerental.dto;

/** Ce que le client doit faire ensuite, deduit de MS2 (statut), MS5 (agence) et MS6 (paiement). */
public enum ProchaineEtape {
	PAYER,
	ATTENDRE_CONFIRMATION,
	CHANGER_DE_VEHICULE,
	RETIRER_LE_VEHICULE,
	RENDRE_LE_VEHICULE,
	AUCUNE
}
