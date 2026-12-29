package com.ruanpablo2.fleet_quote_service.config;

import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.AbstractMessageListenerContainer;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@SpringBootTest(properties = {"GEMINI_API_KEY=test", "spring.rabbitmq.listener.simple.retry.initial-interval=1ms"})
@ActiveProfiles("test")
class DeadLetterQueueTest {

    @Autowired
    private RabbitListenerEndpointRegistry registry;

    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    @Test
    void failingMessage_ShouldMoveToDeadLetterQueueInsteadOfBeingRequeued() {
        var container = (AbstractMessageListenerContainer) registry.getListenerContainers().iterator().next();
        assertArrayEquals(new String[]{"quote.calculated.queue"}, container.getQueueNames());
        Message message = MessageBuilder.withBody("{invalid".getBytes())
                .setContentType("application/json")
                .build();

        ReflectionTestUtils.invokeMethod(container, "executeListener", mock(Channel.class), message);

        verify(rabbitTemplate).send(eq(""), eq("quote.calculated.queue.dlq"), any(Message.class));
    }
}
