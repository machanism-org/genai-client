package org.machanism.machai.genai.provider;

import java.io.File;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.machanism.macha.core.commons.configurator.Configurator;
import org.machanism.machai.process.manager.Usage;
import org.machanism.machai.process.manager.UsageStatistics;
import org.machanism.machai.process.provider.AbstractAIProvider;
import org.machanism.machai.process.provider.EmbeddingProvider;
import org.machanism.machai.process.provider.ProcessProvider;
import org.machanism.machai.process.tools.EndTaskException;
import org.machanism.machai.process.tools.ParamDescriptor;
import org.machanism.machai.process.tools.ToolFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.core.JsonString;
import com.openai.core.JsonValue;
import com.openai.core.Timeout;
import com.openai.models.Reasoning;
import com.openai.models.ReasoningEffort;
import com.openai.models.embeddings.CreateEmbeddingResponse;
import com.openai.models.embeddings.EmbeddingCreateParams;
import com.openai.models.models.Model;
import com.openai.models.responses.FunctionTool;
import com.openai.models.responses.FunctionTool.Parameters;
import com.openai.models.responses.Response;
import com.openai.models.responses.ResponseCreateParams;
import com.openai.models.responses.ResponseCreateParams.Builder;
import com.openai.models.responses.ResponseFunctionToolCall;
import com.openai.models.responses.ResponseInputItem;
import com.openai.models.responses.ResponseInputItem.Message;
import com.openai.models.responses.ResponseInputItem.Message.Role;
import com.openai.models.responses.ResponseOutputItem;
import com.openai.models.responses.ResponseOutputMessage;
import com.openai.models.responses.ResponseOutputMessage.Content;
import com.openai.models.responses.ResponseOutputText;
import com.openai.models.responses.ResponseReasoningItem;
import com.openai.models.responses.ResponseUsage;
import com.openai.models.responses.Tool;
import com.openai.models.responses.WebSearchTool;
import com.openai.models.responses.WebSearchTool.UserLocation;
import com.openai.services.blocking.ModelService;

/**
 * OpenAI-backed {@link ProcessProvider} implementation.
 *
 * <p>
 * This provider adapts the Machai provider abstraction to the OpenAI Java SDK
 * Responses API. It supports prompting, file inputs, tool/function calling,
 * optional web search and MCP tools, and embedding generation.
 * </p>
 *
 * <h2>Configuration</h2>
 *
 * <p>
 * Configuration values are read from the {@link Configurator} passed to
 * {@link #init(String, Configurator)}.
 * </p>
 * <ul>
 * <li>{@code chatModel} (required): model identifier passed to the OpenAI
 * Responses API, for example {@code gpt-4.1} or {@code gpt-4o}.</li>
 * <li>{@code OPENAI_API_KEY} (required): API key used to authenticate with the
 * OpenAI API.</li>
 * <li>{@code OPENAI_BASE_URL} (optional): base URL for OpenAI-compatible
 * endpoints. If unset, the SDK default base URL is used.</li>
 * <li>{@code GENAI_TIMEOUT} (optional): request timeout in seconds. If missing,
 * {@code 0}, or negative, the SDK default timeouts are used.</li>
 * <li>{@code MAX_OUTPUT_TOKENS} (optional): maximum number of output tokens.
 * Defaults to {@value #MAX_OUTPUT_TOKENS}.</li>
 * <li>{@code MAX_TOOL_CALLS} (optional): maximum number of tool calls the model
 * may issue in a single response loop. A value of {@code 0} leaves the limit
 * unset.</li>
 * <li>{@code WebSearchTool.type} (optional): enables the built-in web search
 * tool when present.</li>
 * <li>{@code WebSearchTool.city} (optional): city value for the web search user
 * location.</li>
 * <li>{@code WebSearchTool.country} (optional): country value for the web
 * search user location.</li>
 * <li>{@code WebSearchTool.region} (optional): region value for the web search
 * user location.</li>
 * <li>{@code MCP.url}, {@code MCP.name}, {@code MCP.description},
 * {@code MCP.authorization} (optional): registers an MCP server tool. A group
 * is registered only when its {@code name} is set.</li>
 * <li>{@code MCP_1.url}, {@code MCP_1.name}, {@code MCP_1.description},
 * {@code MCP_1.authorization} and similarly numbered groups (optional):
 * registers additional MCP server tools. Group {@code MCP_1} is always read;
 * each later group is read only if the previous numbered group has a URL.</li>
 * </ul>
 */
