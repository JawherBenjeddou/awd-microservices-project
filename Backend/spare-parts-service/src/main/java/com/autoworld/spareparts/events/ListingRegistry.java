package com.autoworld.spareparts.events;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ListingRegistry {
    private final EntityManager entities;

    public ListingRegistry(EntityManager entities) {
        this.entities = entities;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public ListingReference lock(long id) {
        var reference = entities.find(ListingReference.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (reference == null) {
            reference = new ListingReference(id);
            entities.persist(reference);
            // Concurrent first-use collisions roll back. The rejected request or message can be retried.
            entities.flush();
        }
        return reference;
    }
}
