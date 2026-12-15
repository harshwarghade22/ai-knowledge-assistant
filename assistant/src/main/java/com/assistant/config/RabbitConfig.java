package com.assistant.config;

import com.assistant.constant.QueueNames;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Ingestion topology. The API publishes to the "documents" exchange; the worker consumes
 * "document.ingestion". A message the worker rejects is routed to the dead-letter queue.
 * Spring declares all of these on RabbitMQ at startup if they don't exist.
 */
@Configuration
public class RabbitConfig {

    @Bean
    public DirectExchange documentsExchange() {
        return new DirectExchange(QueueNames.DOCUMENTS_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(QueueNames.DEAD_LETTER_EXCHANGE, true, false);
    }

    @Bean
    public Queue ingestionQueue() {
        return QueueBuilder.durable(QueueNames.INGESTION_QUEUE)
                .deadLetterExchange(QueueNames.DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(QueueNames.INGESTION_DLQ)
                .build();
    }

    @Bean
    public Queue ingestionDeadLetterQueue() {
        return QueueBuilder.durable(QueueNames.INGESTION_DLQ).build();
    }

    @Bean
    public Binding ingestionBinding() {
        return BindingBuilder.bind(ingestionQueue()).to(documentsExchange()).with(QueueNames.INGESTION_ROUTING_KEY);
    }

    @Bean
    public Binding deadLetterBinding() {
        return BindingBuilder.bind(ingestionDeadLetterQueue()).to(deadLetterExchange()).with(QueueNames.INGESTION_DLQ);
    }

    /** Messages travel as JSON; Spring Boot wires this converter into RabbitTemplate and listeners. */
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
