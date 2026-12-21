package com.example.payment.demoFraudInvestigation.fraudcase.knowledge;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.ArrayList;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/**
 * Local, deterministic, offline embedding model (hashed bag-of-words, L2-normalised).
 * The Anthropic starter exposes no embedding model, so this keeps RAG runnable without keys or network.
 * Query and documents MUST be embedded with the same model and dimension count.
 */
public class HashingEmbeddingModel implements EmbeddingModel {
    public static final String NAME = "local-hashing-bow-v1";
    private static final Set<String> STOP = Set.of("the", "and", "for", "are", "was", "were", "this", "that", "with", "from",
            "has", "have", "not", "but", "its", "any", "all", "can", "will", "should", "must", "into", "their", "then",
            "than", "when", "which", "what", "who", "how", "you", "your", "our", "out", "may", "also", "each", "per");
    private final int dimensions;

    public HashingEmbeddingModel(int dimensions) {
        this.dimensions = dimensions;
    }

    @Override
    public int dimensions() {
        return dimensions;
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<Embedding> out = new ArrayList<>();
        int i = 0;
        for (String text : request.getInstructions()) out.add(new Embedding(embed(text), i++));
        return new EmbeddingResponse(out);
    }

    @Override
    public float[] embed(Document document) {
        return embed(document.getText());
    }

    @Override
    public float[] embed(String text) {
        float[] v = new float[dimensions];
        for (String token : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (token.length() < 3 || STOP.contains(token)) continue;
            v[Math.floorMod(stem(token).hashCode() * 31 + 7, dimensions)] += 1f;
        }
        double norm = 0;
        for (float f : v) norm += f * f;
        norm = Math.sqrt(norm);
        if (norm > 0) for (int i = 0; i < v.length; i++) v[i] /= (float) norm;
        return v;
    }

    static String stem(String t) {
        if (t.length() > 5 && t.endsWith("ing")) return t.substring(0, t.length() - 3);
        if (t.length() > 4 && t.endsWith("ed")) return t.substring(0, t.length() - 2);
        if (t.length() > 4 && t.endsWith("es")) return t.substring(0, t.length() - 2);
        if (t.length() > 3 && t.endsWith("s")) return t.substring(0, t.length() - 1);
        return t;
    }
}
