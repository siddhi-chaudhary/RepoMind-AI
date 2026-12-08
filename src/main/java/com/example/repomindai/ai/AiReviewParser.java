package com.example.repomindai.ai;

import com.example.repomindai.review.AiFindingDraft;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Component
public class AiReviewParser {
    private final ObjectMapper json;

    public AiReviewParser(ObjectMapper json) {
        this.json = json.copy().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    /** Empty means the whole response was malformed. Individually broken entries become null and are rejected later. */
    public Optional<List<AiFindingDraft>> parse(String response) {
        if (response == null) return Optional.empty();
        String text = response.strip();
        if (text.startsWith("```")) text = text.replaceFirst("^```(?:json)?", "").replaceFirst("```$", "").strip();
        try {
            JsonNode findings = json.readTree(text).get("findings");
            if (findings == null || !findings.isArray()) return Optional.empty();
            List<AiFindingDraft> out = new ArrayList<>();
            for (JsonNode node : findings) {
                try {
                    out.add(json.treeToValue(node, AiFindingDraft.class));
                } catch (Exception invalidEntry) {
                    out.add(null);
                }
            }
            return Optional.of(out);
        } catch (Exception e) {
            return Optional.empty();
        }
    }
}
