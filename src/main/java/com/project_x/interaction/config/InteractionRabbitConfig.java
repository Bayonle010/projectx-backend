package com.project_x.interaction.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static com.project_x.interaction.messaging.InteractionRabbitTopology.DEAD_LETTER_EXCHANGE;
import static com.project_x.interaction.messaging.InteractionRabbitTopology.DEAD_LETTER_QUEUE;
import static com.project_x.interaction.messaging.InteractionRabbitTopology.DEAD_LETTER_ROUTING_KEY;
import static com.project_x.interaction.messaging.InteractionRabbitTopology.EXCHANGE;
import static com.project_x.interaction.messaging.InteractionRabbitTopology.QUEUE;
import static com.project_x.interaction.messaging.InteractionRabbitTopology.RETRY_30_MINUTES_QUEUE;
import static com.project_x.interaction.messaging.InteractionRabbitTopology.RETRY_30_MINUTES_ROUTING_KEY;
import static com.project_x.interaction.messaging.InteractionRabbitTopology.RETRY_30_SECONDS_QUEUE;
import static com.project_x.interaction.messaging.InteractionRabbitTopology.RETRY_30_SECONDS_ROUTING_KEY;
import static com.project_x.interaction.messaging.InteractionRabbitTopology.RETRY_5_MINUTES_QUEUE;
import static com.project_x.interaction.messaging.InteractionRabbitTopology.RETRY_5_MINUTES_ROUTING_KEY;
import static com.project_x.interaction.messaging.InteractionRabbitTopology.RETRY_EXCHANGE;
import static com.project_x.interaction.messaging.InteractionRabbitTopology.ROUTING_KEY;

@Configuration
public class InteractionRabbitConfig {

    @Bean
    DirectExchange interactionExchange() {
        return new DirectExchange(EXCHANGE, true, false);
    }

    @Bean
    Queue interactionQueue() {
        return QueueBuilder.durable(QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(DEAD_LETTER_ROUTING_KEY)
                .build();
    }

    @Bean
    Binding interactionBinding(
            Queue interactionQueue,
            DirectExchange interactionExchange
    ) {
        return BindingBuilder.bind(interactionQueue)
                .to(interactionExchange)
                .with(ROUTING_KEY);
    }

    @Bean
    DirectExchange interactionRetryExchange() {
        return new DirectExchange(RETRY_EXCHANGE, true, false);
    }

    @Bean
    Queue interactionRetry30SecondsQueue() {
        return retryQueue(RETRY_30_SECONDS_QUEUE, 30_000);
    }

    @Bean
    Queue interactionRetry5MinutesQueue() {
        return retryQueue(RETRY_5_MINUTES_QUEUE, 300_000);
    }

    @Bean
    Queue interactionRetry30MinutesQueue() {
        return retryQueue(RETRY_30_MINUTES_QUEUE, 1_800_000);
    }

    @Bean
    Binding interactionRetry30SecondsBinding(
            Queue interactionRetry30SecondsQueue,
            DirectExchange interactionRetryExchange
    ) {
        return BindingBuilder.bind(interactionRetry30SecondsQueue)
                .to(interactionRetryExchange)
                .with(RETRY_30_SECONDS_ROUTING_KEY);
    }

    @Bean
    Binding interactionRetry5MinutesBinding(
            Queue interactionRetry5MinutesQueue,
            DirectExchange interactionRetryExchange
    ) {
        return BindingBuilder.bind(interactionRetry5MinutesQueue)
                .to(interactionRetryExchange)
                .with(RETRY_5_MINUTES_ROUTING_KEY);
    }

    @Bean
    Binding interactionRetry30MinutesBinding(
            Queue interactionRetry30MinutesQueue,
            DirectExchange interactionRetryExchange
    ) {
        return BindingBuilder.bind(interactionRetry30MinutesQueue)
                .to(interactionRetryExchange)
                .with(RETRY_30_MINUTES_ROUTING_KEY);
    }

    @Bean
    DirectExchange interactionDeadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    @Bean
    Queue interactionDeadLetterQueue() {
        return QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
    }

    @Bean
    Binding interactionDeadLetterBinding(
            Queue interactionDeadLetterQueue,
            DirectExchange interactionDeadLetterExchange
    ) {
        return BindingBuilder.bind(interactionDeadLetterQueue)
                .to(interactionDeadLetterExchange)
                .with(DEAD_LETTER_ROUTING_KEY);
    }

    private Queue retryQueue(String name, int delayMilliseconds) {
        return QueueBuilder.durable(name)
                .ttl(delayMilliseconds)
                .deadLetterExchange(EXCHANGE)
                .deadLetterRoutingKey(ROUTING_KEY)
                .build();
    }
}
