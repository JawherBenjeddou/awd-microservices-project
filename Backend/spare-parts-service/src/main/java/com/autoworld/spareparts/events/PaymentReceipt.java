package com.autoworld.spareparts.events;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "parts_payment_receipts")
public class PaymentReceipt {
    @Id
    private String eventId;
    @Column(nullable = false, unique = true)
    private long paymentId;
    @Column(nullable = false)
    private long orderId;

    protected PaymentReceipt() {}

    public PaymentReceipt(String eventId, long paymentId, long orderId) {
        this.eventId = eventId;
        this.paymentId = paymentId;
        this.orderId = orderId;
    }
}
