package com.openscriptmanager.runtime;

import com.openscriptmanager.models.Script;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Read-mostly catalog of scripts shared with the HTTP API. The UI owns the
 * JavaFX list; this registry only offers stable lookups by id.
 */
public final class ScriptRegistry {

    private final Map<String, Script> scripts = new ConcurrentHashMap<>();

    public void replace(Collection<Script> scripts) {
        this.scripts.clear();
        for (Script script : scripts) {
            this.scripts.put(script.getId(), script);
        }
    }

    public void put(Script script) {
        scripts.put(script.getId(), script);
    }

    public void remove(String scriptId) {
        scripts.remove(scriptId);
    }

    public List<Script> list() {
        return List.copyOf(scripts.values());
    }

    public Optional<Script> find(String scriptId) {
        return Optional.ofNullable(scripts.get(scriptId));
    }
}
