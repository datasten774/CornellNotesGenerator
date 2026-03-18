package com.datasten.cornelln.service;

import com.datasten.cornelln.dto.AIAnalysisResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Service
public class AIService {

    private static final String API_URL = "https://api.anthropic.com/v1/messages";
    private static final String MODEL = "claude-opus-4-6";
    private static final String ANTHROPIC_VERSION = "2023-06-01";
    private static final String ANTHROPIC_BETA = "pdfs-2024-09-25";

    private static final String PROMPT = """
            Analyze the provided document/image carefully and respond ONLY with a valid JSON object \
            in this exact format (no markdown, no extra text):
            {
              "title": "A concise and descriptive title for the content",
              "summary": "A comprehensive summary of the main content and key arguments",
              "keywords": "comma-separated list of the most important keywords and concepts",
              "notes": "A short compendium with the most important points, structured as clear Cornell-style notes"
            }
            """;

    @Value("${anthropic.api-key}")
    private String apiKey;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newHttpClient();

    public AIAnalysisResult analyze(MultipartFile file) throws IOException {
        String base64Data = Base64.getEncoder().encodeToString(file.getBytes());
        String mediaType = file.getContentType();

        Map<String, Object> fileBlock = buildFileBlock(mediaType, base64Data);

        Map<String, Object> requestBody = Map.of(
                "model", MODEL,
                "max_tokens", 2048,
                "messages", List.of(
                        Map.of(
                                "role", "user",
                                "content", List.of(
                                        fileBlock,
                                        Map.of("type", "text", "text", PROMPT)
                                )
                        )
                )
        );

        String requestJson = objectMapper.writeValueAsString(requestBody);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(API_URL))
                .header("Content-Type", "application/json")
                .header("x-api-key", apiKey)
                .header("anthropic-version", ANTHROPIC_VERSION)
                .header("anthropic-beta", ANTHROPIC_BETA)
                .POST(HttpRequest.BodyPublishers.ofString(requestJson))
                .build();

        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Request to Claude API was interrupted", e);
        }

        if (response.statusCode() != 200) {
            throw new IOException("Claude API error " + response.statusCode() + ": " + response.body());
        }

        JsonNode responseNode = objectMapper.readTree(response.body());
        String content = responseNode.path("content").get(0).path("text").asText();

        // Strip potential markdown code fences Claude might include despite instructions
        content = content.strip();
        if (content.startsWith("```")) {
            content = content.replaceAll("(?s)^```[a-z]*\\n?", "").replaceAll("```\\s*$", "").strip();
        }

        JsonNode result = objectMapper.readTree(content);

        return new AIAnalysisResult(
                result.path("title").asText("Untitled"),
                result.path("notes").asText(""),
                result.path("keywords").asText(""),
                result.path("summary").asText("")
        );
    }

    private Map<String, Object> buildFileBlock(String mediaType, String base64Data) {
        if ("application/pdf".equals(mediaType)) {
            return Map.of(
                    "type", "document",
                    "source", Map.of(
                            "type", "base64",
                            "media_type", "application/pdf",
                            "data", base64Data
                    )
            );
        }
        return Map.of(
                "type", "image",
                "source", Map.of(
                        "type", "base64",
                        "media_type", mediaType != null ? mediaType : "image/jpeg",
                        "data", base64Data
                )
        );
    }
}
