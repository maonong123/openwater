package org.openwater.mq;

/** 模块间事件总线。默认 Spring ApplicationEvent 实现；Kafka 由后续阶段的 profile 提供。 */
public interface EventPublisher {
    void publish(Object event);
}
