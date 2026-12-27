package tn.esprit.autoworld.vehiclesales.service;

import tn.esprit.autoworld.vehiclesales.dto.ContactRequest;
import tn.esprit.autoworld.vehiclesales.dto.ContactResponse;
import tn.esprit.autoworld.vehiclesales.dto.InspectionRequest;
import tn.esprit.autoworld.vehiclesales.dto.InspectionResponse;

/** Puts a buyer in touch with the seller, and with a partner garage. */
public interface MiseEnRelationService {

	/** Sync feature 2 (MS6): opens the buyer/seller conversation about a listing. */
	ContactResponse contacterVendeur(Long annonceId, ContactRequest request);

	/** Sync feature 3 (MS3 + MS6): books a pre-purchase inspection and tells the seller. */
	InspectionResponse demanderInspection(Long annonceId, InspectionRequest request);
}
