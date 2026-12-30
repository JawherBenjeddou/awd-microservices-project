package com.autoworld.repairmaintenance;

import com.autoworld.repairmaintenance.domain.MaintenanceAppointment;
import com.autoworld.repairmaintenance.messaging.RabbitConfig;
import com.autoworld.repairmaintenance.messaging.RepairEventsPublisher;
import com.autoworld.repairmaintenance.messaging.events.AppointmentReminderEvent;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import static org.mockito.Mockito.*;

class ReminderTest {
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final RepairEventsPublisher publisher = new RepairEventsPublisher(rabbit, 1440);

    @Test
    void dueReminderBypassesLongerTimers() {
        var appointment = new MaintenanceAppointment();
        appointment.setScheduledAt(LocalDateTime.now().plusHours(12));
        publisher.scheduleReminder(appointment);
        verify(rabbit).convertAndSend(eq(RabbitConfig.DLX_EXCHANGE),
            eq(RabbitConfig.REMINDER_ROUTING_KEY), any(AppointmentReminderEvent.class));
    }

    @Test
    void futureReminderUsesDelayQueue() {
        var appointment = new MaintenanceAppointment();
        appointment.setScheduledAt(LocalDateTime.now().plusDays(3));
        publisher.scheduleReminder(appointment);
        verify(rabbit).convertAndSend(eq(RabbitConfig.DELAY_EXCHANGE),
            eq(RabbitConfig.REMINDER_ROUTING_KEY), any(AppointmentReminderEvent.class), any(MessagePostProcessor.class));
    }
}
