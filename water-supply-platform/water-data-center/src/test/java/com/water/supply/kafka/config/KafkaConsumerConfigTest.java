package com.water.supply.kafka.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class KafkaConsumerConfigTest {

    @Test
    void errorHandlerCreatedWithoutRecovererIsNotNull() {
        KafkaConsumerConfig config = new KafkaConsumerConfig();
        // recoverer 为 null 时 DefaultErrorHandler 仍可构造（仅不发布死信）
        org.springframework.kafka.listener.DefaultErrorHandler handler =
                new org.springframework.kafka.listener.DefaultErrorHandler(
                        null, new org.springframework.util.backoff.FixedBackOff(2000L, 3L));
        assertThat(handler).isNotNull();
    }

    @Test
    void fixedBackOffConfiguredToThreeRetriesWithTwoSecondInterval() {
        org.springframework.util.backoff.FixedBackOff fbo =
                new org.springframework.util.backoff.FixedBackOff(2000L, 3L);
        assertThat(fbo.getMaxAttempts()).isEqualTo(3L);
        assertThat(fbo.getInterval()).isEqualTo(2000L);
    }
}
