package com.example.repomindai.assistant;

import com.example.repomindai.ai.AiGateway;
import com.example.repomindai.dto.Dtos;
import com.example.repomindai.entity.*;
import com.example.repomindai.repository.*;
import com.example.repomindai.retrieval.RetrievalService;
import com.example.repomindai.service.RepositoryService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AssistantFileContextTest {
    private final ConversationRepository conversations = mock(ConversationRepository.class);
    private final MessageRepository messages = mock(MessageRepository.class);
    private final RepositoryFileRepository files = mock(RepositoryFileRepository.class);
    private final CodeChunkRepository chunks = mock(CodeChunkRepository.class);
    private final RepositoryService repositoryService = mock(RepositoryService.class);
    private final RetrievalService retrieval = mock(RetrievalService.class);
    private final AiGateway ai = mock(AiGateway.class);
    private final AssistantService service = new AssistantService(conversations, messages, files, chunks,
            repositoryService, retrieval, ai, new ObjectMapper());
    private final CodeRepository repo = new CodeRepository();

    private static CodeChunk chunk(long id, long fileId, String path, String content) {
        CodeChunk c = new CodeChunk();
        ReflectionTestUtils.setField(c, "id", id);
        c.setFileId(fileId);
        c.setFilePath(path);
        c.setContent(content);
        c.setStartLine(1);
        c.setEndLine(3);
        c.setCommitSha("abc");
        return c;
    }

    private void setUp() {
        ReflectionTestUtils.setField(repo, "id", 1L);
        Conversation conversation = new Conversation();
        conversation.setRepositoryId(1);
        when(conversations.findByIdAndUserId(7, 1)).thenReturn(Optional.of(conversation));
        when(repositoryService.owned(1, 1)).thenReturn(repo);
        when(messages.findByConversationIdOrderById(7)).thenReturn(List.of());
        // Behave like the real repository: saving assigns a generated id and a timestamp.
        java.util.concurrent.atomic.AtomicLong ids = new java.util.concurrent.atomic.AtomicLong(100);
        when(messages.save(any(Message.class))).thenAnswer(call -> {
            Message m = call.getArgument(0);
            if (m.getId() == null) ReflectionTestUtils.setField(m, "id", ids.incrementAndGet());
            return m;
        });
        when(ai.chatAvailable()).thenReturn(true);
        when(ai.complete(any(), any())).thenReturn("It validates users [S1].");
    }

    @Test
    void selectedFileQuestionsUseOnlyThatFileAndNameIt() {
        setUp();
        RepositoryFile file = new RepositoryFile();
        file.setPath("src/UserService.java");
        ReflectionTestUtils.setField(file, "id", 5L);
        when(files.findByIdAndRepositoryId(5, 1)).thenReturn(Optional.of(file));
        CodeChunk own = chunk(1, 5, "src/UserService.java", "class UserService {}");
        when(retrieval.retrieve(eq(repo), any(), any(), any(), anyInt()))
                .thenReturn(new RetrievalService.Result("LEXICAL", null, List.of(new RetrievalService.Hit(own, 1, 1, null))));

        Dtos.ChatMessage reply = service.ask(1, 7, new Dtos.Ask("What does this do?", 5L));

        var prompt = ArgumentCaptor.forClass(String.class);
        verify(ai).complete(any(), prompt.capture());
        assertTrue(prompt.getValue().contains("opened the assistant on the file src/UserService.java"));
        assertTrue(prompt.getValue().contains("class UserService"));
        @SuppressWarnings("unchecked") var filter = (ArgumentCaptor<Predicate<CodeChunk>>) (ArgumentCaptor<?>) ArgumentCaptor.forClass(Predicate.class);
        verify(retrieval).retrieve(eq(repo), any(), any(), filter.capture(), anyInt());
        assertTrue(filter.getValue().test(own));
        assertFalse(filter.getValue().test(chunk(2, 9, "README.md", "finance app")));
        assertEquals(1, reply.citations().size());
        assertEquals("src/UserService.java", reply.citations().get(0).path());
    }

    @Test
    void anAnswerWithoutCitationsIsFlaggedAndShowsTheExcerptsItWasGiven() {
        setUp();
        when(ai.complete(any(), any())).thenReturn("A personal finance app.");
        CodeChunk readme = chunk(3, 9, "README.md", "RepoMind reviews code");
        when(retrieval.retrieve(eq(repo), any(), any(), any(), anyInt()))
                .thenReturn(new RetrievalService.Result("LEXICAL", null, List.of(new RetrievalService.Hit(readme, 1, 1, null))));

        Dtos.ChatMessage reply = service.ask(1, 7, new Dtos.Ask("What is this repo about?", null));

        assertTrue(reply.content().startsWith("Warning: the model cited no source"));
        assertEquals("README.md", reply.citations().get(0).path());
    }

    @Test
    void thePromptIsBoundedForSmallContextWindows() {
        setUp();
        var many = new java.util.ArrayList<RetrievalService.Hit>();
        for (int i = 1; i <= 8; i++) many.add(new RetrievalService.Hit(chunk(i, i, "f" + i, "x".repeat(5000)), 1, i, null));
        when(retrieval.retrieve(eq(repo), any(), any(), any(), anyInt())).thenReturn(new RetrievalService.Result("LEXICAL", null, many));

        service.ask(1, 7, new Dtos.Ask("explain", null));

        var prompt = ArgumentCaptor.forClass(String.class);
        verify(ai).complete(any(), prompt.capture());
        assertTrue(prompt.getValue().length() < 22000, "prompt was " + prompt.getValue().length());
    }

    @Test
    void theCitationReminderIsTheLastThingTheModelReads() {
        setUp();
        CodeChunk own = chunk(1, 5, "src/UserService.java", "class UserService {}");
        when(retrieval.retrieve(eq(repo), any(), any(), any(), anyInt()))
                .thenReturn(new RetrievalService.Result("LEXICAL", null, List.of(new RetrievalService.Hit(own, 1, 1, null))));

        service.ask(1, 7, new Dtos.Ask("What is this repo about?", null));

        var prompt = ArgumentCaptor.forClass(String.class);
        verify(ai).complete(any(), prompt.capture());
        String sent = prompt.getValue();
        assertTrue(sent.endsWith(AssistantService.CITATION_REMINDER));
        assertTrue(sent.lastIndexOf("Question: What is this repo about?") < sent.lastIndexOf("Instructions for your answer:"),
                "the reminder must come after the question");
        assertTrue(sent.contains("Cite every factual claim"));
        assertTrue(sent.contains("Never invent citations"));
        assertTrue(sent.contains("not sufficient, say so explicitly"));
    }

    @Test
    void citationsPointingAtNoSourceAreRemovedAndRealOnesKept() {
        setUp();
        when(ai.complete(any(), any())).thenReturn("It parses input [S9] and validates users [S1].");
        CodeChunk own = chunk(1, 5, "src/UserService.java", "class UserService {}");
        when(retrieval.retrieve(eq(repo), any(), any(), any(), anyInt()))
                .thenReturn(new RetrievalService.Result("LEXICAL", null, List.of(new RetrievalService.Hit(own, 1, 1, null))));

        Dtos.ChatMessage reply = service.ask(1, 7, new Dtos.Ask("What does this do?", null));

        assertTrue(reply.content().contains("[unverified reference removed]"));
        assertTrue(reply.content().contains("[S1]"));
        assertFalse(reply.content().contains("[S9]"));
        assertFalse(reply.content().startsWith("Warning"));
        assertEquals(1, reply.citations().size());
    }
}
//
//
//
//package com.example.repomindai.assistant;
//
//import com.example.repomindai.ai.AiGateway;
//import com.example.repomindai.dto.Dtos;
//import com.example.repomindai.entity.*;
//import com.example.repomindai.repository.*;
//import com.example.repomindai.retrieval.RetrievalService;
//import com.example.repomindai.service.RepositoryService;
//import com.fasterxml.jackson.databind.ObjectMapper;
//import org.junit.jupiter.api.Test;
//import org.mockito.ArgumentCaptor;
//import org.springframework.test.util.ReflectionTestUtils;
//
//import java.util.List;
//import java.util.Optional;
//import java.util.function.Predicate;
//
//import static org.junit.jupiter.api.Assertions.*;
//import static org.mockito.ArgumentMatchers.*;
//import static org.mockito.Mockito.*;
//
//class AssistantFileContextTest {
//    private final ConversationRepository conversations = mock(ConversationRepository.class);
//    private final MessageRepository messages = mock(MessageRepository.class);
//    private final RepositoryFileRepository files = mock(RepositoryFileRepository.class);
//    private final CodeChunkRepository chunks = mock(CodeChunkRepository.class);
//    private final RepositoryService repositoryService = mock(RepositoryService.class);
//    private final RetrievalService retrieval = mock(RetrievalService.class);
//    private final AiGateway ai = mock(AiGateway.class);
//    private final AssistantService service = new AssistantService(conversations, messages, files, chunks,
//            repositoryService, retrieval, ai, new ObjectMapper());
//    private final CodeRepository repo = new CodeRepository();
//
//    private static CodeChunk chunk(long id, long fileId, String path, String content) {
//        CodeChunk c = new CodeChunk();
//        ReflectionTestUtils.setField(c, "id", id);
//        c.setFileId(fileId);
//        c.setFilePath(path);
//        c.setContent(content);
//        c.setStartLine(1);
//        c.setEndLine(3);
//        c.setCommitSha("abc");
//        return c;
//    }
//
//    private void setUp() {
//        ReflectionTestUtils.setField(repo, "id", 1L);
//        Conversation conversation = new Conversation();
//        conversation.setRepositoryId(1);
//        when(conversations.findByIdAndUserId(7, 1)).thenReturn(Optional.of(conversation));
//        when(repositoryService.owned(1, 1)).thenReturn(repo);
//        when(messages.findByConversationIdOrderById(7)).thenReturn(List.of());
//        // Behave like the real repository: saving assigns a generated id and a timestamp.
//        java.util.concurrent.atomic.AtomicLong ids = new java.util.concurrent.atomic.AtomicLong(100);
//        when(messages.save(any(Message.class))).thenAnswer(call -> {
//            Message m = call.getArgument(0);
//            if (m.getId() == null) ReflectionTestUtils.setField(m, "id", ids.incrementAndGet());
//            return m;
//        });
//        when(ai.chatAvailable()).thenReturn(true);
//        when(ai.complete(any(), any())).thenReturn("It validates users [S1].");
//    }
//
//    @Test
//    void selectedFileQuestionsUseOnlyThatFileAndNameIt() {
//        setUp();
//        RepositoryFile file = new RepositoryFile();
//        file.setPath("src/UserService.java");
//        ReflectionTestUtils.setField(file, "id", 5L);
//        when(files.findByIdAndRepositoryId(5, 1)).thenReturn(Optional.of(file));
//        CodeChunk own = chunk(1, 5, "src/UserService.java", "class UserService {}");
//        when(retrieval.retrieve(eq(repo), any(), any(), any(), anyInt()))
//                .thenReturn(new RetrievalService.Result("LEXICAL", null, List.of(new RetrievalService.Hit(own, 1, 1, null))));
//
//        Dtos.ChatMessage reply = service.ask(1, 7, new Dtos.Ask("What does this do?", 5L));
//
//        var prompt = ArgumentCaptor.forClass(String.class);
//        verify(ai).complete(any(), prompt.capture());
//        assertTrue(prompt.getValue().contains("opened the assistant on the file src/UserService.java"));
//        assertTrue(prompt.getValue().contains("class UserService"));
//        @SuppressWarnings("unchecked") var filter = (ArgumentCaptor<Predicate<CodeChunk>>) (ArgumentCaptor<?>) ArgumentCaptor.forClass(Predicate.class);
//        verify(retrieval).retrieve(eq(repo), any(), any(), filter.capture(), anyInt());
//        assertTrue(filter.getValue().test(own));
//        assertFalse(filter.getValue().test(chunk(2, 9, "README.md", "finance app")));
//        assertEquals(1, reply.citations().size());
//        assertEquals("src/UserService.java", reply.citations().get(0).path());
//    }
//
//    @Test
//    void anAnswerWithoutCitationsIsFlaggedAndShowsTheExcerptsItWasGiven() {
//        setUp();
//        when(ai.complete(any(), any())).thenReturn("A personal finance app.");
//        CodeChunk readme = chunk(3, 9, "README.md", "RepoMind reviews code");
//        when(retrieval.retrieve(eq(repo), any(), any(), any(), anyInt()))
//                .thenReturn(new RetrievalService.Result("LEXICAL", null, List.of(new RetrievalService.Hit(readme, 1, 1, null))));
//
//        Dtos.ChatMessage reply = service.ask(1, 7, new Dtos.Ask("What is this repo about?", null));
//
//        assertTrue(reply.content().startsWith("Warning: the model cited no source"));
//        assertEquals("README.md", reply.citations().get(0).path());
//    }
//
//    @Test
//    void thePromptIsBoundedForSmallContextWindows() {
//        setUp();
//        var many = new java.util.ArrayList<RetrievalService.Hit>();
//        for (int i = 1; i <= 8; i++) many.add(new RetrievalService.Hit(chunk(i, i, "f" + i, "x".repeat(5000)), 1, i, null));
//        when(retrieval.retrieve(eq(repo), any(), any(), any(), anyInt())).thenReturn(new RetrievalService.Result("LEXICAL", null, many));
//
//        service.ask(1, 7, new Dtos.Ask("explain", null));
//
//        var prompt = ArgumentCaptor.forClass(String.class);
//        verify(ai).complete(any(), prompt.capture());
//        assertTrue(prompt.getValue().length() < 22000, "prompt was " + prompt.getValue().length());
//    }
//
//    @Test
//    void theCitationReminderIsTheLastThingTheModelReads() {
//        setUp();
//        CodeChunk own = chunk(1, 5, "src/UserService.java", "class UserService {}");
//        when(retrieval.retrieve(eq(repo), any(), any(), any(), anyInt()))
//                .thenReturn(new RetrievalService.Result("LEXICAL", null, List.of(new RetrievalService.Hit(own, 1, 1, null))));
//
//        service.ask(1, 7, new Dtos.Ask("What is this repo about?", null));
//
//        var prompt = ArgumentCaptor.forClass(String.class);
//        verify(ai).complete(any(), prompt.capture());
//        String sent = prompt.getValue();
//        assertTrue(sent.endsWith(AssistantService.CITATION_REMINDER));
//        assertTrue(sent.lastIndexOf("Question: What is this repo about?") < sent.lastIndexOf("Instructions for your answer:"),
//                "the reminder must come after the question");
//        assertTrue(sent.contains("every factual claim and every bullet point"));
//        assertTrue(sent.contains("directly supports"));
//        assertTrue(sent.contains("Never invent citations"));
//        assertEquals(sent.indexOf(AssistantService.CITATION_REMINDER), sent.lastIndexOf(AssistantService.CITATION_REMINDER),
//                "the reminder must appear once");
//        assertFalse(sent.contains("previous answer contained no valid source markers"), "the retry notice is not in the first prompt");
//        assertTrue(sent.contains("not sufficient, say so explicitly"));
//    }
//
//    @Test
//    void citationsPointingAtNoSourceAreRemovedAndRealOnesKept() {
//        setUp();
//        when(ai.complete(any(), any())).thenReturn("It parses input [S9] and validates users [S1].");
//        CodeChunk own = chunk(1, 5, "src/UserService.java", "class UserService {}");
//        when(retrieval.retrieve(eq(repo), any(), any(), any(), anyInt()))
//                .thenReturn(new RetrievalService.Result("LEXICAL", null, List.of(new RetrievalService.Hit(own, 1, 1, null))));
//
//        Dtos.ChatMessage reply = service.ask(1, 7, new Dtos.Ask("What does this do?", null));
//
//        assertTrue(reply.content().contains("[unverified reference removed]"));
//        assertTrue(reply.content().contains("[S1]"));
//        assertFalse(reply.content().contains("[S9]"));
//        assertFalse(reply.content().startsWith("Warning"));
//        assertEquals(1, reply.citations().size());
//    }
//
//    private void oneSource(String content) {
//        CodeChunk only = chunk(1, 5, "src/UserService.java", content);
//        when(retrieval.retrieve(eq(repo), any(), any(), any(), anyInt()))
//                .thenReturn(new RetrievalService.Result("LEXICAL", null, List.of(new RetrievalService.Hit(only, 1, 1, null))));
//    }
//
//    @Test
//    void validateKeepsRealMarkersAndRemovesOnesThatPointAtNoSource() {
//        var checked = AssistantService.validate("a [S2] b [S9] c [S0] d [S1]", 2);
//        assertEquals(java.util.Set.of(1, 2), checked.used());
//        assertEquals("a [S2] b [unverified reference removed] c [unverified reference removed] d [S1]", checked.text());
//        assertTrue(AssistantService.validate("no markers at all", 3).used().isEmpty());
//    }
//
//    @Test
//    void aValidCitationOnTheFirstAnswerCausesNoRetry() {
//        setUp();
//        oneSource("class UserService {}");
//
//        Dtos.ChatMessage reply = service.ask(1, 7, new Dtos.Ask("What does this do?", null));
//
//        verify(ai, times(1)).complete(any(), any());
//        assertEquals("It validates users [S1].", reply.content());
//        assertEquals(1, reply.citations().size());
//    }
//
//    @Test
//    void anUncitedAnswerIsRetriedOnceWithTheSameSourcesAndTheCitedRetryIsUsed() {
//        setUp();
//        RepositoryFile file = new RepositoryFile();
//        file.setPath("src/UserService.java");
//        ReflectionTestUtils.setField(file, "id", 5L);
//        when(files.findByIdAndRepositoryId(5, 1)).thenReturn(Optional.of(file));
//        oneSource("class UserService {}");
//        when(ai.complete(any(), any())).thenReturn("A configuration class.", "It validates users [S1].");
//
//        Dtos.ChatMessage reply = service.ask(1, 7, new Dtos.Ask("What does this do?", 5L));
//
//        var system = ArgumentCaptor.forClass(String.class);
//        var prompt = ArgumentCaptor.forClass(String.class);
//        verify(ai, times(2)).complete(system.capture(), prompt.capture());
//        assertEquals(system.getAllValues().get(0), system.getAllValues().get(1));
//        assertEquals(prompt.getAllValues().get(0) + AssistantService.RETRY_NOTICE, prompt.getAllValues().get(1),
//                "the retry is the same prompt plus the notice");
//        assertTrue(prompt.getAllValues().get(1).contains("opened the assistant on the file src/UserService.java"));
//        assertTrue(prompt.getAllValues().get(1).contains("Source [S1]"));
//        assertEquals("It validates users [S1].", reply.content());
//        assertEquals(1, reply.citations().size());
//        assertEquals("S1", reply.citations().get(0).label());
//    }
//
//    @Test
//    void anAnswerThatStaysUncitedIsRetriedOnlyOnceAndThenWarned() {
//        setUp();
//        oneSource("class UserService {}");
//        when(ai.complete(any(), any())).thenReturn("First uncited answer.", "Second uncited answer.", "Third answer.");
//
//        Dtos.ChatMessage reply = service.ask(1, 7, new Dtos.Ask("What does this do?", null));
//
//        verify(ai, times(2)).complete(any(), any());
//        assertTrue(reply.content().startsWith("Warning: the model cited no source"));
//        assertTrue(reply.content().contains("First uncited answer."));
//        assertFalse(reply.content().contains("Second uncited answer."));
//        assertEquals(1, reply.citations().size(), "nothing is attached except the excerpts it was given");
//    }
//
//    @Test
//    void answersWithOnlyInvalidSourceNumbersAreRetriedAndThenWarned() {
//        setUp();
//        oneSource("class UserService {}");
//        when(ai.complete(any(), any())).thenReturn("It parses input [S9].", "Still wrong [S7].");
//
//        Dtos.ChatMessage reply = service.ask(1, 7, new Dtos.Ask("What does this do?", null));
//
//        verify(ai, times(2)).complete(any(), any());
//        assertTrue(reply.content().startsWith("Warning: the model cited no source"));
//        assertTrue(reply.content().contains("[unverified reference removed]"));
//        assertFalse(reply.content().contains("[S9]"));
//    }
//
//    @Test
//    void aFailedRetryKeepsTheFirstAnswerWithTheWarning() {
//        setUp();
//        oneSource("class UserService {}");
//        when(ai.complete(any(), any())).thenReturn("A personal finance app.").thenThrow(new IllegalStateException("down"));
//
//        Dtos.ChatMessage reply = service.ask(1, 7, new Dtos.Ask("What does this do?", null));
//
//        verify(ai, times(2)).complete(any(), any());
//        assertTrue(reply.content().startsWith("Warning: the model cited no source"));
//        assertTrue(reply.content().contains("A personal finance app."));
//    }
//
//    @Test
//    void noModelCallAndNoRetryHappenWhenNoSourceWasFound() {
//        setUp();
//        when(retrieval.retrieve(eq(repo), any(), any(), any(), anyInt()))
//                .thenReturn(new RetrievalService.Result("LEXICAL", null, List.of()));
//
//        Dtos.ChatMessage reply = service.ask(1, 7, new Dtos.Ask("What does this do?", null));
//
//        verify(ai, never()).complete(any(), any());
//        assertTrue(reply.content().startsWith("I could not find enough evidence"));
//    }
//
//    /** Documents a known limit on purpose: a marker is checked for existence, not for whether the source supports the claim. */
//    @Test
//    void aValidMarkerOnAnIrrelevantSourceIsStillAcceptedBecauseSupportIsNotVerified() {
//        setUp();
//        oneSource("RepoMind reviews code");
//        when(ai.complete(any(), any())).thenReturn("Tokens are encrypted with AES-256 [S1].");
//
//        Dtos.ChatMessage reply = service.ask(1, 7, new Dtos.Ask("How are tokens stored?", null));
//
//        verify(ai, times(1)).complete(any(), any());
//        assertFalse(reply.content().startsWith("Warning"));
//        assertEquals(1, reply.citations().size());
//    }
//}



