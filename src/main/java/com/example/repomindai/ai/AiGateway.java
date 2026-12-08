package com.example.repomindai.ai;

import com.example.repomindai.config.AppProperties;
import com.example.repomindai.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * The only place that talks to model providers (any OpenAI-compatible API, through Spring AI).
 * Models are built only when keys exist, so the application starts without credentials.
 */
@Component
public class AiGateway {
    private static final Logger log = LoggerFactory.getLogger(AiGateway.class);
    private final AppProperties.Ai config;
    private final ChatModel chat;
    private final EmbeddingModel embeddings;

    public AiGateway(AppProperties properties) {
        this.config = properties.ai();
        this.chat = present(config.apiKey())
                ? OpenAiChatModel.builder()
                    .openAiApi(api(config.baseUrl(), config.apiKey()))
                    .defaultOptions(OpenAiChatOptions.builder().model(config.chatModel()).temperature(0.1).build())
                    .build()
                : null;
        this.embeddings = present(config.embeddingApiKey())
                ? new OpenAiEmbeddingModel(api(config.embeddingBaseUrl(), config.embeddingApiKey()), MetadataMode.EMBED,
                    OpenAiEmbeddingOptions.builder().model(config.embeddingModel()).build())
                : null;
    }

    public boolean chatAvailable() { return chat != null; }
    public boolean embeddingsAvailable() { return embeddings != null; }
    public String chatModelName() { return config.chatModel(); }
    public String embeddingModelName() { return config.embeddingModel(); }
    public String chatBaseUrl() { return config.baseUrl(); }
    public String embeddingBaseUrl() { return config.embeddingBaseUrl(); }

    public String complete(String system, String user) {
        if (chat == null) throw unavailable("No LLM provider is configured");
        try {
            return chat.call(new Prompt(List.of(new SystemMessage(system), new UserMessage(user))))
                    .getResult().getOutput().getText();
        } catch (RuntimeException e) {
            log.warn("LLM request failed: {}", e.getClass().getSimpleName());
            throw unavailable("The LLM provider request failed. Check the key, model, URL and quota.");
        }
    }

    public List<float[]> embed(List<String> texts) {
        if (embeddings == null) throw unavailable("No embedding provider is configured");
        try {
            return embeddings.embed(texts);
        } catch (RuntimeException e) {
            log.warn("Embedding request failed: {}", e.getClass().getSimpleName());
            throw unavailable("The embedding provider request failed");
        }
    }

    private static OpenAiApi api(String baseUrl, String key) {
        return OpenAiApi.builder().baseUrl(baseUrl).apiKey(key).build();
    }

    private static boolean present(String s) {
        return s != null && !s.isBlank();
    }

    private static ApiException unavailable(String message) {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, message);
    }
}