public class OpenAIProvider extends AbstractAIProvider implements EmbeddingProvider {

	/**
	 * Creates an OpenAI provider instance.
	 */
	public OpenAIProvider() {
		// SonarQube java:S1186: public no-argument constructor is required for
		// reflective provider loading.
	}

	/** Logger instance for this provider. */
	static Logger logger = LoggerFactory.getLogger(OpenAIProvider.class);

	/**
	 * Configuration/environment key used by OpenAI-compatible clients to provide
	 * the API key.
	 *
	 * <p>
	 * For CodeMie this value is set to the retrieved OAuth 2.0 access token.
	 * </p>
	 */
	public static final String OPENAI_API_KEY = "OPENAI_API_KEY";

	/**
	 * Configuration/environment key used to override the OpenAI-compatible base
	 * URL.
	 */
	public static final String OPENAI_BASE_URL_NAME = "OPENAI_BASE_URL";

	/** Maps tools to handler functions. */
	final Map<Tool, ToolFunction> toolMap = new HashMap<>();

	/** Accumulated request input items for the current conversation. */
	final List<ResponseInputItem> inputs = new ArrayList<>();

	/** Cached OpenAI client, reused while the connection settings stay the same. */
	private OpenAIClient client;

	/** Base URL the cached client was built with. */
	private String clientBaseUrl;

	/** API key the cached client was built with. */
	private String clientApiKey;

	/** Timeout in seconds the cached client was built with. */
	private long clientTimeout;

	/**
	 * Adds the built-in OpenAI web search tool when configured.
	 */
	@Override
	protected void addWebSearch(String type, String city, String country, String region) {
		UserLocation.Builder location = UserLocation.builder();
		location.type(WebSearchTool.UserLocation.Type.APPROXIMATE);

		if (DEFAULT_WEBSEARCH_TYPE_NAME.equals(type)) {
			type = "web-search-preview";
		}

		com.openai.models.responses.WebSearchTool.Builder webSearch = WebSearchTool.builder()
				.type(WebSearchTool.Type.of(type));

		if (city != null) {
			location.city(city);
		}

		if (country != null) {
			location.country(country);
		}

		if (region != null) {
			location.region(region);
		}

		webSearch.userLocation(location.build());
		Tool tool = Tool.ofWebSearch(webSearch.build());
		toolMap.put(tool, null);
	}

	/**
	 * Adds one or more MCP server tools from configuration.
	 */
	@Override
	protected void addMcpServer(String label, String url, String authorization, String description) {
		com.openai.models.responses.Tool.Mcp.Builder builder = Tool.Mcp.builder();

		builder.serverLabel(label);
		builder.serverUrl(url);

		if (description != null) {
			builder.serverDescription(description);
		}
		if (authorization != null) {
			builder.authorization(authorization);
		}

		Tool tool = Tool.ofMcp(builder.build());
		toolMap.put(tool, null);
	}

	/**
	 * Registers a function tool for the current provider instance.
	 *
	 * <p>
	 * The {@code paramsDesc} entries must follow the format
	 * {@code name:type:required:description}. The parameter schema passed to OpenAI
	 * is a JSON Schema object of type {@code object}.
	 * </p>
	 *
	 * @param name        tool function name
	 * @param description tool description
	 * @param function    handler callback for tool execution
	 * @param paramsDesc  parameter descriptors in the format
	 *                    {@code name:type:required:description}
	 */
	protected void addTool(String name, String description, ToolFunction function, ParamDescriptor... paramsDesc) {
		Map<String, Map<String, Object>> fromValue = new HashMap<>();
		ObjectMapper mapper = new ObjectMapper();
		ArrayNode requiredProps = mapper.createArrayNode();
		if (paramsDesc != null) {
			for (ParamDescriptor pDesc : paramsDesc) {
				if (!PROJECT_DIR_PARAM_NAME.equals(pDesc.getName())) {
					if (pDesc.isRequired()) {
						requiredProps.add(pDesc.getName());
					}
					Map<String, Object> value = new HashMap<>();
					value.put("type", pDesc.getType());
					value.put("description", pDesc.getDescription());
					if (!pDesc.isRequired()) {
						value.put("default", pDesc.getDefaultValue());
					}

					fromValue.put(pDesc.getName(), value);
				}
			}
		}
		JsonValue propsVal = JsonValue.fromJsonNode(mapper.convertValue(fromValue, JsonNode.class));
		JsonValue requiredVal = JsonValue.fromJsonNode(requiredProps);
		Parameters params = Parameters.builder().putAdditionalProperty("properties", propsVal)
				.putAdditionalProperty("type", JsonString.of("object")).putAdditionalProperty("required", requiredVal)
				.build();
		FunctionTool.Builder toolBuilder = FunctionTool.builder().name(name).description(description);
		toolBuilder.parameters(params);
		Tool tool = Tool.ofFunction(toolBuilder.strict(false).build());
		toolMap.put(tool, function);
	}

