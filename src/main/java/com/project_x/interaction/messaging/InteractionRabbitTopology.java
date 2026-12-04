package com.project_x.interaction.messaging;

public final class InteractionRabbitTopology {

    public static final String EXCHANGE = "projectx.interaction.exchange";
    public static final String ROUTING_KEY = "property.interaction";
    public static final String QUEUE = "projectx.interaction.queue";

    public static final String RETRY_EXCHANGE = "projectx.interaction.retry.exchange";
    public static final String RETRY_30_SECONDS_ROUTING_KEY = "property.interaction.retry.30s";
    public static final String RETRY_5_MINUTES_ROUTING_KEY = "property.interaction.retry.5m";
    public static final String RETRY_30_MINUTES_ROUTING_KEY = "property.interaction.retry.30m";
    public static final String RETRY_30_SECONDS_QUEUE = "projectx.interaction.retry.30s.queue";
    public static final String RETRY_5_MINUTES_QUEUE = "projectx.interaction.retry.5m.queue";
    public static final String RETRY_30_MINUTES_QUEUE = "projectx.interaction.retry.30m.queue";

    public static final String DEAD_LETTER_EXCHANGE = "projectx.interaction.dead-letter.exchange";
    public static final String DEAD_LETTER_ROUTING_KEY = "property.interaction.dead";
    public static final String DEAD_LETTER_QUEUE = "projectx.interaction.dead-letter.queue";

    public static final String RETRY_COUNT_HEADER = "x-projectx-retry-count";
    public static final String LAST_FAILURE_HEADER = "x-projectx-last-failure";

    private InteractionRabbitTopology() {
    }
}
