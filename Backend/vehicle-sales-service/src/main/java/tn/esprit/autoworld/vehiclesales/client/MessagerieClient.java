package tn.esprit.autoworld.vehiclesales.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import tn.esprit.autoworld.vehiclesales.client.dto.ConversationDto;
import tn.esprit.autoworld.vehiclesales.client.dto.MessageSystemeRequest;
import tn.esprit.autoworld.vehiclesales.client.dto.OuvertureConversationRequest;
import tn.esprit.autoworld.vehiclesales.client.dto.OuvertureConversationResponse;

/**
 * Synchronous calls to the Messagerie module of MS6 (interaction-service, Node.js), found in
 * Eureka by its vipAddress "interaction-service".
 */
@FeignClient(name = "interaction-service")
public interface MessagerieClient {

	/** Opens the buyer/seller conversation about a listing, or returns the existing one. */
	@PostMapping("/api/interactions/messagerie/conversations")
	OuvertureConversationResponse ouvrirConversation(@RequestBody OuvertureConversationRequest request);

	/** Posts an AutoWorld system message in the buyer/seller conversation (opened if needed). */
	@PostMapping("/api/interactions/messagerie/conversations/systeme")
	ConversationDto envoyerMessageSysteme(@RequestBody MessageSystemeRequest request);
}
