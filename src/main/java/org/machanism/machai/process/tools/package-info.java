/* @guidance: >>> ${guidances}/package-info-javadoc.md */

/**
 * Defines the provider-neutral API for declaring, discovering, registering, and
 * executing application capabilities as tools, prompts, and resources.
 *
 * <p>The package separates capability metadata from provider integration. The
 * {@link Tool}, {@link Prompt}, and {@link Resource} annotations declare methods
 * that expose callable operations, prompt content, and URI-addressable content.
 * {@link Param} describes method parameters, and {@link Role} identifies the
 * participant associated with a prompt. These annotations are retained at
 * runtime so an integration can inspect declarations when registering them.</p>
 *
 * <p>{@link FunctionTools} is the marker service-provider interface for bundles
 * of related declarations. {@link FunctionToolsLoader} discovers implementations
 * with {@link java.util.ServiceLoader}, applies any {@link SupportedFor}
 * application-class compatibility rules, and registers compatible bundles with
 * a {@link org.machanism.machai.process.provider.ProcessProvider}. Registration
 * is performed in discovery order; the loader does not deduplicate providers.
 * The loader also supports the legacy service-descriptor name documented by its
 * implementation.</p>
 *
 * <p>For programmatic invocation, {@link ToolFunction} accepts a JSON parameter
 * tree and optional context objects. {@link ParamDescriptor} represents
 * parameter metadata outside annotations. {@link CommandResult} carries a
 * command's message, exit code, and log report. The exception types distinguish
 * structured error results ({@link ErrorResultException}), general unchecked
 * tool failures ({@link ToolException}), checked execution failures
 * ({@link ToolExecutionException}), and control-flow signals for ending a task
 * without stopping the host application ({@link SpecialException} and
 * {@link EndTaskException}). Provider integrations define how these outcomes are
 * translated to their protocol.</p>
 *
 * <h2>Declaring capabilities</h2>
 * <p>Annotate methods with {@link Tool} for invokable operations, {@link Prompt}
 * for prompt-producing methods, or {@link Resource} for content identified by
 * one or more URIs. Each annotation requires a description. Tool and prompt
 * names, and resource MIME types, use their respective {@code NOT_DEFINED}
 * sentinel when omitted; integrations should interpret the sentinel according
 * to their naming and schema rules instead of exposing it to consumers. A
 * {@link Prompt} defaults to {@link Role#USER}. Annotate method parameters with
 * {@link Param} to publish names, descriptions, and default values.</p>
 *
 * <p>{@link ParamDescriptor#getDescription()} and
 * {@link ParamDescriptor#getDefaultValue()} translate the {@link Param#NULL}
 * and {@link Param#NOT_DEFINED} string sentinels to {@code null} where
 * applicable. Providers remain responsible for validating declarations,
 * converting input values, invoking methods, and serializing returned values.</p>
 *
 * <h2>Discovery and compatibility</h2>
 * <p>Implement {@link FunctionTools} in a class that groups related annotated
 * methods, then publish its fully qualified class name in
 * {@code META-INF/services/org.machanism.machai.process.tools.FunctionTools}.
 * {@link FunctionToolsLoader#applyTools(
 * org.machanism.machai.process.provider.ProcessProvider, String[], Class)}
 * passes compatible implementations to the provider for tool, prompt, and
 * resource registration. An absent {@link SupportedFor} annotation, or an
 * annotation with an empty {@link SupportedFor#value()} array, allows every
 * application class. Otherwise, the requested application class must be
 * assignable to a listed class. A matching class in
 * {@link SupportedFor#excludes()} vetoes that match.</p>
 *
 * <h2>Executing tools and handling outcomes</h2>
 * <p>Use {@link ToolFunction} when a provider needs a callback rather than
 * reflective method invocation. Its
 * {@link ToolFunction#apply(com.fasterxml.jackson.databind.JsonNode, Object[])}
 * method receives a JSON parameter tree and optional context objects, such as a
 * working-directory {@link java.io.File} or a
 * {@link org.machanism.macha.core.commons.configurator.Configurator}, and may
 * throw an exception. {@link ToolFunction#SESSION_ID_PARAM_NAME} defines the
 * standard session identifier key.</p>
 *
 * <p>Throw {@link ErrorResultException} to return a structured payload through
 * an exception message; non-string payloads are serialized as JSON when
 * possible. Use {@link ToolExecutionException} for checked failures from tool
 * execution. {@link SpecialException} and {@link EndTaskException} signal that
 * the current task should finish while the host application remains running.
 * Provider integrations should catch and map these exceptions to their
 * protocol.</p>
 *
 * <h2>Example</h2>
 * <pre>{@code
 * public final class ProjectTools implements FunctionTools {
 *     @Tool(description = "Reads a project resource by relative path.")
 *     public String readResource(
 *             @Param(description = "Path relative to the project root.") String path) {
 *         return loadProjectResource(path);
 *     }
 * }
 * }</pre>
 *
 * <p>Keep published tool names, resource URI identifiers, and descriptions
 * stable when clients depend on them. Document the context object types expected
 * by each {@link ToolFunction}, and package every service descriptor with its
 * implementation.</p>
 */
package org.machanism.machai.process.tools;
