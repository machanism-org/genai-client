/* @guidance: >>> ${guidances}/package-info-javadoc.md */

/**
 * Provider integrations that connect Machai conversations to generative-AI
 * model services.
 *
 * <p>This package is the SDK-facing adapter layer for the provider contracts in
 * {@link org.machanism.machai.process.provider}. Its implementations translate
 * the conversation state and configured capabilities into backend-specific
 * requests, submit those requests, handle returned model output, execute
 * registered local functions when requested, and record reported token usage.
 * Providers that can create vectors also implement
 * {@link org.machanism.machai.process.provider.EmbeddingProvider}.</p>
 *
 * <h2>Provider implementations</h2>
 * <ul>
 * <li>{@link OpenAIProvider} uses the OpenAI Responses API. It accumulates text
 * inputs, builds requests with function tools and configured web-search or MCP
 * tools, executes local function calls and sends follow-up requests, records
 * response usage, and supports embeddings. Its client reads
 * {@code OPENAI_API_KEY} and the optional {@code OPENAI_BASE_URL}; timeout,
 * output-token, and tool-call limits are configurable as described in the
 * class documentation.</li>
 * <li>{@link AnthropicProvider} uses the Anthropic Beta Messages API. It
 * accumulates user messages and assistant/tool conversation content, can
 * forward MCP server definitions, supports web-search tool versions
 * {@code 20250305} and {@code 20260209}, invokes registered local tools, and
 * records input and output usage.</li>
 * <li>{@link CodeMieProvider} routes requests to OpenAI-compatible or Anthropic
 * implementations. Blank model names and supported prefixes such as
 * {@code gpt-}, {@code gemini-}, and embedding-model prefixes use
 * {@link OpenAIProvider}; {@code claude-} models use
 * {@link AnthropicProvider}. It obtains OAuth 2.0 access tokens using a
 * password grant when the configured username contains {@code @}, or client
 * credentials otherwise. The token endpoint can be overridden with
 * {@code AUTH_URL}.</li>
 * </ul>
 *
 * <h2>Shared infrastructure</h2>
 * <ul>
 * <li>{@link AbstractAIProvider} provides common configuration handling,
 * request limits, project-directory context, reflective registration of
 * methods annotated as tools, prompts, and resources, and safe local tool
 * invocation. It also reads shared web-search and sequential MCP configuration
 * groups and delegates backend-specific registration to subclass hooks.</li>
 * <li>{@link TypeConverter} converts reflected tool arguments to Java values
 * and maps Java classes to simplified schema type names. Its conversions cover
 * scalar values, files, lists, maps, and Jackson JSON values.</li>
 * </ul>
 *
 * <h2>Conversation lifecycle</h2>
 * <p>Initialize a provider with a model and a configured
 * {@link org.machanism.macha.core.commons.configurator.Configurator}, then add
 * prompts and any annotated tool, prompt, or resource definitions supported by
 * the concrete provider. Call {@code perform()} to submit the accumulated
 * conversation. A provider may make additional backend requests while it
 * resolves model tool calls. Conversation inputs and registered provider state
 * remain until {@link org.machanism.machai.process.provider.ProcessProvider#clear()}
 * is called. Treat each instance as state for one conversation; do not share it
 * concurrently without external synchronization.</p>
 *
 * <pre>
 * Configurator configurator = configuredCredentials();
 * ProcessProvider provider = new OpenAIProvider();
 * provider.init("gpt-4.1", configurator);
 * provider.prompt("Summarize the project architecture.");
 * String answer = provider.perform();
 * provider.clear();
 * </pre>
 *
 * <p>Credentials, endpoint selection, timeout and output-limit settings, web
 * search, MCP servers, and supported model capabilities differ by backend.
 * Consult the class-level documentation for the selected provider for its
 * accepted configuration and behavior. These classes are service adapters,
 * not a general-purpose tool registry; deterministic host-side workflows belong
 * in the separate tools-provider implementation.</p>
 *
 * @author Viktor Tovstyi
 * @since 1.2.0
 */
package org.machanism.machai.genai.provider;
