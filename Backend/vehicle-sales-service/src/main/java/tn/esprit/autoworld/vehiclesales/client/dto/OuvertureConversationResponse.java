package tn.esprit.autoworld.vehiclesales.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Answer of MS6 when a conversation is opened: nouvelle is false when it already existed. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OuvertureConversationResponse(ConversationDto conversation, boolean nouvelle) {
}
