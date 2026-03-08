package com.hackathon.ai_code_generator.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

@Service
public class AIService {

    @Value("${ai.base-url}")
    private String baseUrl;

    @Value("${ai.model}")
    private String model;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public AIService() {
        this.restTemplate = new RestTemplate();
        this.objectMapper = new ObjectMapper();
    }

    public String generateCode(String prompt) {
        boolean isGemini = baseUrl != null && baseUrl.contains("googleapis");
        String url;

        if (isGemini) {
            String apiKey = "";
            if (baseUrl.contains("key=")) {
                apiKey = baseUrl.substring(baseUrl.indexOf("key=") + 4).trim();
                if (apiKey.contains("&")) apiKey = apiKey.substring(0, apiKey.indexOf("&"));
            }

            String targetModel = "gemini-1.5-flash".equals(model) ? "gemini-3-flash-preview" : model;
            url = "https://generativelanguage.googleapis.com/v1beta/models/" + targetModel + ":generateContent?key=" + apiKey;
        } else {
            url = baseUrl + (baseUrl != null && baseUrl.contains("11434") ? "/api/generate" : "/v1/completions");
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> requestBody = new HashMap<>();

        if (isGemini) {
            // Gemini Request Structure
            Map<String, Object> part = new HashMap<>();
            part.put("text", prompt);
            Map<String, Object> content = new HashMap<>();
            content.put("parts", Collections.singletonList(part));
            requestBody.put("contents", Collections.singletonList(content));

            // Gemini Configuration for JSON mode
            Map<String, Object> generationConfig = new HashMap<>();
            generationConfig.put("response_mime_type", "application/json");
            requestBody.put("generationConfig", generationConfig);
        } else {
            // Ollama / LocalAI Structure
            requestBody.put("model", model);
            requestBody.put("prompt", prompt);
            requestBody.put("stream", false);
            requestBody.put("max_tokens", 4096);
            requestBody.put("temperature", 0.1);
            if (baseUrl != null && baseUrl.contains("11434")) {
                requestBody.put("format", "json");
            }
        }

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);

        // Parse response (differs between LocalAI and Ollama)
        try {
            JsonNode root = objectMapper.readTree(response.getBody());
            if (isGemini) {
                return root.path("candidates").get(0).path("content").path("parts").get(0).path("text").asText();
            }
            return root.get("response").asText(); // Ollama returns "response"
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse AI response", e);
        }
    }
}
