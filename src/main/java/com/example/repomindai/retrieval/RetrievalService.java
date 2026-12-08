package com.example.repomindai.retrieval;

import com.example.repomindai.ai.AiGateway;
import com.example.repomindai.config.AppProperties;
import com.example.repomindai.dto.Dtos;
import com.example.repomindai.entity.CodeChunk;
import com.example.repomindai.entity.CodeRepository;
import com.example.repomindai.entity.SearchHistory;
import com.example.repomindai.exception.ApiException;
import com.example.repomindai.repository.CodeChunkRepository;
import com.example.repomindai.repository.SearchHistoryRepository;
import com.example.repomindai.search.*;
import com.example.repomindai.service.RepositoryService;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Service
public class RetrievalService {
    private static final int CACHE_SIZE = 4;

    private record Corpus(Map<Long, CodeChunk> chunks, Bm25Index bm25, Map<Long, float[]> vectors) {}

    public record Hit(CodeChunk chunk, double score, Integer lexicalRank, Integer semanticRank) {}
    public record Result(String activeMode, String notice, List<Hit> hits) {}

    private final RepositoryService repositoryService;
    private final CodeChunkRepository chunkRepository;
    private final SearchHistoryRepository history;
    private final AiGateway ai;
    private final AppProperties.Search config;
    private final Map<String, Corpus> cache = Collections.synchronizedMap(new LinkedHashMap<String, Corpus>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Corpus> eldest) {
            return size() > CACHE_SIZE;
        }
    });

    public RetrievalService(RepositoryService repositoryService, CodeChunkRepository chunkRepository,
                            SearchHistoryRepository history, AiGateway ai, AppProperties properties) {
        this.repositoryService = repositoryService;
        this.chunkRepository = chunkRepository;
        this.history = history;
        this.ai = ai;
        this.config = properties.search();
    }

    public Dtos.SearchResponse search(long userId, Dtos.SearchRequest request) {
        CodeRepository repo = repositoryService.owned(userId, request.repositoryId());
        String mode = request.mode() == null ? "HYBRID" : request.mode().toUpperCase(Locale.ROOT);
        if (!Set.of("HYBRID", "LEXICAL", "SEMANTIC").contains(mode)) throw ApiException.badRequest("Unknown search type");
        Set<String> languages = request.language() == null || request.language().isBlank() ? Set.of()
                : Arrays.stream(request.language().toUpperCase(Locale.ROOT).split(",")).map(String::trim).collect(Collectors.toSet());
        String path = request.path() == null ? "" : request.path().toLowerCase(Locale.ROOT);
        Result result = retrieve(repo, request.query(), mode,
                c -> (languages.isEmpty() || languages.contains(c.getLanguage()))
                        && c.getFilePath().toLowerCase(Locale.ROOT).contains(path),
                request.limit() == null ? 20 : request.limit());

        SearchHistory entry = new SearchHistory();
        entry.setUserId(userId);
        entry.setRepositoryId(repo.getId());
        entry.setQueryText(request.query());
        entry.setMode(result.activeMode());
        entry.setResultCount(result.hits().size());
        history.save(entry);

        return new Dtos.SearchResponse(mode, result.activeMode(), result.notice(), result.hits().stream().map(h -> {
            CodeChunk c = h.chunk();
            return new Dtos.SearchHit(c.getFileId(), c.getFilePath(), c.getLanguage(), c.getStartLine(), c.getEndLine(),
                    c.getSymbolName(), snippet(c.getContent()), h.score(), h.lexicalRank(), h.semanticRank());
        }).toList());
    }

    /** The caller must already have verified that the user owns the repository. */
    public Result retrieve(CodeRepository repo, String query, String mode, Predicate<CodeChunk> filter, int limit) {
        Corpus corpus = corpus(repo);
        if (corpus.chunks().isEmpty()) return new Result("LEXICAL", "This repository has no indexed content yet.", List.of());

        String active = mode, notice = null;
        float[] queryVector = null;
        if (!mode.equals("LEXICAL")) {
            if (!ai.embeddingsAvailable()) {
                notice = "Semantic search is unavailable: no embedding provider is configured.";
            } else if (corpus.vectors().isEmpty()) {
                notice = "Semantic search is unavailable: re-index this repository to create embeddings.";
            } else {
                try {
                    queryVector = ai.embed(List.of(query)).get(0);
                } catch (ApiException e) {
                    notice = "Semantic search is unavailable: " + e.getMessage() + ".";
                }
            }
            if (queryVector == null) {
                active = "LEXICAL";
                notice += " Showing lexical (BM25) results only.";
            }
        }

        Predicate<Ranked> allowed = r -> filter.test(corpus.chunks().get(r.id()));
        List<Ranked> lexical = active.equals("SEMANTIC") ? List.of()
                : corpus.bm25().search(query, Integer.MAX_VALUE).stream().filter(allowed).limit(config.candidates()).toList();
        List<Ranked> semantic = queryVector == null ? List.of()
                : VectorMath.nearest(queryVector, corpus.vectors(), Integer.MAX_VALUE).stream()
                    .filter(r -> r.score() >= config.minSimilarity()).filter(allowed).limit(config.candidates()).toList();

        List<Ranked> ranked = switch (active) {
            case "HYBRID" -> ReciprocalRankFusion.fuse(lexical, semantic, config.rrfK(),
                    config.lexicalWeight(), config.semanticWeight(), limit);
            case "SEMANTIC" -> semantic.stream().limit(limit).toList();
            default -> lexical.stream().limit(limit).toList();
        };
        Map<Long, Integer> lexicalRanks = ranks(lexical), semanticRanks = ranks(semantic);
        return new Result(active, notice, ranked.stream().map(r -> new Hit(corpus.chunks().get(r.id()), r.score(),
                lexicalRanks.get(r.id()), semanticRanks.get(r.id()))).toList());
    }

    private Corpus corpus(CodeRepository repo) {
        String key = repo.getId() + ":" + repo.getLastIndexedAt() + ":" + ai.embeddingModelName();
        boolean stable = repo.getIndexStatus().equals("INDEXED");
        Corpus cached = stable ? cache.get(key) : null;
        if (cached != null) return cached;
        Map<Long, CodeChunk> chunks = new HashMap<>();
        Map<Long, String> documents = new HashMap<>();
        Map<Long, float[]> vectors = new HashMap<>();
        for (CodeChunk c : chunkRepository.findByRepositoryId(repo.getId())) {
            chunks.put(c.getId(), c);
            documents.put(c.getId(), c.getFilePath() + " " + c.getSymbolName() + "\n" + c.getContent());
            if (c.getEmbedding() != null && ai.embeddingModelName().equals(c.getEmbeddingModel())) {
                vectors.put(c.getId(), VectorMath.fromBytes(c.getEmbedding()));
            }
        }
        // Partial embeddings would silently bias ranking, so vectors are used only when complete.
        boolean complete = vectors.size() == chunks.size();
        Corpus corpus = new Corpus(chunks, new Bm25Index(documents, config.bm25K1(), config.bm25B()),
                complete ? vectors : Map.of());
        if (stable) cache.put(key, corpus);
        return corpus;
    }

    private static Map<Long, Integer> ranks(List<Ranked> list) {
        Map<Long, Integer> out = new HashMap<>();
        for (int i = 0; i < list.size(); i++) out.put(list.get(i).id(), i + 1);
        return out;
    }

    private static String snippet(String content) {
        return content.lines().limit(14).collect(Collectors.joining("\n"));
    }
}
