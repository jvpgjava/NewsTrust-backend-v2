package com.newstrust.infrastructure.adapter.out.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.data.audio.Audio;
import dev.langchain4j.data.image.Image;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.AudioContent;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.Content;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Implementacao de {@link ChatModel} do LangChain4j para qualquer API compativel
 * com OpenAI (/chat/completions), inspirada no OpenAiCompatibleLlmAdapter do MalhaAI.
 * Suporta mensagens de texto, imagem (data URI base64) e audio multimodal.
 */
public class OpenAiCompatibleChatModel implements ChatModel {

    private final String endpointUrl;
    private final String apiKey;
    private final String modelName;
    private final double temperature;
    private final Duration timeout;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public OpenAiCompatibleChatModel(String baseUrl,
                                     String apiKey,
                                     String modelName,
                                     double temperature,
                                     int timeoutSeconds) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("Base URL da API OpenAI-compatible nao pode ser vazia.");
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("API Key da API OpenAI-compatible nao pode ser vazia.");
        }
        if (modelName == null || modelName.isBlank()) {
            throw new IllegalArgumentException("Nome do modelo OpenAI-compatible nao pode ser vazio.");
        }
        String normalizedBase = baseUrl.trim().replaceAll("/+$", "");
        this.endpointUrl = normalizedBase.endsWith("/chat/completions")
                ? normalizedBase
                : normalizedBase + "/chat/completions";
        this.apiKey = apiKey.trim();
        this.modelName = modelName.trim();
        this.temperature = temperature;
        this.timeout = Duration.ofSeconds(Math.max(10, timeoutSeconds));
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.objectMapper = new ObjectMapper();
    }

    @Override
    public ChatResponse doChat(ChatRequest chatRequest) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("model", modelName);
            payload.put("temperature", temperature);
            payload.put("messages", toOpenAiMessages(chatRequest.messages()));

            String bodyJson = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpointUrl))
                    .timeout(timeout)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(bodyJson))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException(
                        "Provedor OpenAI-compatible retornou HTTP " + response.statusCode()
                                + ": " + truncate(response.body(), 240));
            }

            String text = extractAssistantContent(response.body());
            return ChatResponse.builder()
                    .aiMessage(AiMessage.from(text))
                    .build();
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao consultar provedor OpenAI-compatible: " + e.getMessage(), e);
        }
    }

    private List<Map<String, Object>> toOpenAiMessages(List<ChatMessage> messages) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ChatMessage msg : messages) {
            if (msg instanceof SystemMessage sys) {
                result.add(Map.of("role", "system", "content", sys.text()));
            } else if (msg instanceof AiMessage ai) {
                result.add(Map.of("role", "assistant", "content", ai.text() == null ? "" : ai.text()));
            } else if (msg instanceof UserMessage user) {
                result.add(toUserMessage(user));
            }
        }
        return result;
    }

    private Map<String, Object> toUserMessage(UserMessage user) {
        List<Content> contents = user.contents();
        if (contents.size() == 1 && contents.getFirst() instanceof TextContent tc) {
            return Map.of("role", "user", "content", tc.text());
        }
        List<Map<String, Object>> parts = new ArrayList<>();
        for (Content content : contents) {
            if (content instanceof TextContent tc) {
                parts.add(Map.of("type", "text", "text", tc.text()));
            } else if (content instanceof ImageContent ic) {
                Image img = ic.image();
                String url = img.url() != null
                        ? img.url().toString()
                        : "data:" + (img.mimeType() != null ? img.mimeType() : "image/png")
                                + ";base64," + img.base64Data();
                parts.add(Map.of(
                        "type", "image_url",
                        "image_url", Map.of("url", url)
                ));
            } else if (content instanceof AudioContent ac) {
                Audio audio = ac.audio();
                String mime = audio.mimeType() == null ? "audio/ogg" : audio.mimeType().toLowerCase(Locale.ROOT);
                String format = mime.contains("wav") ? "wav"
                        : mime.contains("mp3") || mime.contains("mpeg") ? "mp3"
                        : mime.contains("m4a") || mime.contains("mp4") ? "mp4"
                        : "ogg";
                parts.add(Map.of(
                        "type", "input_audio",
                        "input_audio", Map.of(
                                "data", audio.base64Data() == null ? "" : audio.base64Data(),
                                "format", format
                        )
                ));
            }
        }
        return Map.of("role", "user", "content", parts);
    }

    private String extractAssistantContent(String jsonBody) throws Exception {
        JsonNode root = objectMapper.readTree(jsonBody);
        JsonNode choices = root.path("choices");
        if (!choices.isArray() || choices.isEmpty()) {
            return "";
        }
        JsonNode message = choices.get(0).path("message");
        JsonNode content = message.path("content");
        if (content.isTextual() && !content.asText().isBlank()) {
            return content.asText();
        }
        JsonNode reasoning = message.path("reasoning_content");
        if (reasoning.isTextual() && !reasoning.asText().isBlank()) {
            return reasoning.asText();
        }
        return "";
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
