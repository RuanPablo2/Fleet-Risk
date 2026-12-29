package com.ruanpablo2.fleet_quote_service.config;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.amqp.rabbit.retry.RepublishMessageRecoverer;
import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String DEAD_LETTER_QUEUE = "quote.calculated.queue.dlq";

    public static final String EXCHANGE_NAME = "fleet.quote.events";
    public static final String QUEUE_QUOTE_CREATED = "quote.created.queue";
    public static final String ROUTING_KEY_QUOTE_CREATED = "quote.created.key";
    public static final String QUEUE_QUOTE_CALCULATED = "quote.calculated.queue";
    public static final String ROUTING_KEY_QUOTE_CALCULATED = "quote.calculated.key";

    @Bean
    public DirectExchange quoteExchange() {
        return new DirectExchange(EXCHANGE_NAME);
    }

    @Bean
    public Queue quoteCreatedQueue() {
        return new Queue(QUEUE_QUOTE_CREATED, true);
    }

    @Bean
    public Binding bindingQuoteCreated(Queue quoteCreatedQueue, DirectExchange quoteExchange) {
        return BindingBuilder.bind(quoteCreatedQueue).to(quoteExchange).with(ROUTING_KEY_QUOTE_CREATED);
    }

    @Bean
    public Jackson2JsonMessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public Queue quoteCalculatedQueue() {
        return new Queue(QUEUE_QUOTE_CALCULATED, true);
    }

    @Bean
    public Binding bindingQuoteCalculated(Queue quoteCalculatedQueue, DirectExchange quoteExchange) {
        return BindingBuilder.bind(quoteCalculatedQueue).to(quoteExchange).with(ROUTING_KEY_QUOTE_CALCULATED);
    }

    @Bean
    public Queue deadLetterQueue() {
        return new Queue(DEAD_LETTER_QUEUE, true);
    }

    @Bean
    public MessageRecoverer messageRecoverer(RabbitTemplate rabbitTemplate) {
        return new RepublishMessageRecoverer(rabbitTemplate, "", DEAD_LETTER_QUEUE);
    }
}