	/**
	 * Adds a text prompt to the current request input.
	 *
	 * @param text the prompt string
	 */
	@Override
	public void prompt(String text) {
		Message message = com.openai.models.responses.ResponseInputItem.Message.builder().role(Role.USER)
				.addInputTextContent(text).build();
		inputs.add(ResponseInputItem.ofMessage(message));
	}

	/**
	 * Executes a request using the currently configured model, inputs, and tools.
	 *
	 * <p>
	 * If the response contains tool calls, the provider executes the matching tool
	 * handlers and continues the conversation until a final text response is
	 * produced.
	 * </p>
	 *
	 * @return the final model response text, or {@code null} if no text was
	 *         produced
	 */
	@Override
	public String perform() {
		ResponseCreateParams params = createResponseBuilder(inputs);
		return parseResponse(call(params));
	}

	/**
	 * Submits a Responses API request and records any usage reported by OpenAI.
	 *
	 * @param params immutable request parameters to submit
	 * @return response returned by the OpenAI Responses API
	 */
	private Response call(ResponseCreateParams params) {
		if (logger.isDebugEnabled()) {
			logger.debug("GenAI service request params: {}", params);
		}
		Response response = getClient().responses().create(params);
		if (logger.isDebugEnabled()) {
			logger.debug("GenAI service response: {}", response);
		}

		captureUsage(response.usage());
		return response;
	}

	/**
	 * Parses the given response and handles function tool calls.
	 *
	 * <p>
	 * Tool calls are executed via {@link #callFunction(ResponseFunctionToolCall)}.
	 * If tool calls are present, the method creates and sends a follow-up request
	 * with both the tool call and tool output attached, and repeats until the model
	 * returns a final message.
	 * </p>
	 *
	 * @param response response object
	 * @return response string, potentially after one or more tool call iterations
	 */
	private String parseResponse(Response response) {
		String result = null;
		Response current = response;
		while (current != null) {
			boolean anyToolCalls = false;
			String text = null;
			for (ResponseOutputItem item : current.output()) {
				if (item.isFunctionCall()) {
					anyToolCalls = true;
					handleFunctionCall(item.asFunctionCall());
				}
				String reasoning = extractReasoningText(item);
				if (StringUtils.isNotBlank(reasoning)) {
					text = reasoning;
				}
				String messageText = extractMessageText(item);
				if (StringUtils.isNotBlank(messageText)) {
					text = messageText;
				}
			}

			if (!anyToolCalls) {
				result = text;
				break;

			} else {
				ResponseCreateParams params = createResponseBuilder(this.inputs);

				logger.debug("Sending follow-up request to LLM service for tool call resolution.");
				current = call(params);
			}
		}

		return result;
	}

	/**
	 * Records a function call in the conversation, executes it, and appends the
	 * resulting function output item.
	 *
	 * @param functionCall the function call returned by the model
	 */
	private void handleFunctionCall(ResponseFunctionToolCall functionCall) {
		inputs.add(ResponseInputItem.ofFunctionCall(functionCall));

		Object value = callFunction(functionCall);
		if (value == null) {
			// Every function call must be answered with an output item, otherwise the
			// follow-up request is rejected by the Responses API.
			value = Boolean.TRUE;
		}
		inputs.add(ResponseInputItem.ofFunctionCallOutput(ResponseInputItem.FunctionCallOutput.builder()
				.callId(functionCall.callId()).outputAsJson(value).build()));
	}

	/**
	 * Extracts reasoning text from a response output item when present.
	 *
	 * @param item response output item
	 * @return reasoning text, or {@code null} when unavailable
	 */
	private String extractReasoningText(ResponseOutputItem item) {
		if (!item.isReasoning()) {
			return null;
		}
		ResponseReasoningItem reasoningItem = item.asReasoning();
		Optional<List<com.openai.models.responses.ResponseReasoningItem.Content>> maybeContent = reasoningItem
				.content();
		return maybeContent.map(this::firstNonBlankReasoning).orElse(null);
	}

