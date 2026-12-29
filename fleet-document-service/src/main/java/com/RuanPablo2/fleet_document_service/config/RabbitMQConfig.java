package com.RuanPablo2.fleet_document_service.config;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.amqp.rabbit.retry.RepublishMessageRecoverer;
import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String DEAD_LETTER_QUEUE = "fleet.document.generate.queue.dlq";

    public static final String QUEUE_DOCUMENT_GENERATE = "fleet.document.generate.queue";
    public static final String EXCHANGE_QUOTE = "fleet.quote.events";
    public static final String ROUTING_KEY_APPROVED = "quote.approved.key";
    public static final String EXCHANGE_DOCUMENT = "fleet.document.events";

    @Bean
    public Queue documentQueue() {
        return new Queue(QUEUE_DOCUMENT_GENERATE, true);
    }

    @Bean
    public DirectExchange quoteExchange() {
        return new DirectExchange(EXCHANGE_QUOTE);
    }

    @Bean
    public Binding documentBinding(Queue documentQueue, DirectExchange quoteExchange) {
        return BindingBuilder.bind(documentQueue)
                .to(quoteExchange)
                .with(ROUTING_KEY_APPROVED);
    }

    @Bean
    public DirectExchange documentExchange() {
        return new DirectExchange(EXCHANGE_DOCUMENT);
    }

    @Bean
    public Jackson2JsonMessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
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
