package com.autoworld.profile.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Shared topic exchange "autoworld.events" + the 3 durable queues consumed by MS5.
 * Durable queues = if MS5 is down, events wait in RabbitMQ until it comes back.
 */
@Configuration
public class RabbitConfig {

    @Value("${autoworld.rabbit.exchange}")
    private String exchange;

    @Value("${autoworld.rabbit.vehicle-sold-queue}")
    private String vehicleSoldQueueName;
    @Value("${autoworld.rabbit.vehicle-sold-key}")
    private String vehicleSoldKey;

    @Value("${autoworld.rabbit.repair-completed-queue}")
    private String repairCompletedQueueName;
    @Value("${autoworld.rabbit.repair-completed-key}")
    private String repairCompletedKey;

    @Value("${autoworld.rabbit.review-posted-queue}")
    private String reviewPostedQueueName;
    @Value("${autoworld.rabbit.review-posted-key}")
    private String reviewPostedKey;

    @Value("${autoworld.rabbit.business-exchange}")
    private String businessExchange;

    @Bean
    public TopicExchange autoworldExchange() {
        return new TopicExchange(exchange, true, false);
    }

    /** "autoworld.profiles": MS5 publishes the status of a pro here, MS3 listens (same declaration as MS3). */
    @Bean
    public TopicExchange businessExchange() {
        return new TopicExchange(businessExchange, true, false);
    }

    @Bean
    public Queue vehicleSoldQueue() {
        return QueueBuilder.durable(vehicleSoldQueueName).build();
    }

    @Bean
    public Queue repairCompletedQueue() {
        return QueueBuilder.durable(repairCompletedQueueName).build();
    }

    @Bean
    public Queue reviewPostedQueue() {
        return QueueBuilder.durable(reviewPostedQueueName).build();
    }

    @Bean
    public Binding vehicleSoldBinding() {
        return BindingBuilder.bind(vehicleSoldQueue()).to(autoworldExchange()).with(vehicleSoldKey);
    }

    @Bean
    public Binding repairCompletedBinding() {
        return BindingBuilder.bind(repairCompletedQueue()).to(autoworldExchange()).with(repairCompletedKey);
    }

    @Bean
    public Binding reviewPostedBinding() {
        return BindingBuilder.bind(reviewPostedQueue()).to(autoworldExchange()).with(reviewPostedKey);
    }

    /**
     * JSON messages. INFERRED = the target type comes from the @RabbitListener parameter,
     * so other services do not need to share our Java class names.
     */
    @Bean
    public MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(objectMapper);
        converter.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        return converter;
    }
}