	/**
	 * Returns the first non-blank reasoning fragment.
	 *
	 * @param contents reasoning content fragments
	 * @return first non-blank reasoning text, or {@code null} when none exists
	 */
	private String firstNonBlankReasoning(List<com.openai.models.responses.ResponseReasoningItem.Content> contents) {
		for (com.openai.models.responses.ResponseReasoningItem.Content content : contents) {
			String reasoning = content.text();
			if (StringUtils.isNotBlank(reasoning)) {
				logger.info("LLM Reasoning: {}", reasoning);
				return reasoning;
			}
		}
		return null;
	}

	/**
	 * Extracts text content from a message output item.
	 *
	 * @param item response output item
	 * @return message text, or {@code null} when unavailable
	 */
	private String extractMessageText(ResponseOutputItem item) {
		if (!item.isMessage()) {
			return null;
		}
		ResponseOutputMessage outMessage = item.asMessage();
		for (Content content : outMessage.content()) {
			Optional<com.openai.models.responses.ResponseOutputText> maybeOutputText = content.outputText();
			if (maybeOutputText.isPresent()) {
				ResponseOutputText responseOutputText = maybeOutputText.get();
				try {
					String candidate = responseOutputText.text();
					if (StringUtils.isNotBlank(candidate)) {
						return candidate;
					}
				} catch (Exception e) {
					return null;
				}
			}
		}

		inputs.add(ResponseInputItem.ofResponseOutputMessage(outMessage));
		return null;
	}

	/**
	 * Builds the request parameters for the OpenAI Responses API.
	 *
	 * @param inputs input items to send
	 * @return immutable request parameters
	 */
	private ResponseCreateParams createResponseBuilder(List<ResponseInputItem> inputs) {
		Builder builder = ResponseCreateParams.builder().model(getModel());
		builder.store(false);

		if (getMaxToolCalls() > 0) {
			builder.maxToolCalls(getMaxToolCalls());
		}
		builder.maxOutputTokens(getMaxOutputTokens());
		builder.instructions(getInstructions());
		builder.inputOfResponse(inputs);

		if (Strings.CS.startsWithAny(getModel(), "gpt-5.5")) {
			builder.reasoning(Reasoning.builder().effort(ReasoningEffort.NONE).build());
		}

		List<Tool> collect = new ArrayList<>(toolMap.keySet());
		builder.tools(collect);
		return builder.build();
	}

	/**
	 * Executes a function tool call by finding a registered tool with the same name
	 * and delegating to its handler.
	 *
	 * <p>
	 * The handler is invoked with the parsed JSON arguments as a Jackson
	 * {@link JsonNode}, followed by the context objects: the configured
	 * {@link #setProjectDir(File)} value and the provider configurator.
	 * </p>
	 * <p>
	 * If no matching tool is registered, or the arguments cannot be parsed, an
	 * error text is returned so that the model can recover conversationally.
	 * </p>
	 *
	 * @param functionCall call details
	 * @return result from function handler, an error message when the tool is
	 *         unknown or its arguments cannot be parsed, or {@code null} if the
	 *         handler returned {@code null}
	 */
	private Object callFunction(ResponseFunctionToolCall functionCall) {
		Object result = null;
		String name = functionCall.name();
		try {
			String arguments = functionCall.arguments();
			JsonNode params = new ObjectMapper().readTree(arguments);

			File file = getProjectDir();
			boolean found = false;
			Set<Entry<Tool, ToolFunction>> entrySet = toolMap.entrySet();
			for (Entry<Tool, ToolFunction> entry : entrySet) {
				if (entry.getValue() != null
						&& normalize(name).equals(normalize(entry.getKey().asFunction().name()))) {
					found = true;
					result = safelyInvokeTool(name, entry.getValue(), params, file);
					break;
				}
			}

			if (!found) {
				logger.warn("Unknown tool requested by the model: {}", name);
				result = ERROR_TOOL_RESULT_PREFIX + ", Reason: unknown tool '" + name + "'";
			}

		} catch (JsonProcessingException e) {
			logger.error("Arguments parsing failed.", e);
			result = e.toString();
		}

		return result;
	}

	/**
	 * Clears all accumulated inputs for the next request.
	 */
	@Override
	public void clear() {
		inputs.clear();
	}

