package io.agentscope.yourmythos.web.novel;

import io.agentscope.core.agent.user.UserInputBase;
import io.agentscope.core.agent.user.UserInputData;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.TextBlock;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

/**
 * Web-based user input bridge for the novel flow.
 *
 * <p>Pattern aligned with werewolf-hitl: emit INPUT_REQUIRED, then block until /input arrives.
 */
public class WebUserInput implements UserInputBase {

    public static final String INPUT_CONFIRM_PLAN = "CONFIRM_PLAN";
    public static final String INPUT_CONFIRM_DRAFT = "CONFIRM_DRAFT";
    public static final String INPUT_FREE_TEXT = "FREE_TEXT";
    public static final String INPUT_CONTINUE = "CONTINUE";

    private final NovelEventEmitter emitter;
    private final ConcurrentHashMap<String, Sinks.One<String>> pendingInputs;

    public WebUserInput(NovelEventEmitter emitter) {
        this.emitter = emitter;
        this.pendingInputs = new ConcurrentHashMap<>();
    }

    @Override
    public Mono<UserInputData> handleInput(
            String agentId, String agentName, List<Msg> contextMessages, Class<?> structuredModel) {
        // Generic agent interface: treat as free-text input.
        return waitForInput(INPUT_FREE_TEXT, "请输入你的输入", null)
                .map(
                        input ->
                                new UserInputData(
                                        List.of(TextBlock.builder().text(input).build()), null));
    }

    public Mono<String> waitForInput(String inputType, String prompt, List<String> options) {
        cancelPendingInputsOfType(inputType);
        String inputId = inputType + "_" + System.currentTimeMillis();
        Sinks.One<String> inputSink = Sinks.one();
        pendingInputs.put(inputId, inputSink);

        emitter.emitInputRequired(inputType, prompt, options);

        return inputSink.asMono().doOnSuccess(v -> pendingInputs.remove(inputId));
    }

    public boolean submitInput(String inputType, String content) {
        String matchingKey = null;
        for (String key : pendingInputs.keySet()) {
            if (key.startsWith(inputType + "_")) {
                matchingKey = key;
                break;
            }
        }

        if (matchingKey != null) {
            Sinks.One<String> sink = pendingInputs.remove(matchingKey);
            if (sink != null) {
                emitter.emitUserInputReceived(inputType, content);
                sink.tryEmitValue(content);
                return true;
            }
        }
        return false;
    }

    public boolean hasPendingInput() {
        return !pendingInputs.isEmpty();
    }

    public String getPendingInputType() {
        if (pendingInputs.isEmpty()) {
            return null;
        }
        String key = pendingInputs.keySet().iterator().next();
        return key.split("_")[0];
    }

    public void cancelAllPending() {
        pendingInputs.values().forEach(sink -> sink.tryEmitValue(""));
        pendingInputs.clear();
    }

    private void cancelPendingInputsOfType(String inputType) {
        String prefix = inputType + "_";
        pendingInputs
                .entrySet()
                .removeIf(
                        entry -> {
                            if (entry.getKey().startsWith(prefix)) {
                                entry.getValue().tryEmitValue("");
                                return true;
                            }
                            return false;
                        });
    }
}

