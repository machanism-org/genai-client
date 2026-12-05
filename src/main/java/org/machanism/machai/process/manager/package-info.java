/* @guidance: >>> ${guidances}/package-info-javadoc.md */

/**
 * Provides reflection-based construction of generative-AI process and embedding
 * providers, together with in-memory collection and logging of token-usage
 * records.
 *
 * <p>{@link ProcessProviderManager} is the package's provider-construction entry
 * point. It parses a provider/model identifier, resolves the implementation,
 * creates it with a public no-argument constructor, and initializes it with the
 * model name and a {@link org.machanism.macha.core.commons.configurator.Configurator}.
 * {@link Usage} is the immutable value object for the input, cached-input, and
 * output token counts reported for an interaction. {@link UsageStatistics}
 * groups these records by model identifier and offers query and logging
 * operations.</p>
 *
 * <h2>Provider identifiers and resolution</h2>
 * <p>Provider requests use the form {@code Provider:Model}. The first colon
 * separates the provider segment from the model segment; the remaining text is
 * passed to the provider as its model name. A blank provider segment returns
 * {@code null}. For process providers, the provider segment must be a valid Java
 * identifier. Simple names are tried against
 * {@code org.machanism.machai.genai.provider.%sProvider} and then
 * {@code org.machanism.machai.process.provider.%sProvider}; the latter wins if
 * both classes can be loaded. If neither convention resolves, the manager tries
 * its nested-provider fallback. For embedding providers, a provider segment
 * containing a dot is treated as a fully qualified class name; otherwise the
 * same conventional lookup and nested fallback are used. The resolved
 * embedding class must implement
 * {@link org.machanism.machai.process.provider.EmbeddingProvider}.</p>
 *
 * <p>Provider implementations must expose a public no-argument constructor.
 * Class lookup, constructor lookup, instantiation, and incompatible embedding
 * types are reported as {@link IllegalArgumentException}. Runtime exceptions
 * thrown by an embedding provider during initialization are propagated as-is.
 * The process-provider path also reports invalid Java-identifier provider names
 * as {@link IllegalArgumentException}.</p>
 *
 * <h2>Usage collection and reporting</h2>
 * <p>{@link UsageStatistics} stores records in a static, in-memory registry
 * keyed by the exact model identifier passed to
 * {@link UsageStatistics#addUsage(String, Usage)}; data is not persisted across
 * application runs. Each {@link Usage} retains the three token counts supplied
 * to its constructor. {@link UsageStatistics#getUsageForModel(String)} returns
 * a new list containing the model's records, while
 * {@link UsageStatistics#getAllModelUsages()} returns a new map whose value
 * lists are shared with the registry. These collection copies do not make the
 * mutable lists returned by the all-model accessor independent.</p>
 *
 * <p>Adding records and the two query methods synchronize access to the
 * registry. Logging methods aggregate input, cached-input, and output counts
 * and write summaries through SLF4J. Logging does not provide a consistent
 * snapshot when records are concurrently modified; callers should coordinate
 * concurrent logging and updates if a stable report is required. Call
 * {@link UsageStatistics#init()} during startup only when eager initialization
 * of the utility class is useful. Use {@link UsageStatistics#logUsage()} to
 * report registered models or
 * {@link UsageStatistics#logUsageForModel(String)} to report one model.</p>
 *
 * <h2>Example</h2>
 * <pre>{@code
 * UsageStatistics.init();
 * Configurator conf = ...;
 * ProcessProvider chat = ProcessProviderManager.getProvider("OpenAI:gpt-4o", conf);
 * EmbeddingProvider embeddings = ProcessProviderManager.getEmbeddingProvider(
 *         "OpenAI:text-embedding-3-small", conf);
 * UsageStatistics.addUsage("OpenAI:gpt-4o", new Usage(500, 100, 200));
 * UsageStatistics.logUsage();
 * }</pre>
 *
 * @see org.machanism.machai.process.provider.ProcessProvider
 * @see org.machanism.machai.process.provider.EmbeddingProvider
 * @see org.machanism.macha.core.commons.configurator.Configurator
 */
package org.machanism.machai.process.manager;
