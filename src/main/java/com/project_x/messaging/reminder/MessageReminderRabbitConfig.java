package com.project_x.messaging.reminder;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static com.project_x.messaging.reminder.MessageReminderTopology.DELAY;
import static com.project_x.messaging.reminder.MessageReminderTopology.DUE_QUEUE;
import static com.project_x.messaging.reminder.MessageReminderTopology.DUE_ROUTING_KEY;
import static com.project_x.messaging.reminder.MessageReminderTopology.EXCHANGE;
import static com.project_x.messaging.reminder.MessageReminderTopology.WAIT_QUEUE;
import static com.project_x.messaging.reminder.MessageReminderTopology.WAIT_ROUTING_KEY;

/**
 * A delay without a plugin: the wait queue has no consumer, and an expired
 * message is dead-lettered back to the exchange with the due routing key.
 */
@Configuration
public class MessageReminderRabbitConfig {

    @Bean
    DirectExchange messageReminderExchange() {
        return new DirectExchange(EXCHANGE, true, false);
    }

    @Bean
    Queue messageReminderWaitQueue() {
        return QueueBuilder.durable(WAIT_QUEUE)
                .ttl((int) DELAY.toMillis())
                .deadLetterExchange(EXCHANGE)
                .deadLetterRoutingKey(DUE_ROUTING_KEY)
                .build();
    }

    @Bean
    Queue messageReminderDueQueue() {
        return QueueBuilder.durable(DUE_QUEUE).build();
    }

    @Bean
    Binding messageReminderWaitBinding(Queue messageReminderWaitQueue, DirectExchange messageReminderExchange) {
        return BindingBuilder.bind(messageReminderWaitQueue).to(messageReminderExchange).with(WAIT_ROUTING_KEY);
    }

    @Bean
    Binding messageReminderDueBinding(Queue messageReminderDueQueue, DirectExchange messageReminderExchange) {
        return BindingBuilder.bind(messageReminderDueQueue).to(messageReminderExchange).with(DUE_ROUTING_KEY);
    }
}
