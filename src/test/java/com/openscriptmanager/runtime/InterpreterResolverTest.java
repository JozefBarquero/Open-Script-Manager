package com.openscriptmanager.runtime;

import com.openscriptmanager.models.Script;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InterpreterResolverTest {

    @TempDir
    Path temporaryDirectory;

    private final InterpreterResolver resolver = new InterpreterResolver();

    @Test
    void runsPythonScriptsWithUnbufferedOutput() throws IOException {
        Path script = Files.writeString(temporaryDirectory.resolve("task.py"), "print('hi')");
        Script model = new Script("Python", "", script.toString());

        InterpreterResolver.LaunchSpec spec = resolver.resolve(model);

        assertThat(spec.command()).containsExactly("python3", "-u", script.toString());
        assertThat(spec.workingDirectory()).isEqualTo(temporaryDirectory);
    }

    @Test
    void runsShellScriptsWithBash() throws IOException {
        Path script = Files.writeString(temporaryDirectory.resolve("task.sh"), "echo hi");
        Script model = new Script("Shell", "", script.toString());

        InterpreterResolver.LaunchSpec spec = resolver.resolve(model);

        assertThat(spec.command()).containsExactly("bash", script.toString());
    }

    @Test
    void passesConfiguredEnvironmentVariables() throws IOException {
        Path script = Files.writeString(temporaryDirectory.resolve("task.sh"), "echo \"$MY_VAR\"");
        Script model = new Script("Env", "", script.toString());
        model.getEntorno().put("MY_VAR", "hello-env");

        InterpreterResolver.LaunchSpec spec = resolver.resolve(model);

        assertThat(spec.environment()).containsEntry("MY_VAR", "hello-env");
    }

    @Test
    void rejectsMissingFiles() {
        Script model = new Script("Missing", "", temporaryDirectory.resolve("missing.sh").toString());

        assertThatThrownBy(() -> resolver.resolve(model)).isInstanceOf(IllegalArgumentException.class);
    }
}
