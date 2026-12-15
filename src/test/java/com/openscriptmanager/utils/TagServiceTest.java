package com.openscriptmanager.utils;

import com.openscriptmanager.models.Script;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TagServiceTest {

    private Script scriptWithTags(String... tags) {
        Script script = new Script("Script", "Desc", "/tmp/script.sh");
        script.getEtiquetas().setAll(tags);
        return script;
    }

    @Test
    void syncKeepsGlobalTagsWithoutScriptsAndAddsScriptTags() {
        List<Script> scripts = List.of(scriptWithTags("web", "ops"));
        List<String> globalTags = new ArrayList<>(List.of("unused", "web"));

        TagService.syncGlobalTags(scripts, globalTags);

        assertThat(globalTags).containsExactly("unused", "web", "ops");
    }

    @Test
    void createTrimsAndRejectsEmptyOrCaseInsensitiveDuplicates() {
        List<String> globalTags = new ArrayList<>(List.of("web"));

        assertThat(TagService.createTag(globalTags, "  ops  ")).isTrue();
        assertThat(TagService.createTag(globalTags, "OPS")).isFalse();
        assertThat(TagService.createTag(globalTags, "   ")).isFalse();

        assertThat(globalTags).containsExactly("web", "ops");
    }

    @Test
    void renameUpdatesScriptsAndGlobalTag() {
        Script first = scriptWithTags("web");
        Script second = scriptWithTags("ops");
        List<Script> scripts = List.of(first, second);
        List<String> globalTags = new ArrayList<>(List.of("web", "ops"));

        TagService.renameTag(scripts, globalTags, "web", "frontend");

        assertThat(globalTags).containsExactly("frontend", "ops");
        assertThat(first.getEtiquetas()).containsExactly("frontend");
        assertThat(second.getEtiquetas()).containsExactly("ops");
    }

    @Test
    void renameMergesIntoExistingTag() {
        Script first = scriptWithTags("web", "ops");
        Script second = scriptWithTags("web");
        List<Script> scripts = List.of(first, second);
        List<String> globalTags = new ArrayList<>(List.of("web", "ops"));

        TagService.renameTag(scripts, globalTags, "web", "ops");

        assertThat(globalTags).containsExactly("ops");
        assertThat(first.getEtiquetas()).containsExactly("ops");
        assertThat(second.getEtiquetas()).containsExactly("ops");
    }

    @Test
    void renameAllowsChangingCaseOnly() {
        Script script = scriptWithTags("web");
        List<Script> scripts = List.of(script);
        List<String> globalTags = new ArrayList<>(List.of("web"));

        TagService.renameTag(scripts, globalTags, "web", "Web");

        assertThat(globalTags).containsExactly("Web");
        assertThat(script.getEtiquetas()).containsExactly("Web");
    }

    @Test
    void deleteRemovesTagFromGlobalsAndScripts() {
        Script first = scriptWithTags("web", "ops");
        Script second = scriptWithTags("ops");
        List<Script> scripts = List.of(first, second);
        List<String> globalTags = new ArrayList<>(List.of("web", "ops"));

        TagService.deleteTag(scripts, globalTags, "ops");

        assertThat(globalTags).containsExactly("web");
        assertThat(first.getEtiquetas()).containsExactly("web");
        assertThat(second.getEtiquetas()).isEmpty();
    }
}
