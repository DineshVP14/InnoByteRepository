package com.hackathon.ai_code_generator.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.core.JsonParser;
import com.hackathon.ai_code_generator.dto.DesignSpecification;
import com.hackathon.ai_code_generator.dto.FileEntry;
import com.hackathon.ai_code_generator.dto.GeneratedCode;
import com.hackathon.ai_code_generator.dto.JiraStory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.List;

@Service
public class CodeGenerationService {

    private final AIService aiService;
    private final FileStorageService fileStorageService;

    public CodeGenerationService(AIService aiService, FileStorageService fileStorageService) {
        this.aiService = aiService;
        this.fileStorageService = fileStorageService;
    }

    public GeneratedCode generateFullStack(JiraStory story, DesignSpecification design) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        mapper.configure(JsonParser.Feature.ALLOW_UNQUOTED_CONTROL_CHARS, true);

        String springPrompt = buildSpringPrompt(story, design);
        String aiResponse = aiService.generateCode(springPrompt);
        String cleanSpringResponse = sanitizeResponse(aiResponse);
        JsonNode rootNodeSpring = mapper.readTree(cleanSpringResponse);
        List<FileEntry> springFiles;

        if (rootNodeSpring.isArray()) {
            // The response is a direct JSON array, as expected.
            springFiles = mapper.convertValue(rootNodeSpring, new TypeReference<>() {});
        } else if (rootNodeSpring.isObject()) {
            // 1. Check if the object itself is a single FileEntry (AI returned one object instead of an array)
            if (rootNodeSpring.has("filename") && rootNodeSpring.has("content")) {
                springFiles = java.util.List.of(mapper.convertValue(rootNodeSpring, FileEntry.class));
            } else {
                // 2. The response is a wrapper object, let's find the array within it.
                JsonNode arrayNode = null;
                var elements = rootNodeSpring.elements();
                while(elements.hasNext()) {
                    JsonNode element = elements.next();
                    if (element.isArray()) {
                        arrayNode = element;
                        break; // Use the first array found
                    }
                }
                if (arrayNode == null) throw new IOException("AI response was a JSON object but did not contain a JSON array. Response snippet: " + cleanSpringResponse.substring(0, Math.min(cleanSpringResponse.length(), 100)));
                springFiles = mapper.convertValue(arrayNode, new TypeReference<>() {});
            }
        } else {
            throw new IOException("AI response was not a valid JSON array or an object containing an array.");
        }

        // Similarly for React files (could also be multiple)
        String reactPrompt = buildReactPrompt(story, design);
        String reactResponse = aiService.generateCode(reactPrompt);
        String cleanResponse = sanitizeResponse(reactResponse);

        JsonNode rootNode = mapper.readTree(cleanResponse);
        List<FileEntry> reactFiles;

        if (rootNode.isArray()) {
            // The response is a direct JSON array, as expected.
            reactFiles = mapper.convertValue(rootNode, new TypeReference<>() {});
        } else if (rootNode.isObject()) {
            // 1. Check if the object itself is a single FileEntry (AI returned one object instead of an array)
            if (rootNode.has("filename") && rootNode.has("content")) {
                reactFiles = java.util.List.of(mapper.convertValue(rootNode, FileEntry.class));
            } else {
                // 2. The response is a wrapper object, let's find the array within it.
                JsonNode arrayNode = null;
                var elements = rootNode.elements();
                while(elements.hasNext()) {
                    JsonNode element = elements.next();
                    if (element.isArray()) {
                        arrayNode = element;
                        break; // Use the first array found
                    }
                }
                if (arrayNode == null) throw new IOException("AI response was a JSON object but did not contain a JSON array. Response snippet: " + cleanResponse.substring(0, Math.min(cleanResponse.length(), 100)));
                reactFiles = mapper.convertValue(arrayNode, new TypeReference<>() {});
            }
        } else {
            throw new IOException("AI response was not a valid JSON array or an object containing an array.");
        }


        // Save all files using FileStorageService
        fileStorageService.saveFiles(springFiles, "spring");
        fileStorageService.saveFiles(reactFiles, "react");

        // Optionally, still return a summary for preview
        return GeneratedCode.builder()
                .reactComponents("Generated " + reactFiles.size() + " files")
                .springEntities("Generated " + springFiles.size() + " files")
                .build();
    }

    private String sanitizeResponse(String response) {
        String result = response.trim();
        // Remove markdown start block
        if (result.contains("```json")) {
            result = result.substring(result.indexOf("```json") + 7);
        } else if (result.contains("```")) {
            result = result.substring(result.indexOf("```") + 3);
        }
        // Remove markdown end block
        if (result.contains("```")) {
            result = result.substring(0, result.lastIndexOf("```"));
        }
        return result.trim();
    }

    private String buildReactPrompt(JiraStory story, DesignSpecification design) {
        return String.format("""
                You are a strict code generation API. Generate React TypeScript components based on:
                User Story: %s
                Description: %s
                Acceptance Criteria: %s
                Create UI Components: %s
                Layout: %s
                Data Fields: %s
                
                STRICT OUTPUT RULES:
                1. Return ONLY a valid raw JSON array.
                2. Do NOT use Markdown formatting (no ```json or ```).
                3. Do NOT include any conversational text, explanations, or preamble.
                4. The response must be parseable by a standard JSON parser.
                
                Each element in the array must be an object with "filename" and "content".
                Use functional components with hooks, proper TypeScript interfaces, and Tailwind CSS classes.
                
                Example Response:
                [
                    {
                        "filename" : "Button.tsx",
                        "content" : "import React from 'react';\\n\\n..."
                    }
                ]
                """,
                story.getSummary(),
                story.getDescription(),
                story.getAcceptanceCriteria(),
                design.getComponents(),
                design.getLayout(),
                design.getDataFields()
        );
    }

    private String buildSpringPrompt(JiraStory story, DesignSpecification design) {
        return String.format("""
        You are a strict code generation API. Generate a complete Spring Boot application based on:
        User Story: %s
        Description: %s
        Acceptance Criteria: %s
        Data Fields: %s
        
        STRICT OUTPUT RULES:
                1. Return ONLY a valid raw JSON array.
                2. Do NOT use Markdown formatting (no ```json or ```).
                3. Do NOT include any conversational text, explanations, or preamble.
                4. The response must be parseable by a standard JSON parser.
       
        Each element in the array must be an object with "filename" and "content".
        Include all necessary files: entities, repositories, services, controllers, and any configuration.
        The content should be the full Java code.
        
                        Example Response:
                                [
                                    {
                                        "filename" : "User.java",
                                        "content" : "import jakarta.persistence.*;\\n\\n..."
                                    }
                                ]
        
        """,
                story.getSummary(),
                story.getDescription(),
                story.getAcceptanceCriteria(),
                design.getDataFields()
        );
    }
}
