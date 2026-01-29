package io.agentscope.yourmythos.service;

import org.springframework.stereotype.Service;
import reactor.core.publisher.Sinks;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Service for managing system message sinks for chat SSE streams.
 * Allows hooks to emit system messages without storing them in agent history.
 */
@Service
public class ChatSystemMessageService {
    
    // Store SSE sinks per session for emitting system messages
    private final ConcurrentHashMap<String, Sinks.Many<String>> systemMessageSinks = new ConcurrentHashMap<>();
    
    /**
     * Register a sink for a session to receive system messages.
     */
    public void registerSink(String sessionId, Sinks.Many<String> sink) {
        systemMessageSinks.put(sessionId, sink);
    }
    
    /**
     * Unregister a sink for a session.
     */
    public void unregisterSink(String sessionId) {
        Sinks.Many<String> sink = systemMessageSinks.remove(sessionId);
        if (sink != null) {
            sink.tryEmitComplete();
        }
    }
    
    /**
     * Emit a system message for a session (without storing in history).
     */
    public void emitSystemMessage(String sessionId, String message) {
        Sinks.Many<String> sink = systemMessageSinks.get(sessionId);
        if (sink != null) {
            String fullMessage = "[SYSTEM] " + message;
            System.out.println("[ChatSystemMessageService] Emitting system message to session " + sessionId + ": " + fullMessage);
            Sinks.EmitResult result = sink.tryEmitNext(fullMessage);
            if (result.isFailure()) {
                // Log failure but don't throw exception
                System.err.println("Failed to emit system message for session " + sessionId + ": " + result);
            } else {
                System.out.println("[ChatSystemMessageService] System message emitted successfully");
            }
        } else {
            System.err.println("[ChatSystemMessageService] No sink found for session " + sessionId + ". Available sessions: " + systemMessageSinks.keySet());
        }
    }
    
    /**
     * Get sink for a session (for direct access if needed).
     */
    public Sinks.Many<String> getSink(String sessionId) {
        return systemMessageSinks.get(sessionId);
    }
}
