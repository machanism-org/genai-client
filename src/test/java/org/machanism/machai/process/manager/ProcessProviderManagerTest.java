package org.machanism.machai.process.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.machanism.macha.core.commons.configurator.Configurator;
import org.machanism.machai.process.provider.EmbeddingProvider;
import org.machanism.machai.process.provider.ProcessProvider;

class ProcessProviderManagerTest {

    @Test
    void returnsNullWhenProcessProviderNameIsBlank() {
        assertNull(ProcessProviderManager.getProvider(":model", null));
        assertNull(ProcessProviderManager.getProvider(null, null));
    }

    public static class ThrowingProcessProvider implements ProcessProvider {
        public ThrowingProcessProvider() {
            throw new IllegalStateException("construction failed");
        }

        @Override public void init(String model, Configurator conf) { }
        @Override public void clear() { }
        @Override public void prompt(String text) { }
        @Override public void addTools(org.machanism.machai.process.tools.FunctionTools tools, String[] enabledTools) { }
        @Override public String perform() { return null; }
        @Override public void instructions(String instructions) { }
        @Override public void setErrorHandling(boolean errorHandling) { }
        @Override public List<String> getToolNames() { return Collections.emptyList(); }
        @Override public void setProjectDir(java.io.File projectDir) { }
        @Override public void addPrompts(org.machanism.machai.process.tools.FunctionTools tools) { }
        @Override public void addResources(org.machanism.machai.process.tools.FunctionTools tools) { }
    }

    public static class ThrowingConstructorEmbeddingProvider implements EmbeddingProvider {
        public ThrowingConstructorEmbeddingProvider() {
            throw new IllegalStateException("construction failed");
        }

        @Override
        public void init(String model, Configurator conf) {
        }

        @Override
        public List<Double> embedding(String text, long dimensions) {
            return Collections.emptyList();
        }
    }

    @Test
    void propagatesRuntimeFailureThrownDuringEmbeddingInitialization() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> ProcessProviderManager.getEmbeddingProvider(
                        ThrowingEmbeddingProvider.class.getName() + ":model", null));

        assertEquals("initialization failed", exception.getMessage());
    }

    @Test
    void reportsEmbeddingProviderWithoutPublicNoArgumentConstructor() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> ProcessProviderManager.getEmbeddingProvider(
                        PrivateConstructorEmbeddingProvider.class.getName() + ":model", null));

        assertEquals("Failed to initialize EmbeddingProvider provider '"
                + PrivateConstructorEmbeddingProvider.class.getName()
                + "': provider is not supported or an error occurred during initialization.",
                exception.getMessage());
    }

    @Test
    void unwrapsRuntimeFailureThrownByEmbeddingProviderConstructor() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> ProcessProviderManager.getEmbeddingProvider(
                        ThrowingConstructorEmbeddingProvider.class.getName() + ":model", null));

        assertEquals("construction failed", exception.getMessage());
    }

    @Test
    void rejectsNonIdentifierProcessProviderNamesIncludingWhitespace() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> ProcessProviderManager.getProvider(" leading:model", null));

        assertTrue(exception.getMessage().contains("Invalid provider name: ` leading`"));
    }

    @Test
    void wrapsProcessProviderConstructorFailure() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> ProcessProviderManager.getProvider("ThrowingProcess:model", null));

        assertEquals("Failed to initialize GenAI provider 'ThrowingProcess': provider is not supported or an error occurred during initialization.",
                exception.getMessage());
    }

    @Test
    void rejectsInvalidProcessProviderIdentifier() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> ProcessProviderManager.getProvider("bad-name:model", null));

        assertEquals("Invalid provider name: `bad-name`. Expected format is `Provider:Model` (e.g., `OpenAI:gpt-4`). Please specify both provider and model separated by a colon.",
                exception.getMessage());
    }

    @Test
    void resolvesConventionalProcessProviderAndPassesModelAndConfiguration() {
        Configurator configuration = null;

        ProcessProvider provider = ProcessProviderManager.getProvider("None:log", configuration);

        assertEquals("org.machanism.machai.process.provider.NoneProvider", provider.getClass().getName());
        assertNull(provider.perform());
    }

    @Test
    void reportsUnsupportedProcessProvider() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> ProcessProviderManager.getProvider("DoesNotExist:model", null));

        assertEquals("Failed to initialize GenAI provider 'DoesNotExist': provider is not supported or an error occurred during initialization.",
                exception.getMessage());
    }

    @Test
    void returnsNullWhenEmbeddingProviderNameIsBlank() {
        assertNull(ProcessProviderManager.getEmbeddingProvider(":embedding-model", null));
        assertNull(ProcessProviderManager.getEmbeddingProvider(null, null));
    }

    @Test
    void resolvesFullyQualifiedEmbeddingProviderAndInitializesIt() {
        Configurator configuration = null;
        String providerName = TestEmbeddingProvider.class.getName();

        EmbeddingProvider provider = ProcessProviderManager.getEmbeddingProvider(
                providerName + ":embedding-model", configuration);

        assertEquals(TestEmbeddingProvider.class, provider.getClass());
        assertEquals("embedding-model", TestEmbeddingProvider.model);
        assertSame(configuration, TestEmbeddingProvider.configuration);
        assertEquals(Collections.singletonList(0.5d), provider.embedding("text", 1));
    }

    @Test
    void rejectsClassThatDoesNotImplementEmbeddingProvider() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> ProcessProviderManager.getEmbeddingProvider("java.lang.String:model", null));

        assertEquals("Class `java.lang.String` does not implement EmbeddingProvider. Please ensure the class is a valid provider implementation.",
                exception.getMessage());
    }

    @Test
    void reportsMissingEmbeddingProvider() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> ProcessProviderManager.getEmbeddingProvider("missing.Provider:model", null));

        assertEquals("Failed to initialize EmbeddingProvider provider 'missing.Provider': provider is not supported or an error occurred during initialization.",
                exception.getMessage());
    }

    public static class TestEmbeddingProvider implements EmbeddingProvider {
        static String model;
        static Configurator configuration;

        @Override
        public void init(String model, Configurator conf) {
            TestEmbeddingProvider.model = model;
            TestEmbeddingProvider.configuration = conf;
        }

        @Override
        public List<Double> embedding(String text, long dimensions) {
            return Collections.singletonList(0.5d);
        }
    }

    public static class ThrowingEmbeddingProvider implements EmbeddingProvider {
        @Override
        public void init(String model, Configurator conf) {
            throw new IllegalStateException("initialization failed");
        }

        @Override
        public List<Double> embedding(String text, long dimensions) {
            return Collections.emptyList();
        }
    }

    public static class PrivateConstructorEmbeddingProvider implements EmbeddingProvider {
        private PrivateConstructorEmbeddingProvider() {
        }

        @Override
        public void init(String model, Configurator conf) {
        }

        @Override
        public List<Double> embedding(String text, long dimensions) {
            return Collections.emptyList();
        }
    }

}
