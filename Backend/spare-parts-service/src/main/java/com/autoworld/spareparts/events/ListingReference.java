package com.autoworld.spareparts.events;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "parts_listing_references")
public class ListingReference {
    @Id
    private Long listingId;
    private boolean removed;

    protected ListingReference() {}

    public ListingReference(long listingId) {
        this.listingId = listingId;
    }

    public boolean removed() { return removed; }
    public void remove() { removed = true; }
}
