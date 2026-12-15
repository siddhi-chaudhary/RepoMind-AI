package com.example.repomindai.assistant;

import com.example.repomindai.ai.AiGateway;
import com.example.repomindai.ai.PromptSafety;
import com.example.repomindai.dto.Dtos;
import com.example.repomindai.entity.*;
import com.example.repomindai.exception.ApiException;
import com.example.repomindai.repository.*;
import com.example.repomindai.retrieval.RetrievalService;
import com.example.repomindai.service.RepositoryService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AssistantService {
    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);
    /** Local models have small context windows and silently drop what does not fit, so the prompt is bounded. */
    private static final int MAX_SOURCE_CHARS = 4000;
    private static final int MAX_PROMPT_CHARS = 20000;
    /** Last thing the model reads, directly after the question, because small models weight the end of a prompt most. */
    static final String CITATION_REMINDER = """
            Instructions for your answer:
            - Answer only using the source excerpts provided above.
            - Cite every factual claim with its source marker, for example [S1].
            - Never invent citations or source references.
            - If the provided sources are not sufficient, say so explicitly.""";
    private static final Pattern MARKER = Pattern.compile("\\[S(\\d{1,6})]");
    private static final String NO_EVIDENCE = "I could not find enough evidence in the indexed code to answer that. "
            + "Try naming a class, method or file, or re-index the repository.";
    private static final String SYSTEM = """
            You answer questions about one source repository, using only the numbered sources provided.
            Cite every claim with its source marker, for example [S2]. Never invent files, classes, methods or line numbers.
            If the sources do not contain the answer, say that the evidence is insufficient.
            """ + PromptSafety.RULES;

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final RepositoryFileRepository files;
    private final CodeChunkRepository chunks;
    private final RepositoryService repositoryService;
    private final RetrievalService retrieval;
    private final AiGateway ai;
    private final ObjectMapper json;

    public AssistantService(ConversationRepository conversations, MessageRepository messages, RepositoryFileRepository files,
                            CodeChunkRepository chunks, RepositoryService repositoryService, RetrievalService retrieval,
                            AiGateway ai, ObjectMapper json) {
        this.conversations = conversations;
        this.messages = messages;
        this.files = files;
        this.chunks = chunks;
        this.repositoryService = repositoryService;
        this.retrieval = retrieval;
        this.ai = ai;
        this.json = json;
    }

    public List<Dtos.ConversationView> list(long userId, long repositoryId) {
        repositoryService.owned(userId, repositoryId);
        return conversations.findByUserIdAndRepositoryIdOrderByIdDesc(userId, repositoryId).stream()
                .map(Dtos.ConversationView::of).toList();
    }

    public Dtos.ConversationView create(long userId, Dtos.NewConversation request) {
        repositoryService.owned(userId, request.repositoryId());
        Conversation c = new Conversation();
        c.setUserId(userId);
        c.setRepositoryId(request.repositoryId());
        c.setTitle(request.title() == null || request.title().isBlank() ? "New conversation" : request.title().trim());
        return Dtos.ConversationView.of(conversations.save(c));
    }

    public List<Dtos.ChatMessage> messages(long userId, long conversationId) {
        owned(userId, conversationId);
        return messages.findByConversationIdOrderById(conversationId).stream().map(this::view).toList();
    }

    public void delete(long userId, long conversationId) {
        conversations.delete(owned(userId, conversationId));
    }

    public Dtos.ChatMessage ask(long userId, long conversationId, Dtos.Ask request) {
        Conversation conversation = owned(userId, conversationId);
        CodeRepository repo = repositoryService.owned(userId, conversation.getRepositoryId());
        List<Message> history = messages.findByConversationIdOrderById(conversationId);

        RepositoryFile selected = request.fileId() == null ? null
                : files.findByIdAndRepositoryId(request.fileId(), repo.getId()).orElseThrow(() -> ApiException.notFound("File"));
        List<CodeChunk> sources = selected == null ? repositorySources(repo, history, request.question())
                : fileSources(repo, selected, request.question());
        sources = withinBudget(sources);

        String answer;
        List<Dtos.Citation> citations = new ArrayList<>();
        if (sources.isEmpty()) {
            answer = NO_EVIDENCE;
        } else if (!ai.chatAvailable()) {
            answer = "AI answers are unavailable because no LLM provider is configured. "
                    + "These are the most relevant indexed excerpts for your question:";
            for (int i = 0; i < sources.size(); i++) citations.add(citation(i, sources.get(i)));
        } else {
            String prompt = prompt(history, sources, request.question(), selected == null ? null : selected.getPath());
            log.info("Assistant prompt: {} sources, {} characters, selected file: {}", sources.size(), prompt.length(),
                    selected == null ? "none" : selected.getPath());
            String raw = ai.complete(SYSTEM, prompt);
            Set<Integer> used = new TreeSet<>();
            Matcher m = MARKER.matcher(raw);
            StringBuilder clean = new StringBuilder();
            while (m.find()) {
                int n = Integer.parseInt(m.group(1));
                boolean real = n >= 1 && n <= sources.size();
                if (real) used.add(n);
                m.appendReplacement(clean, real ? "[S" + n + "]" : "[unverified reference removed]");
            }
            m.appendTail(clean);
            answer = clean.toString();
            for (int n : used) citations.add(citation(n - 1, sources.get(n - 1)));
            if (used.isEmpty()) {
                // Show what the model was given so the reader can check the answer against it.
                answer = "Warning: the model cited no source, so treat this answer as unverified. "
                        + "The excerpts it was given are listed below.\n\n" + answer;
                for (int i = 0; i < sources.size(); i++) citations.add(citation(i, sources.get(i)));
            }
        }

        save(conversationId, "USER", request.question(), List.of());
        Message reply = save(conversationId, "ASSISTANT", answer, citations);
        if (history.isEmpty()) {
            String q = request.question().strip();
            conversation.setTitle(q.length() > 80 ? q.substring(0, 80) : q);
            conversations.save(conversation);
        }
        return view(reply);
    }

    /** Repository-wide question: hybrid retrieval over every indexed chunk. */
    private List<CodeChunk> repositorySources(CodeRepository repo, List<Message> history, String question) {
        var found = retrieval.retrieve(repo, question, "HYBRID", c -> true, 8);
        // A follow-up such as "who calls it?" may need the previous question to retrieve anything.
        String previous = history.stream().filter(m -> m.getRole().equals("USER"))
                .reduce((a, b) -> b).map(Message::getContent).orElse("");
        if (found.hits().isEmpty() && !previous.isEmpty()) {
            found = retrieval.retrieve(repo, previous + " " + question, "HYBRID", c -> true, 8);
        }
        return found.hits().stream().map(RetrievalService.Hit::chunk).toList();
    }

    /** File question: only chunks of the selected file, never other files such as the README. */
    private List<CodeChunk> fileSources(CodeRepository repo, RepositoryFile file, String question) {
        long fileId = file.getId();
        List<CodeChunk> picked = new ArrayList<>(retrieval.retrieve(repo, question, "HYBRID", c -> c.getFileId() == fileId, 6)
                .hits().stream().map(RetrievalService.Hit::chunk).toList());
        if (picked.isEmpty()) picked.addAll(chunks.findByFileId(fileId));
        picked.sort(Comparator.comparingInt(CodeChunk::getStartLine));
        return picked.size() > 6 ? picked.subList(0, 6) : picked;
    }

    private static List<CodeChunk> withinBudget(List<CodeChunk> sources) {
        List<CodeChunk> kept = new ArrayList<>();
        int total = 0;
        for (CodeChunk c : sources) {
            total += Math.min(MAX_SOURCE_CHARS, c.getContent().length() + 8 * (c.getEndLine() - c.getStartLine() + 1));
            if (!kept.isEmpty() && total > MAX_PROMPT_CHARS) break;
            kept.add(c);
        }
        return kept;
    }

    static String prompt(List<Message> history, List<CodeChunk> sources, String question, String selectedPath) {
        StringBuilder out = new StringBuilder();
        if (selectedPath != null) {
            out.append("The user opened the assistant on the file ").append(selectedPath).append(". Every source below comes from that file. ")
                    .append("Answer about that file only.\n");
        }
        history.stream().skip(Math.max(0, history.size() - 6)).forEach(m -> {
            String text = m.getContent().length() > 1200 ? m.getContent().substring(0, 1200) : m.getContent();
            out.append("Earlier ").append(m.getRole()).append(": ").append(text.replace("[S", "[old S")).append('\n');
        });
        for (int i = 0; i < sources.size(); i++) {
            CodeChunk c = sources.get(i);
            String body = PromptSafety.numbered(c.getContent(), c.getStartLine());
            if (body.length() > MAX_SOURCE_CHARS) body = body.substring(0, MAX_SOURCE_CHARS);
            out.append("\nSource [S").append(i + 1).append("]\n").append(PromptSafety.wrap(c.getFilePath(), body)).append('\n');
        }
        // The reminder comes last, directly after the question, because small models weight the end of a prompt most.
        return out.append("\nQuestion: ").append(question).append("\n\n").append(CITATION_REMINDER).toString();
    }

    private static Dtos.Citation citation(int index, CodeChunk c) {
        return new Dtos.Citation("S" + (index + 1), c.getFileId(), c.getFilePath(), c.getStartLine(), c.getEndLine(), c.getCommitSha());
    }

    private Conversation owned(long userId, long id) {
        return conversations.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Conversation"));
    }

    private Message save(long conversationId, String role, String content, List<Dtos.Citation> citations) {
        Message m = new Message();
        m.setConversationId(conversationId);
        m.setRole(role);
        m.setContent(content);
        try {
            m.setCitationsJson(json.writeValueAsString(citations));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        return messages.save(m);
    }

    private Dtos.ChatMessage view(Message m) {
        try {
            List<Dtos.Citation> citations = m.getCitationsJson() == null ? List.of()
                    : json.readValue(m.getCitationsJson(), new TypeReference<List<Dtos.Citation>>() {});
            return new Dtos.ChatMessage(m.getId(), m.getRole(), m.getContent(), citations, m.getCreatedAt());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}



//package com.example.repomindai.assistant;
//
//import com.example.repomindai.ai.AiGateway;
//import com.example.repomindai.ai.PromptSafety;
//import com.example.repomindai.dto.Dtos;
//import com.example.repomindai.entity.*;
//import com.example.repomindai.exception.ApiException;
//import com.example.repomindai.repository.*;
//import com.example.repomindai.retrieval.RetrievalService;
//import com.example.repomindai.service.RepositoryService;
//import com.fasterxml.jackson.core.JsonProcessingException;
//import com.fasterxml.jackson.core.type.TypeReference;
//import com.fasterxml.jackson.databind.ObjectMapper;
//import org.slf4j.Logger;
//import org.slf4j.LoggerFactory;
//import org.springframework.stereotype.Service;
//
//import java.util.*;
//import java.util.regex.Matcher;
//import java.util.regex.Pattern;
//
//@Service
//public class AssistantService {
//    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);
//    /** Local models have small context windows and silently drop what does not fit, so the prompt is bounded. */
//    private static final int MAX_SOURCE_CHARS = 4000;
//    private static final int MAX_PROMPT_CHARS = 20000;
//    /** Last thing the model reads, directly after the question, because small models weight the end of a prompt most. */
//    static final String CITATION_REMINDER = """
//            Instructions for your answer:
//            - Answer only using the source excerpts provided above.
//            - End every factual claim and every bullet point with the marker of the source that directly supports it, for example [S1].
//            - Cite only a source that directly supports that exact claim. If no source supports a claim, leave the claim out.
//            - Never invent citations or source references.
//            - If the provided sources are not sufficient, say so explicitly.""";
//    /** Added to the same prompt for the single retry, when the first answer contained no valid citation. */
//    static final String RETRY_NOTICE = """
//
//            Your previous answer contained no valid source markers. Answer again.
//            End every factual claim and every bullet point with the marker of the one source that directly supports it, for example [S2].
//            Remove any claim that no source supports. If no source supports an answer, say that the sources are not sufficient.""";
//    private static final Pattern MARKER = Pattern.compile("\\[S(\\d{1,6})]");
//    private static final String NO_EVIDENCE = "I could not find enough evidence in the indexed code to answer that. "
//            + "Try naming a class, method or file, or re-index the repository.";
//    private static final String SYSTEM = """
//            You answer questions about one source repository, using only the numbered sources provided.
//            Cite every claim with its source marker, for example [S2]. Never invent files, classes, methods or line numbers.
//            If the sources do not contain the answer, say that the evidence is insufficient.
//            """ + PromptSafety.RULES;
//
//    private final ConversationRepository conversations;
//    private final MessageRepository messages;
//    private final RepositoryFileRepository files;
//    private final CodeChunkRepository chunks;
//    private final RepositoryService repositoryService;
//    private final RetrievalService retrieval;
//    private final AiGateway ai;
//    private final ObjectMapper json;
//
//    public AssistantService(ConversationRepository conversations, MessageRepository messages, RepositoryFileRepository files,
//                            CodeChunkRepository chunks, RepositoryService repositoryService, RetrievalService retrieval,
//                            AiGateway ai, ObjectMapper json) {
//        this.conversations = conversations;
//        this.messages = messages;
//        this.files = files;
//        this.chunks = chunks;
//        this.repositoryService = repositoryService;
//        this.retrieval = retrieval;
//        this.ai = ai;
//        this.json = json;
//    }
//
//    public List<Dtos.ConversationView> list(long userId, long repositoryId) {
//        repositoryService.owned(userId, repositoryId);
//        return conversations.findByUserIdAndRepositoryIdOrderByIdDesc(userId, repositoryId).stream()
//                .map(Dtos.ConversationView::of).toList();
//    }
//
//    public Dtos.ConversationView create(long userId, Dtos.NewConversation request) {
//        repositoryService.owned(userId, request.repositoryId());
//        Conversation c = new Conversation();
//        c.setUserId(userId);
//        c.setRepositoryId(request.repositoryId());
//        c.setTitle(request.title() == null || request.title().isBlank() ? "New conversation" : request.title().trim());
//        return Dtos.ConversationView.of(conversations.save(c));
//    }
//
//    public List<Dtos.ChatMessage> messages(long userId, long conversationId) {
//        owned(userId, conversationId);
//        return messages.findByConversationIdOrderById(conversationId).stream().map(this::view).toList();
//    }
//
//    public void delete(long userId, long conversationId) {
//        conversations.delete(owned(userId, conversationId));
//    }
//
//    public Dtos.ChatMessage ask(long userId, long conversationId, Dtos.Ask request) {
//        Conversation conversation = owned(userId, conversationId);
//        CodeRepository repo = repositoryService.owned(userId, conversation.getRepositoryId());
//        List<Message> history = messages.findByConversationIdOrderById(conversationId);
//
//        RepositoryFile selected = request.fileId() == null ? null
//                : files.findByIdAndRepositoryId(request.fileId(), repo.getId()).orElseThrow(() -> ApiException.notFound("File"));
//        List<CodeChunk> sources = selected == null ? repositorySources(repo, history, request.question())
//                : fileSources(repo, selected, request.question());
//        sources = withinBudget(sources);
//
//        String answer;
//        List<Dtos.Citation> citations = new ArrayList<>();
//        if (sources.isEmpty()) {
//            answer = NO_EVIDENCE;
//        } else if (!ai.chatAvailable()) {
//            answer = "AI answers are unavailable because no LLM provider is configured. "
//                    + "These are the most relevant indexed excerpts for your question:";
//            for (int i = 0; i < sources.size(); i++) citations.add(citation(i, sources.get(i)));
//        } else {
//            String prompt = prompt(history, sources, request.question(), selected == null ? null : selected.getPath());
//            log.info("Assistant prompt: {} sources, {} characters, selected file: {}", sources.size(), prompt.length(),
//                    selected == null ? "none" : selected.getPath());
//            Validated checked = validate(ai.complete(SYSTEM, prompt), sources.size());
//            if (checked.used().isEmpty()) {
//                // At most one retry, with the same sources and numbering. Nothing is ever attached on the model's behalf.
//                log.info("Assistant answer had no valid citation; retrying once");
//                try {
//                    Validated second = validate(ai.complete(SYSTEM, prompt + RETRY_NOTICE), sources.size());
//                    if (!second.used().isEmpty()) checked = second;
//                } catch (RuntimeException e) {
//                    log.warn("Assistant retry failed, keeping the first answer: {}", e.getClass().getSimpleName());
//                }
//            }
//            Set<Integer> used = checked.used();
//            answer = checked.text();
//            for (int n : used) citations.add(citation(n - 1, sources.get(n - 1)));
//            if (used.isEmpty()) {
//                // Show what the model was given so the reader can check the answer against it.
//                answer = "Warning: the model cited no source, so treat this answer as unverified. "
//                        + "The excerpts it was given are listed below.\n\n" + answer;
//                for (int i = 0; i < sources.size(); i++) citations.add(citation(i, sources.get(i)));
//            }
//        }
//
//        save(conversationId, "USER", request.question(), List.of());
//        Message reply = save(conversationId, "ASSISTANT", answer, citations);
//        if (history.isEmpty()) {
//            String q = request.question().strip();
//            conversation.setTitle(q.length() > 80 ? q.substring(0, 80) : q);
//            conversations.save(conversation);
//        }
//        return view(reply);
//    }
//
//    /** A model answer with markers that point at no source replaced, and the numbers of the sources it really cited. */
//    record Validated(String text, Set<Integer> used) {}
//
//    /** Checks only that each [S#] marker names a source that was sent. It does not check that the source supports the claim. */
//    static Validated validate(String raw, int sourceCount) {
//        Set<Integer> used = new TreeSet<>();
//        Matcher m = MARKER.matcher(raw);
//        StringBuilder clean = new StringBuilder();
//        while (m.find()) {
//            int n = Integer.parseInt(m.group(1));
//            boolean real = n >= 1 && n <= sourceCount;
//            if (real) used.add(n);
//            m.appendReplacement(clean, real ? "[S" + n + "]" : "[unverified reference removed]");
//        }
//        m.appendTail(clean);
//        return new Validated(clean.toString(), used);
//    }
//
//    /** Repository-wide question: hybrid retrieval over every indexed chunk. */
//    private List<CodeChunk> repositorySources(CodeRepository repo, List<Message> history, String question) {
//        var found = retrieval.retrieve(repo, question, "HYBRID", c -> true, 8);
//        // A follow-up such as "who calls it?" may need the previous question to retrieve anything.
//        String previous = history.stream().filter(m -> m.getRole().equals("USER"))
//                .reduce((a, b) -> b).map(Message::getContent).orElse("");
//        if (found.hits().isEmpty() && !previous.isEmpty()) {
//            found = retrieval.retrieve(repo, previous + " " + question, "HYBRID", c -> true, 8);
//        }
//        return found.hits().stream().map(RetrievalService.Hit::chunk).toList();
//    }
//
//    /** File question: only chunks of the selected file, never other files such as the README. */
//    private List<CodeChunk> fileSources(CodeRepository repo, RepositoryFile file, String question) {
//        long fileId = file.getId();
//        List<CodeChunk> picked = new ArrayList<>(retrieval.retrieve(repo, question, "HYBRID", c -> c.getFileId() == fileId, 6)
//                .hits().stream().map(RetrievalService.Hit::chunk).toList());
//        if (picked.isEmpty()) picked.addAll(chunks.findByFileId(fileId));
//        picked.sort(Comparator.comparingInt(CodeChunk::getStartLine));
//        return picked.size() > 6 ? picked.subList(0, 6) : picked;
//    }
//
//    private static List<CodeChunk> withinBudget(List<CodeChunk> sources) {
//        List<CodeChunk> kept = new ArrayList<>();
//        int total = 0;
//        for (CodeChunk c : sources) {
//            total += Math.min(MAX_SOURCE_CHARS, c.getContent().length() + 8 * (c.getEndLine() - c.getStartLine() + 1));
//            if (!kept.isEmpty() && total > MAX_PROMPT_CHARS) break;
//            kept.add(c);
//        }
//        return kept;
//    }
//
//    static String prompt(List<Message> history, List<CodeChunk> sources, String question, String selectedPath) {
//        StringBuilder out = new StringBuilder();
//        if (selectedPath != null) {
//            out.append("The user opened the assistant on the file ").append(selectedPath).append(". Every source below comes from that file. ")
//                    .append("Answer about that file only.\n");
//        }
//        history.stream().skip(Math.max(0, history.size() - 6)).forEach(m -> {
//            String text = m.getContent().length() > 1200 ? m.getContent().substring(0, 1200) : m.getContent();
//            out.append("Earlier ").append(m.getRole()).append(": ").append(text.replace("[S", "[old S")).append('\n');
//        });
//        for (int i = 0; i < sources.size(); i++) {
//            CodeChunk c = sources.get(i);
//            String body = PromptSafety.numbered(c.getContent(), c.getStartLine());
//            if (body.length() > MAX_SOURCE_CHARS) body = body.substring(0, MAX_SOURCE_CHARS);
//            out.append("\nSource [S").append(i + 1).append("]\n").append(PromptSafety.wrap(c.getFilePath(), body)).append('\n');
//        }
//        // The reminder comes last, directly after the question, because small models weight the end of a prompt most.
//        return out.append("\nQuestion: ").append(question).append("\n\n").append(CITATION_REMINDER).toString();
//    }
//
//    private static Dtos.Citation citation(int index, CodeChunk c) {
//        return new Dtos.Citation("S" + (index + 1), c.getFileId(), c.getFilePath(), c.getStartLine(), c.getEndLine(), c.getCommitSha());
//    }
//
//    private Conversation owned(long userId, long id) {
//        return conversations.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Conversation"));
//    }
//
//    private Message save(long conversationId, String role, String content, List<Dtos.Citation> citations) {
//        Message m = new Message();
//        m.setConversationId(conversationId);
//        m.setRole(role);
//        m.setContent(content);
//        try {
//            m.setCitationsJson(json.writeValueAsString(citations));
//        } catch (JsonProcessingException e) {
//            throw new IllegalStateException(e);
//        }
//        return messages.save(m);
//    }
//
//    private Dtos.ChatMessage view(Message m) {
//        try {
//            List<Dtos.Citation> citations = m.getCitationsJson() == null ? List.of()
//                    : json.readValue(m.getCitationsJson(), new TypeReference<List<Dtos.Citation>>() {});
//            return new Dtos.ChatMessage(m.getId(), m.getRole(), m.getContent(), citations, m.getCreatedAt());
//        } catch (JsonProcessingException e) {
//            throw new IllegalStateException(e);
//        }
//    }
//}


