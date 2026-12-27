package com.autoworld.profile.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.autoworld.profile.messaging.event.RepairCompletedEvent;
import com.autoworld.profile.messaging.event.ReviewPostedEvent;
import com.autoworld.profile.messaging.event.VehicleSoldEvent;
import com.autoworld.profile.service.ProService;
import com.autoworld.profile.service.VehicleService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Events consumed by MS5. */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProfileEventListeners {

    private final VehicleService vehicleService;
    private final ProService proService;

    /** MS1 → MS5: the vehicle is transferred to the buyer (or removed from the seller's garage). */
    @RabbitListener(queues = "${autoworld.rabbit.vehicle-sold-queue}")
    public void onVehicleSold(VehicleSoldEvent event) {
        log.info("VehicleSold received: listing={} vin={}", event.listingId(), event.vin());
        vehicleService.handleVehicleSold(event);
    }

    /** MS3 → MS5: update the mileage recorded at the garage. */
    @RabbitListener(queues = "${autoworld.rabbit.repair-completed-queue}")
    public void onRepairCompleted(RepairCompletedEvent event) {
        log.info("RepairCompleted received: vehicule={} km={}", event.vehiculeId(), event.kilometrage());
        vehicleService.handleRepairCompleted(event);
    }

    /** MS6 → MS5: recompute the pro's average rating. */
    @RabbitListener(queues = "${autoworld.rabbit.review-posted-queue}")
    public void onReviewPosted(ReviewPostedEvent event) {
        log.info("ReviewPosted received: pro={} note={}", event.profilProId(), event.note());
        proService.applyReview(event);
    }
}
