package com.conductor.api;

import com.conductor.llm.ClaudeAdapter;
import com.conductor.llm.LLMClientFactory;
import com.conductor.llm.OpenAIAdapter;
import com.conductor.llm.Pricing;
import com.conductor.persistence.InMemoryRunRepository;
import com.conductor.persistence.MySqlRunRepository;
import com.conductor.persistence.RunRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/** Entry point of the REST backend: mvn spring-boot:run */
@SpringBootApplication(scanBasePackages = "com.conductor.api")
public class ApiApplication {
    private static final Logger log = LoggerFactory.getLogger(ApiApplication.class);

    public static void main(String[] args) {
        SpringApplication.run(ApiApplication.class, args);
    }

    /** Reads provider settings (model names, prices, retry policy) from application.properties. */
    @Bean
    LLMClientFactory llmClientFactory(
            @Value("${conductor.claude.api-key:}") String claudeKey,
            @Value("${conductor.claude.model:claude-haiku-4-5}") String claudeModel,
            @Value("${conductor.claude.price-in-per-million:1.0}") double claudeIn,
            @Value("${conductor.claude.price-out-per-million:5.0}") double claudeOut,
            @Value("${conductor.openai.api-key:}") String openaiKey,
            @Value("${conductor.openai.model:gpt-4o-mini}") String openaiModel,
            @Value("${conductor.openai.price-in-per-million:0.15}") double openaiIn,
            @Value("${conductor.openai.price-out-per-million:0.60}") double openaiOut,
            @Value("${conductor.mock.delay-ms:0}") long delayMs,
            @Value("${conductor.flaky.failures:2}") int flakyFailures,
            @Value("${conductor.retry.attempts:3}") int retryAttempts,
            @Value("${conductor.retry.backoff-ms:300}") long backoffMs) {
        return new LLMClientFactory(new LLMClientFactory.Settings(
                claudeKey, claudeModel, ClaudeAdapter.DEFAULT_URL, new Pricing(claudeIn, claudeOut),
                openaiKey, openaiModel, OpenAIAdapter.DEFAULT_URL, new Pricing(openaiIn, openaiOut),
                delayMs, flakyFailures, retryAttempts, backoffMs));
    }

    /** Uses MySQL when reachable, otherwise falls back to memory so the demo never breaks. */
    @Bean
    RunRepository runRepository(@Value("${conductor.db.url}") String url,
                                @Value("${conductor.db.user}") String user,
                                @Value("${conductor.db.password}") String password) {
        try {
            RunRepository repo = new MySqlRunRepository(url, user, password);
            log.info("Run history is stored in MySQL.");
            return repo;
        } catch (RuntimeException e) {
            log.warn("=======================================================");
            log.warn(" MySQL not reachable ({})", e.getMessage());
            log.warn(" Falling back to IN-MEMORY history (lost on restart).");
            log.warn(" Check conductor.db.* in application.properties.");
            log.warn("=======================================================");
            return new InMemoryRunRepository();
        }
    }
}
