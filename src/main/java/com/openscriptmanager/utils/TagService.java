package com.openscriptmanager.utils;

import com.openscriptmanager.models.Script;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Keeps the global tag list and the tags attached to scripts in sync.
 */
public final class TagService {

    private TagService() {
    }

    public static String normalize(String tag) {
        return tag == null ? "" : tag.trim();
    }

    public static boolean existsIgnoreCase(Collection<String> tags, String tag) {
        return tags.stream().anyMatch(existing -> existing.equalsIgnoreCase(tag));
    }

    public static void syncGlobalTags(List<Script> scripts, List<String> globalTags) {
        Set<String> allTags = new LinkedHashSet<>(globalTags);
        for (Script script : scripts) {
            allTags.addAll(script.getEtiquetas());
        }
        globalTags.clear();
        globalTags.addAll(allTags);
    }

    public static boolean createTag(List<String> globalTags, String name) {
        String normalized = normalize(name);
        if (normalized.isEmpty() || existsIgnoreCase(globalTags, normalized)) {
            return false;
        }
        globalTags.add(normalized);
        return true;
    }

    public static void renameTag(List<Script> scripts, List<String> globalTags, String oldTag, String newTag) {
        String normalized = normalize(newTag);
        if (normalized.isEmpty() || normalized.equals(oldTag)) {
            return;
        }
        boolean targetExists = existsIgnoreCase(globalTags, normalized);
        for (Script script : scripts) {
            List<String> scriptTags = script.getEtiquetas();
            if (scriptTags.removeIf(oldTag::equals) && !existsIgnoreCase(scriptTags, normalized)) {
                scriptTags.add(normalized);
            }
        }
        int globalIndex = globalTags.indexOf(oldTag);
        if (globalIndex >= 0) {
            if (targetExists && !oldTag.equalsIgnoreCase(normalized)) {
                globalTags.remove(oldTag);
            } else {
                globalTags.set(globalIndex, normalized);
            }
        } else if (!targetExists) {
            globalTags.add(normalized);
        }
    }

    public static void deleteTag(List<Script> scripts, List<String> globalTags, String tag) {
        globalTags.removeIf(tag::equals);
        for (Script script : scripts) {
            script.getEtiquetas().removeIf(tag::equals);
        }
    }
}