	/**
	 * Returns the underlying OpenAI client.
	 *
	 * <p>
	 * The client is created lazily and reused across requests. It is rebuilt (and
	 * the previous instance closed) only when {@code OPENAI_BASE_URL},
	 * {@code OPENAI_API_KEY} or {@code GENAI_TIMEOUT} changes in the configurator,
	 * for example when an OAuth 2.0 access token is refreshed.
	 * </p>
	 *
	 * @return OpenAI client
	 * @throws IllegalArgumentException if the chat model name is blank
	 */
	public synchronized OpenAIClient getClient() {
		Configurator config = getConfigurator();
		String baseUrl = config.get(OPENAI_BASE_URL_NAME);
		String apiKey = config.get(OPENAI_API_KEY);
		setTimeout(config.getLong("GENAI_TIMEOUT", 0L));
		long timeoutSeconds = getTimeout();

		if (client == null || !Objects.equals(baseUrl, clientBaseUrl) || !Objects.equals(apiKey, clientApiKey)
				|| timeoutSeconds != clientTimeout) {
			if (client != null) {
				client.close();
			}
			client = buildClient(baseUrl, apiKey, timeoutSeconds);
			clientBaseUrl = baseUrl;
			clientApiKey = apiKey;
			clientTimeout = timeoutSeconds;
		}

		if (StringUtils.isBlank(getModel())) {
			ModelService models = client.models();
			List<String> items = models.list().items().stream().map(Model::id).collect(Collectors.toList());
			throw new EndTaskException(
					"LLM Model name is required. Model list: " + StringUtils.join(items, ", "));
		}
		return client;
	}

	/**
	 * Builds a new OpenAI client for the given connection settings.
	 *
	 * @param baseUrl        optional base URL of an OpenAI-compatible endpoint
	 * @param apiKey         API key (or access token) used for authentication
	 * @param timeoutSeconds request timeout in seconds; {@code 0} keeps the SDK
	 *                       default timeouts
	 * @return a new OpenAI client
	 */
	private OpenAIClient buildClient(String baseUrl, String apiKey, long timeoutSeconds) {
		OpenAIOkHttpClient.Builder clientBuilder = OpenAIOkHttpClient.builder();
		clientBuilder.apiKey(apiKey);
		if (baseUrl != null) {
			clientBuilder.baseUrl(baseUrl);
		}
		if (timeoutSeconds != 0) {
			Duration ofSeconds = Duration.ofSeconds(timeoutSeconds);
			Timeout timeout = Timeout.builder().request(ofSeconds).read(ofSeconds).write(ofSeconds)
					.connect(ofSeconds).build();
			clientBuilder.timeout(timeout);
		}

		clientBuilder.maxRetries(3);
		return clientBuilder.build();
	}

	/**
	 * Captures and records usage statistics from an optional {@link ResponseUsage}
	 * instance.
	 * <p>
	 * If the provided {@code usage} is present, this method extracts input tokens,
	 * cached input tokens, and output tokens from the {@link ResponseUsage} object,
	 * constructs a new {@link Usage} record, and adds it to the
	 * {@link UsageStatistics} for the current chat model.
	 * </p>
	 *
	 * @param usage an {@link Optional} containing the {@link ResponseUsage} details
	 *              to record; if not present, no action is taken
	 */
	protected void captureUsage(Optional<ResponseUsage> usage) {
		if (usage.isPresent()) {
			ResponseUsage responseUsage = usage.get();
			long inputTokens = responseUsage.inputTokens();
			long inputCachedTokens = responseUsage.inputTokensDetails().cachedTokens();
			long outputTokens = responseUsage.outputTokens();

			Usage lastUsage = new Usage(inputTokens, inputCachedTokens, outputTokens);
			UsageStatistics.addUsage(getModel(), lastUsage);
		}
	}

	/**
	 * Requests an embedding vector for the given input text.
	 *
	 * @param text       input to embed
	 * @param dimensions number of dimensions requested from the embedding model
	 * @return embedding as a list of {@code double} values, or an empty list when
	 *         {@code text} is {@code null}
	 */
	@Override
	public List<Double> embedding(String text, long dimensions) {
		List<Double> result;
		if (text != null) {
			EmbeddingCreateParams params = EmbeddingCreateParams.builder().input(text).model(getModel())
					.dimensions(dimensions).build();
			CreateEmbeddingResponse response = getClient().embeddings().create(params);
			result = response.data().get(0).embedding().stream().map(Double::valueOf).collect(Collectors.toList());
		} else {
			result = Collections.emptyList();
		}
		return result;
	}

	/**
	 * Returns the names of function tools registered with this provider.
	 *
	 * @return a list of registered function-tool names
	 */
	@Override
	public List<String> getToolNames() {
		return toolMap.keySet().stream()
				.filter(Tool::isFunction)
				.map(t -> t.asFunction().name())
				.collect(Collectors.toList());
	}

}
