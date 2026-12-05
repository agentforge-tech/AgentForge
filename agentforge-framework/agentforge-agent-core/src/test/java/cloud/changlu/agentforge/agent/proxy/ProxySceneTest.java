package cloud.changlu.agentforge.agent.proxy;

import cloud.changlu.agentforge.agent.ReActAgent;
import cloud.changlu.agentforge.agent.domain.pojo.AgentSettings;
import cloud.changlu.agentforge.agent.extend.memory.window.MessageWindowChatMemoryProvider;
import cloud.changlu.agentforge.agent.proxy.common.AIProxySupport;
import cloud.changlu.agentforge.agent.proxy.common.annotation.AICall;
import cloud.changlu.agentforge.agent.proxy.common.annotation.AiFieldDescription;
import cloud.changlu.agentforge.agent.proxy.common.annotation.AiParameterName;
import cloud.changlu.agentforge.agent.proxy.scense.agent.AgentAIProxyFactory;
import cloud.changlu.agentforge.agent.proxy.scense.agent.method.AgentMethodExecutor;
import cloud.changlu.agentforge.agent.proxy.scense.agent.method.domain.AgentMethodDataType;
import cloud.changlu.agentforge.agent.proxy.scense.agent.method.domain.AgentMethodDefinition;
import cloud.changlu.agentforge.agent.proxy.scense.agent.method.domain.AgentMethodExecuteRequest;
import cloud.changlu.agentforge.agent.proxy.scense.agent.method.domain.AgentMethodParameter;
import cloud.changlu.agentforge.agent.proxy.scense.model.AIProxyFactory;
import cloud.changlu.agentforge.agent.proxy.scense.model.stream.StreamingCallback;
import cloud.changlu.agentforge.agent.support.ScriptedChatModel;
import cloud.changlu.agentforge.agent.support.ScriptedStreamingChatModel;
import cloud.changlu.agentforge.model.chat.ChatModel;
import cloud.changlu.agentforge.model.chat.message.AiMessage;
import cloud.changlu.agentforge.model.chat.request.ChatRequest;
import cloud.changlu.agentforge.model.chat.response.ChatResponse;
import cloud.changlu.agentforge.model.tool.execution.ToolService;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Offline coverage for the model-proxy and agent-proxy scenes. */
public class ProxySceneTest {

    @Test
    public void modelProxyMapsJsonToPojoAndRendersParameter() {
        final List<ChatRequest> requests = new ArrayList<ChatRequest>();
        ChatModel model =
                request -> {
                    requests.add(request);
                    return ChatResponse.builder()
                            .aiMessage(AiMessage.from("{\"answer\":\"ok\",\"score\":3}"))
                            .build();
                };
        ModelApi api = AIProxyFactory.createAiProxy(ModelApi.class, model);

        Reply reply = api.ask("杭州");

        assertEquals("ok", reply.answer);
        assertEquals(3, reply.score);
        assertTrue(requests.get(0).messages().get(0).text().contains("杭州"));
    }

    @Test
    public void modelStreamingProxyForwardsLifecycleCallbacks() {
        ScriptedStreamingChatModel model = new ScriptedStreamingChatModel().enqueueText("你", "好");
        StreamApi api = AIProxyFactory.createAiStreamProxy(StreamApi.class, model);
        final List<String> partials = new ArrayList<String>();
        final AtomicBoolean completed = new AtomicBoolean();

        api.stream(
                "test",
                new StreamingCallback<String>() {
                    @Override
                    public void onNext(String response) {
                        partials.add(response);
                    }

                    @Override
                    public void onComplete() {
                        completed.set(true);
                    }

                    @Override
                    public void onError(Throwable throwable) {
                        throw new AssertionError(throwable);
                    }
                });

        assertEquals(Arrays.asList("你", "好"), partials);
        assertTrue(completed.get());
    }

    @Test
    public void agentProxyRunsReActAgentAndReturnsText() {
        ScriptedChatModel model = new ScriptedChatModel().enqueueText("agent answer");
        ReActAgent agent =
                ReActAgent.builder()
                        .agentName("proxy-test")
                        .systemPrompt("test")
                        .chatModel(model)
                        .chatMemoryProvider(new MessageWindowChatMemoryProvider(20))
                        .toolService(new ToolService())
                        .agentSettings(AgentSettings.builder().aiCallRetry(0).build())
                        .build();
        AgentApi api = AgentAIProxyFactory.create(AgentApi.class, agent);

        assertEquals("agent answer", api.ask("hello"));
        assertEquals(1, model.callCount());
    }

    @Test
    public void runtimeAgentMethodExecutorValidatesStructuredOutput() {
        ScriptedChatModel model =
                new ScriptedChatModel().enqueueText("{\"summary\":\"ok\",\"urgent\":true}");
        ReActAgent agent =
                ReActAgent.builder()
                        .agentName("method-test")
                        .systemPrompt("test")
                        .chatModel(model)
                        .chatMemoryProvider(new MessageWindowChatMemoryProvider(20))
                        .toolService(new ToolService())
                        .agentSettings(AgentSettings.builder().aiCallRetry(0).build())
                        .build();
        AgentMethodDefinition definition =
                AgentMethodDefinition.builder()
                        .promptTemplate("总结：{{content}}")
                        .inputParameters(
                                Collections.singletonList(
                                        AgentMethodParameter.builder()
                                                .paramName("content")
                                                .dataType(AgentMethodDataType.STRING)
                                                .required(true)
                                                .build()))
                        .outputParameters(
                                Arrays.asList(
                                        AgentMethodParameter.builder()
                                                .paramName("summary")
                                                .dataType(AgentMethodDataType.STRING)
                                                .required(true)
                                                .build(),
                                        AgentMethodParameter.builder()
                                                .paramName("urgent")
                                                .dataType(AgentMethodDataType.BOOLEAN)
                                                .required(true)
                                                .build()))
                        .build();
        Object output =
                new AgentMethodExecutor()
                        .execute(
                                AgentMethodExecuteRequest.builder()
                                        .reActAgent(agent)
                                        .methodDefinition(definition)
                                        .sessionId("method-session")
                                        .inputValues(
                                                Collections.<String, Object>singletonMap(
                                                        "content", "内容"))
                                        .build())
                        .getStructuredResult();
        assertTrue(output instanceof java.util.Map);
        assertEquals("ok", ((java.util.Map<?, ?>) output).get("summary"));
    }

    @Test
    public void supportExtractsJsonAndRendersMultiplePlaceholderForms() {
        assertEquals(
                "hello world world world",
                AIProxySupport.renderTemplate(
                        "hello {name} {{name}} ${name}",
                        java.util.Collections.<String, Object>singletonMap("name", "world")));
        assertEquals(
                "{\"x\":1}", AIProxySupport.extractJsonFromResponse("```json\n{\"x\":1}\n```"));
    }

    public interface ModelApi {
        @AICall(question = "请查询{name}")
        Reply ask(@AiParameterName("name") String name);
    }

    public interface StreamApi {
        @AICall(question = "回答{name}")
        void stream(@AiParameterName("name") String name, StreamingCallback<String> callback);
    }

    public interface AgentApi {
        @AICall(question = "回答{name}")
        String ask(@AiParameterName("name") String name);
    }

    public static class Reply {
        @AiFieldDescription("答案")
        private String answer;

        @AiFieldDescription("评分")
        private int score;
    }
}
