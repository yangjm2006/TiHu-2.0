package com.tihu.backend.service;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class MessageUpdates {
    private final ConcurrentHashMap<Long, Set<SseEmitter>> subscribers = new ConcurrentHashMap<>();

    public SseEmitter subscribe(Long userId) {
        // Reconnect periodically so idle connections stay within proxy timeouts and reauthenticate.
        SseEmitter emitter = new SseEmitter(25_000L);
        emitter.onCompletion(() -> remove(userId, emitter));
        emitter.onTimeout(() -> {
            remove(userId, emitter);
            emitter.complete();
        });
        emitter.onError(error -> remove(userId, emitter));
        subscribers.compute(userId, (id, active) -> {
            Set<SseEmitter> emitters = active == null ? ConcurrentHashMap.newKeySet() : active;
            emitters.add(emitter);
            return emitters;
        });
        // The first event also tells reconnecting clients to catch up.
        notify(userId, emitter, "ready");
        return emitter;
    }

    public void changed(Long userId) {
        Set<SseEmitter> emitters = subscribers.get(userId);
        if (emitters != null) {
            emitters.forEach(emitter -> notify(userId, emitter, "changed"));
        }
    }

    private void notify(Long userId, SseEmitter emitter, String event) {
        try {
            emitter.send(SseEmitter.event().data(event));
        } catch (IOException | IllegalStateException ex) {
            remove(userId, emitter);
        }
    }

    private void remove(Long userId, SseEmitter emitter) {
        subscribers.computeIfPresent(userId, (id, emitters) -> {
            emitters.remove(emitter);
            return emitters.isEmpty() ? null : emitters;
        });
    }
}
