package com.xiaoyi.yanxuan.assistant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xiaoyi.yanxuan.common.BusinessException;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Flow;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DeepSeekProviderTests {
    private AiProperties properties() { var p = new AiProperties(); p.setEnabled(true); p.setApiKey("not-a-real-secret"); return p; }
    @SuppressWarnings("unchecked")
    private HttpResponse<String> response(int code, String body) { var r = (HttpResponse<String>)mock(HttpResponse.class); when(r.statusCode()).thenReturn(code); when(r.body()).thenReturn(body); return r; }
    @Test
    void buildsBoundedNonThinkingRequestAndReturnsUsageNotReasoning() throws Exception {
        var http = mock(HttpClient.class); var p = properties(); p.setMaxOutputTokens(999999);
        var success = response(200,"{\"choices\":[{\"message\":{\"content\":\"可读回答\",\"reasoning_content\":\"不展示的思考\"},\"finish_reason\":\"length\"}],\"usage\":{\"prompt_tokens\":120,\"completion_tokens\":30}}");
        when(http.send(any(),any(HttpResponse.BodyHandler.class))).thenReturn(success);
        var result = new DeepSeekProvider(p,new ObjectMapper(),http).complete("系统约束","真实证据");
        assertEquals("可读回答",result.answer()); assertEquals(120,result.inputTokens()); assertTrue(result.truncated());
        var request = ArgumentCaptor.forClass(HttpRequest.class); verify(http).send(request.capture(),any(HttpResponse.BodyHandler.class));
        assertEquals("https://api.deepseek.com/chat/completions",request.getValue().uri().toString());
        var body = new StringBuilder(); request.getValue().bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<ByteBuffer>() {
            public void onSubscribe(Flow.Subscription s) { s.request(Long.MAX_VALUE); }
            public void onNext(ByteBuffer b) { body.append(StandardCharsets.UTF_8.decode(b)); }
            public void onError(Throwable t) { fail(t); } public void onComplete() {}
        });
        var json = new ObjectMapper().readTree(body.toString()); assertEquals(2400,json.path("max_tokens").asInt());
        assertEquals("disabled",json.path("thinking").path("type").asText()); assertFalse(body.toString().contains("not-a-real-secret"));
    }
    @Test
    void formatsStructuredContextIntoMultiTurnMessagesAndTunesTemperatureByEvidence() throws Exception {
        var http = mock(HttpClient.class);
        var success = response(200,"{\"choices\":[{\"message\":{\"content\":\"我是小怡呀～\"},\"finish_reason\":\"stop\"}],\"usage\":{\"prompt_tokens\":60,\"completion_tokens\":10}}");
        when(http.send(any(),any(HttpResponse.BodyHandler.class))).thenReturn(success);
        var provider = new DeepSeekProvider(properties(),new ObjectMapper(),http);

        String casualPayload = """
                {"task":"comparison","step":4,"question":"你是谁","targetYear":null,
                 "userProvidedStudy":{"school":"","scores":["","","",""]},
                 "historyForReferenceOnly":[{"question":"在吗","answer":"在呀，怎么啦？"}],
                 "databaseEvidence":{"entries":[],"notice":"无"}}
                """;
        provider.complete("小怡人设", casualPayload);
        var casualReq = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(casualReq.capture(),any(HttpResponse.BodyHandler.class));
        var casualJson = readRequestJson(casualReq.getValue());
        assertEquals(1.0, casualJson.path("temperature").asDouble(), 0.001);
        assertEquals(4, casualJson.path("messages").size());
        assertEquals("user", casualJson.path("messages").get(1).path("role").asText());
        assertEquals("在吗", casualJson.path("messages").get(1).path("content").asText());
        assertEquals("assistant", casualJson.path("messages").get(2).path("role").asText());
        assertEquals("在呀，怎么啦？", casualJson.path("messages").get(2).path("content").asText());
        String finalCasualUser = casualJson.path("messages").get(3).path("content").asText();
        assertTrue(finalCasualUser.endsWith("用户说：\n你是谁"));
        assertFalse(finalCasualUser.contains("userProvidedStudy"));
        assertFalse(finalCasualUser.contains("databaseEvidence"));

        reset(http);
        when(http.send(any(),any(HttpResponse.BodyHandler.class))).thenReturn(success);
        String evidencePayload = """
                {"task":"comparison","step":4,"question":"复试线怎么看？","targetYear":2028,
                 "userProvidedStudy":{"examYear":"2028"},
                 "historyForReferenceOnly":[],
                 "databaseEvidence":{"entries":[{"identity":{"recordId":"AI-A"}}]}}
                """;
        provider.complete("小怡人设+数据规则", evidencePayload);
        var evidenceReq = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(evidenceReq.capture(),any(HttpResponse.BodyHandler.class));
        var evidenceJson = readRequestJson(evidenceReq.getValue());
        assertEquals(0.6, evidenceJson.path("temperature").asDouble(), 0.001);
        assertEquals(2, evidenceJson.path("messages").size());
        String finalEvidenceUser = evidenceJson.path("messages").get(1).path("content").asText();
        assertTrue(finalEvidenceUser.contains("AI-A"));
        assertTrue(finalEvidenceUser.endsWith("用户说：\n复试线怎么看？"));
    }
    private com.fasterxml.jackson.databind.JsonNode readRequestJson(HttpRequest request) throws Exception {
        var body = new StringBuilder();
        request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<ByteBuffer>() {
            public void onSubscribe(Flow.Subscription s) { s.request(Long.MAX_VALUE); }
            public void onNext(ByteBuffer b) { body.append(StandardCharsets.UTF_8.decode(b)); }
            public void onError(Throwable t) { fail(t); }
            public void onComplete() {}
        });
        return new ObjectMapper().readTree(body.toString());
    }
    @Test
    void disabledConfigurationAndInsecureUrlsDoNotSendRequests() throws Exception {
        var http = mock(HttpClient.class); var p = properties(); p.setEnabled(false);
        assertThrows(BusinessException.class,()-> new DeepSeekProvider(p,new ObjectMapper(),http).complete("s","u"));
        p.setEnabled(true); p.setBaseUrl("http://example.com");
        assertThrows(BusinessException.class,()-> new DeepSeekProvider(p,new ObjectMapper(),http).complete("s","u"));
        verifyNoInteractions(http);
    }
    @Test
    void upstreamFailuresAreSanitizedAndNeverAutomaticallyRetried() throws Exception {
        var http = mock(HttpClient.class);
        for (int code : new int[]{401,402,429,500,302}) {
            reset(http); var failed = response(code,"not-a-real-secret private context"); when(http.send(any(),any(HttpResponse.BodyHandler.class))).thenReturn(failed);
            var error = assertThrows(BusinessException.class,()->new DeepSeekProvider(properties(),new ObjectMapper(),http).complete("s","u"));
            assertFalse(error.getMessage().contains("not-a-real-secret")); assertFalse(error.getMessage().contains("private context"));
            verify(http,times(1)).send(any(),any(HttpResponse.BodyHandler.class));
        }
        reset(http); when(http.send(any(),any(HttpResponse.BodyHandler.class))).thenThrow(new HttpTimeoutException("private details"));
        var timeout = assertThrows(BusinessException.class,()->new DeepSeekProvider(properties(),new ObjectMapper(),http).complete("s","u"));
        assertEquals(504,timeout.getStatus().value()); assertFalse(timeout.getMessage().contains("private details"));
    }
    @Test
    void concurrentLimitsAndCooldownRemainInForceAfterRelease() {
        var limiter = new AssistantLimiter();
        limiter.acquire(1); assertThrows(BusinessException.class,()->limiter.acquire(1));
        limiter.acquire(2); assertThrows(BusinessException.class,()->limiter.acquire(3));
        limiter.release(1); limiter.release(2);
        assertThrows(BusinessException.class,()->limiter.acquire(1));
        limiter.acquire(3); limiter.release(3); // Daily budget is now tested against persistent counters.
    }
}
