package com.example.payment.demoFraudInvestigation.fraudcase.knowledge;

import com.example.payment.demoFraudInvestigation.fraudcase.config.CapstoneProperties;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.PolicyChunk;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.PolicyRetrieval;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/** Ingests approved policy documents, chunks them with metadata and serves Top-K / threshold similarity search. */
public class PolicyKnowledgeService {
    private static final Logger log = LoggerFactory.getLogger(PolicyKnowledgeService.class);
    private static final int MAX_CHUNK_CHARS = 1200;
    private static final Pattern HEADING = Pattern.compile("^##\\s+(?:(\\d+)(?:\\.(\\d+))?\\s+)?(.*)$");
    private static final List<String> REQUIRED = List.of("documentId", "version", "status", "owner", "effectiveDate", "approvedFor");

    public record DocumentInfo(String documentId, String version, String effectiveDate, String owner, String source,
                               Instant ingestedAt, int chunks, int quarantinedChunks) {}

    public record IngestResult(DocumentInfo document, String replacedVersion, List<String> quarantinedChunkIds) {}

    private final VectorStore store;
    private final CapstoneProperties.Retrieval retrieval;
    private final Clock clock;
    private final Map<String, DocumentInfo> documents = new ConcurrentHashMap<>();
    private final Map<String, List<String>> chunkIdsByDocument = new ConcurrentHashMap<>();

    public PolicyKnowledgeService(EmbeddingModel embeddingModel, CapstoneProperties.Retrieval retrieval, Clock clock) {
        this.store = SimpleVectorStore.builder(embeddingModel).build();
        this.retrieval = retrieval;
        this.clock = clock;
    }

    public synchronized IngestResult ingest(String source, String content) {
        Map<String, String> meta = new LinkedHashMap<>();
        List<String[]> sections = new ArrayList<>();
        String[] current = null;
        StringBuilder body = new StringBuilder();
        for (String line : content.split("\\R")) {
            Matcher m = HEADING.matcher(line);
            if (m.matches()) {
                if (current != null) { current[3] = body.toString().trim(); sections.add(current); }
                String number = m.group(1) == null ? "0" : m.group(1);
                String minor = m.group(2) == null ? "" : "." + m.group(2);
                current = new String[]{number + minor, m.group(3).trim(), m.group(1) == null ? "00" : String.format("%02d%d", Integer.parseInt(m.group(1)), m.group(2) == null ? 0 : Integer.parseInt(m.group(2))), ""};
                body.setLength(0);
            } else if (current == null) {
                int idx = line.indexOf(':');
                if (idx > 0) meta.put(line.substring(0, idx).trim(), line.substring(idx + 1).trim());
            } else {
                body.append(line).append('\n');
            }
        }
        if (current != null) { current[3] = body.toString().trim(); sections.add(current); }
        for (String key : REQUIRED) {
            if (meta.getOrDefault(key, "").isBlank()) throw new IllegalArgumentException("Policy document " + source + " is missing metadata: " + key);
        }
        if (!List.of("TRAINING_ONLY", "APPROVED").contains(meta.get("status"))) {
            throw new IllegalArgumentException("Policy document " + source + " is not approved (status=" + meta.get("status") + ")");
        }
        if (sections.isEmpty()) throw new IllegalArgumentException("Policy document " + source + " has no sections");

        String docId = meta.get("documentId");
        String prefix = meta.getOrDefault("chunkPrefix", docId.toLowerCase().replaceAll("[^a-z0-9]", ""));
        Instant now = clock.instant();
        List<Document> docs = new ArrayList<>();
        List<String> quarantined = new ArrayList<>();
        for (String[] s : sections) {
            List<String> parts = split(s[3]);
            for (int i = 0; i < parts.size(); i++) {
                String chunkId = prefix + "-" + s[2] + (i == 0 ? "" : "p" + (i + 1));
                if (InjectionDetector.suspicious(parts.get(i)) || InjectionDetector.suspicious(s[1])) {
                    quarantined.add(chunkId);
                    log.warn("Quarantined policy chunk {} from {}: instruction-like content", chunkId, source);
                    continue;
                }
                Map<String, Object> md = new LinkedHashMap<>();
                md.put("chunkId", chunkId);
                md.put("source", source);
                md.put("documentId", docId);
                md.put("version", meta.get("version"));
                md.put("effectiveDate", meta.get("effectiveDate"));
                md.put("owner", meta.get("owner"));
                md.put("status", meta.get("status"));
                md.put("section", s[0]);
                md.put("title", s[1]);
                md.put("ingestedAt", now.toString());
                docs.add(Document.builder().id(chunkId).text(s[1] + ". " + parts.get(i)).metadata(md).build());
            }
        }
        DocumentInfo previous = documents.get(docId);
        List<String> oldIds = chunkIdsByDocument.get(docId);
        if (oldIds != null && !oldIds.isEmpty()) store.delete(oldIds);
        if (!docs.isEmpty()) store.add(docs);
        chunkIdsByDocument.put(docId, docs.stream().map(Document::getId).toList());
        DocumentInfo info = new DocumentInfo(docId, meta.get("version"), meta.get("effectiveDate"), meta.get("owner"), source, now, docs.size(), quarantined.size());
        documents.put(docId, info);
        return new IngestResult(info, previous == null ? null : previous.version(), quarantined);
    }

