/* @guidance: >>> ${guidances}/package-info-javadoc.md */

/**
 * Provider contracts, shared lifecycle infrastructure, diagnostics, and local
 * dispatch implementations for Machai process integrations.
 *
 * <p>
 * The package separates the provider-facing lifecycle from provider-specific
 * transport and model APIs. {@link ProcessProvider} defines operations for
 * initialization, instructions, prompt submission, tool/prompt/resource
 * registration, execution, project-directory context, tool-error handling,
 * tool-name inspection, and clearing state. Implementations may retain request
 * or conversation state between calls, and their execution and reset semantics
 * can differ. Call {@link ProcessProvider#clear()} when beginning an independent
 * request if the implementation uses retained state.
 * </p>
 *
 * <h2>Contracts and shared infrastructure</h2>
 * <ul>
 * <li>
 * {@link ProcessProvider} is the main contract for process-oriented or
 * conversational providers. {@link EmbeddingProvider} is a separate contract
 * for generating text embedding vectors.
 * </li>
 * <li>
 * {@link ProcessProviderAdapter} forwards the provider contract to a configured
 * delegate and can be subclassed to add application concerns such as logging,
 * metrics, retries, or request shaping. Set the delegate before forwarding
 * calls; otherwise, forwarding dereferences an unset delegate. Note that its
 * current {@code addResources} implementation delegates to {@code addPrompts}
 * rather than the delegate's resource-registration method.
 * </li>
 * <li>
 * {@link AbstractAIProvider} centralizes shared configuration and request state,
 * tool invocation/error handling, and reflection-based registration of methods
 * annotated with {@link org.machanism.machai.process.tools.Tool},
 * {@link org.machanism.machai.process.tools.Prompt}, and
 * {@link org.machanism.machai.process.tools.Resource}. Concrete subclasses
 * provide provider-specific tool, prompt, resource, and model execution
 * behavior.
 * </li>
 * </ul>
 *
 * <h2>Included implementations</h2>
 * <ul>
 * <li>
 * {@link NoneProvider} deliberately discards lifecycle input, performs no
 * processing, returns {@code null} from {@link NoneProvider#perform()}, and
 * reports an immutable empty tool-name list. Initializing it with model
 * {@code "log"} enables INFO logging for initialization, prompt submission,
 * instructions, tool registration, project-directory and error-handling
 * changes, clearing, and execution. Prompt and resource registration are
 * silent; other model values disable this diagnostic logging.
 * </li>
 * <li>
 * {@link ToolsProvider} is a lightweight local tool dispatcher. It retains
 * prompt text and registered tools in registration order. When initialized
 * with model {@code "yaml"}, it parses the most recently submitted prompt as a
 * YAML mapping containing a {@code tool} name and optionally {@code params},
 * invokes the named tool, and serializes non-string results as JSON. Execution
 * requires a submitted prompt and a registered tool with the requested name.
 * Tool errors are configured to fail fast rather than be returned for
 * conversational recovery. Register annotated functions through
 * {@link ProcessProvider#addTools(org.machanism.machai.process.tools.FunctionTools,
 * String[])}; the protected registration hook is intended for subclass
 * implementations. This implementation inherits the no-op
 * {@link AbstractAIProvider#clear()} method, so clearing does not currently
 * discard its retained prompts or registered tools.
 * </li>
 * </ul>
 *
 * <h2>Supporting utilities</h2>
 * <p>
 * {@link ToolLogger} records tool, prompt, and resource invocation details,
 * abbreviating payloads at INFO level and retaining full payloads at DEBUG
 * level. {@link TypeConverter} converts reflected tool arguments from string or
 * JSON representations and maps Java parameter classes to simplified schema
 * type names. These utilities support provider infrastructure; they do not
 * select or instantiate providers.
 * </p>
 *
 * <h2>Typical usage</h2>
 * <p>
 * Register annotated host functions and submit a YAML request to the local
 * dispatcher. The YAML {@code tool} value must match a registered function
 * name; configurator construction is application-specific.
 * </p>
 * <pre>
 * ProcessProvider provider = new ToolsProvider();
 * provider.init("yaml", configurator);
 * provider.addTools(functionTools, null);
 * provider.prompt("tool: summarize\nparams:\n  path: README.md");
 * String result = provider.perform();
 * </pre>
 *
 * <p>
 * To deliberately disable processing, use the no-op implementation:
 * </p>
 * <pre>
 * ProcessProvider provider = new NoneProvider();
 * provider.init("log", configurator);
 * provider.prompt("This input is accepted and discarded.");
 * String result = provider.perform(); // always null
 * </pre>
 *
 * @see ProcessProvider
 * @see EmbeddingProvider
 * @see AbstractAIProvider
 * @see ProcessProviderAdapter
 * @see NoneProvider
 * @see ToolsProvider
 * @see ToolLogger
 * @see TypeConverter
 * @since 1.2.0
 */
package org.machanism.machai.process.provider;
