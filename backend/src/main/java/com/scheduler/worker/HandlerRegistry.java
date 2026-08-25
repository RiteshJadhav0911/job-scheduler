package com.scheduler.worker;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class HandlerRegistry {

    private final Map<String, JobHandler> handlers = new ConcurrentHashMap<>();

    public HandlerRegistry(List<JobHandler> discovered) {
        discovered.forEach(h -> handlers.put(h.name(), h));
    }

    public JobHandler get(String name) {
        return handlers.get(name);
    }

    public boolean has(String name) {
        return handlers.containsKey(name);
    }
}