    private static List<String> split(String text) {
        if (text.length() <= MAX_CHUNK_CHARS) return List.of(text);
        List<String> parts = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        for (String para : text.split("\\n\\s*\\n")) {
            if (sb.length() + para.length() > MAX_CHUNK_CHARS && sb.length() > 0) { parts.add(sb.toString().trim()); sb.setLength(0); }
            sb.append(para).append("\n\n");
        }
        if (sb.length() > 0) parts.add(sb.toString().trim());
        return parts;
    }

    /** Clears the index and re-ingests every resource matching the pattern. */
    public synchronized List<IngestResult> rebuild(String locationPattern) {
        clear();
        List<IngestResult> results = new ArrayList<>();
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver().getResources(locationPattern);
            java.util.Arrays.sort(resources, Comparator.comparing(r -> String.valueOf(r.getFilename())));
            for (Resource r : resources) {
                results.add(ingest(r.getFilename(), new String(r.getInputStream().readAllBytes(), StandardCharsets.UTF_8)));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Unable to read knowledge resources", e);
        }
        return results;
    }

    public synchronized void clear() {
        chunkIdsByDocument.values().forEach(ids -> { if (!ids.isEmpty()) store.delete(ids); });
        chunkIdsByDocument.clear();
        documents.clear();
    }

    public PolicyRetrieval search(String query) {
        return search(query, retrieval.topK(), retrieval.similarityThreshold());
    }

    public PolicyRetrieval search(String query, int topK, double threshold) {
        if (query == null || query.isBlank()) return new PolicyRetrieval(query, threshold, topK, List.of());
        List<Document> hits = store.similaritySearch(SearchRequest.builder().query(query).topK(topK).similarityThreshold(threshold).build());
        List<PolicyChunk> chunks = hits.stream().map(d -> {
            Map<String, Object> m = d.getMetadata();
            return new PolicyChunk(str(m, "chunkId"), str(m, "source"), str(m, "documentId"), str(m, "version"),
                    str(m, "section"), str(m, "title"), d.getScore() == null ? 0 : Math.round(d.getScore() * 1000) / 1000.0, d.getText());
        }).sorted(Comparator.comparingDouble(PolicyChunk::score).reversed()).toList();
        return new PolicyRetrieval(query, threshold, topK, chunks);
    }

    public List<DocumentInfo> documents() {
        return documents.values().stream().sorted(Comparator.comparing(DocumentInfo::documentId)).toList();
    }

    private static String str(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v == null ? null : v.toString();
    }
}
