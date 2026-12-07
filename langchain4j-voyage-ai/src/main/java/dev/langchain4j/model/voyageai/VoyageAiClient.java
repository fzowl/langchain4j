package dev.langchain4j.model.voyageai;

import static dev.langchain4j.http.client.HttpMethod.POST;
import static dev.langchain4j.internal.Utils.ensureTrailingForwardSlash;
import static dev.langchain4j.internal.Utils.getOrDefault;
import static dev.langchain4j.internal.Utils.isNullOrEmpty;
import static dev.langchain4j.internal.ValidationUtils.ensureNotBlank;
import static dev.langchain4j.model.voyageai.VoyageAiJsonUtils.fromJson;
import static dev.langchain4j.model.voyageai.VoyageAiJsonUtils.toJson;
import static java.time.Duration.ofSeconds;

import dev.langchain4j.http.client.HttpClient;
import dev.langchain4j.http.client.HttpClientBuilder;
import dev.langchain4j.http.client.HttpClientBuilderLoader;
import dev.langchain4j.http.client.HttpRequest;
import dev.langchain4j.http.client.SuccessfulHttpResponse;
import dev.langchain4j.http.client.log.LoggingHttpClient;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.function.Supplier;
import org.slf4j.Logger;

class VoyageAiClient {

    public static final String DEFAULT_BASE_URL = "https://api.voyageai.com/v1/";
    static final String MONGODB_BASE_URL = "https://ai.mongodb.com/v1/";
    private static final String MONGODB_API_KEY_PREFIX = "al-";

    private static final String MODEL_HEADER = "X-Voyage-Model";
    private static final String WRAPPER_HEADER = "X-Voyage-Wrapper";
    private static final String WRAPPER = readWrapper();

    /**
     * The {@code name/version} of this project, sent in {@code X-Voyage-Wrapper} so that Voyage AI knows the
     * requests come from LangChain4j. Read from a resource filled in at build time.
     */
    private static String readWrapper() {
        try (InputStream in = VoyageAiClient.class.getResourceAsStream("/langchain4j-voyage-ai.properties")) {
            if (in == null) {
                throw new IllegalStateException("langchain4j-voyage-ai.properties is missing from the classpath");
            }
            Properties properties = new Properties();
            properties.load(in);
            return ensureNotBlank(properties.getProperty("name"), "name") + "/"
                    + ensureNotBlank(properties.getProperty("version"), "version");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * The base URL used when none is given: the MongoDB endpoint for an API key that starts with {@code al-}
     * (the rule of the official Voyage AI SDKs), the Voyage AI endpoint otherwise.
     */
    static String defaultBaseUrl(String apiKey) {
        return apiKey != null && apiKey.startsWith(MONGODB_API_KEY_PREFIX) ? MONGODB_BASE_URL : DEFAULT_BASE_URL;
    }

    private final HttpClient httpClient;
    private final String baseUrl;
    private final Map<String, String> defaultHeaders;
    private final Supplier<Map<String, String>> customHeadersSupplier;

    VoyageAiClient(Builder builder) {
        HttpClientBuilder httpClientBuilder =
                getOrDefault(builder.httpClientBuilder, HttpClientBuilderLoader::loadHttpClientBuilder);

        HttpClient httpClient = httpClientBuilder
                .connectTimeout(
                        getOrDefault(getOrDefault(builder.timeout, httpClientBuilder.connectTimeout()), ofSeconds(15)))
                .readTimeout(
                        getOrDefault(getOrDefault(builder.timeout, httpClientBuilder.readTimeout()), ofSeconds(60)))
                .build();

        if (builder.logRequests != null && builder.logRequests
                || builder.logResponses != null && builder.logResponses) {
            this.httpClient =
                    new LoggingHttpClient(httpClient, builder.logRequests, builder.logResponses, builder.logger);
        } else {
            this.httpClient = httpClient;
        }

        this.baseUrl = ensureTrailingForwardSlash(
                ensureNotBlank(getOrDefault(builder.baseUrl, defaultBaseUrl(builder.apiKey)), "baseUrl"));

        Map<String, String> defaultHeaders = new HashMap<>();
        defaultHeaders.put(WRAPPER_HEADER, WRAPPER);
        if (builder.apiKey != null) {
            defaultHeaders.put("Authorization", "Bearer " + builder.apiKey);
        }
        this.defaultHeaders = defaultHeaders;
        this.customHeadersSupplier = getOrDefault(builder.customHeadersSupplier, () -> Map::of);
    }

    private Map<String, String> buildRequestHeaders(String model) {
        // header names are case-insensitive: a custom header must not be able to shadow the model header
        Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        headers.putAll(defaultHeaders);
        Map<String, String> dynamicHeaders = customHeadersSupplier.get();
        if (!isNullOrEmpty(dynamicHeaders)) {
            headers.putAll(dynamicHeaders);
        }
        // Voyage AI requires this header on every request, always equal to the model in the body
        headers.put(MODEL_HEADER, ensureNotBlank(model, "model"));
        return headers;
    }

    EmbeddingResponse embed(EmbeddingRequest request) {

        HttpRequest httpRequest = HttpRequest.builder()
                .method(POST)
                .url(baseUrl + "embeddings")
                .body(toJson(request))
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "application/json")
                .addHeaders(buildRequestHeaders(request.getModel()))
                .build();

        SuccessfulHttpResponse successfulHttpResponse = httpClient.execute(httpRequest);

        return fromJson(successfulHttpResponse.body(), EmbeddingResponse.class);
    }

    ContextualizedEmbeddingResponse contextualizedEmbed(ContextualizedEmbeddingRequest request) {

        HttpRequest httpRequest = HttpRequest.builder()
                .method(POST)
                .url(baseUrl + "contextualizedembeddings")
                .body(toJson(request))
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "application/json")
                .addHeaders(buildRequestHeaders(request.getModel()))
                .build();

        SuccessfulHttpResponse successfulHttpResponse = httpClient.execute(httpRequest);

        return fromJson(successfulHttpResponse.body(), ContextualizedEmbeddingResponse.class);
    }

    EmbeddingResponse multimodalEmbed(MultimodalEmbeddingRequest request) {

        HttpRequest httpRequest = HttpRequest.builder()
                .method(POST)
                .url(baseUrl + "multimodalembeddings")
                .body(toJson(request))
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "application/json")
                .addHeaders(buildRequestHeaders(request.getModel()))
                .build();

        SuccessfulHttpResponse successfulHttpResponse = httpClient.execute(httpRequest);

        return fromJson(successfulHttpResponse.body(), EmbeddingResponse.class);
    }

    RerankResponse rerank(RerankRequest request) {
        HttpRequest httpRequest = HttpRequest.builder()
                .method(POST)
                .url(baseUrl + "rerank")
                .body(toJson(request))
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "application/json")
                .addHeaders(buildRequestHeaders(request.getModel()))
                .build();

        SuccessfulHttpResponse successfulHttpResponse = httpClient.execute(httpRequest);

        return fromJson(successfulHttpResponse.body(), RerankResponse.class);
    }

    static Builder builder() {
        return new Builder();
    }

    static class Builder {

        private HttpClientBuilder httpClientBuilder;
        private String baseUrl;
        private Duration timeout;
        private String apiKey;
        private Boolean logRequests;
        private Boolean logResponses;
        private Logger logger;
        private Supplier<Map<String, String>> customHeadersSupplier;

        Builder httpClientBuilder(HttpClientBuilder httpClientBuilder) {
            this.httpClientBuilder = httpClientBuilder;
            return this;
        }

        Builder baseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
            return this;
        }

        Builder timeout(Duration timeout) {
            this.timeout = timeout;
            return this;
        }

        Builder apiKey(String apiKey) {
            this.apiKey = apiKey;
            return this;
        }

        Builder logRequests(Boolean logRequests) {
            this.logRequests = logRequests;
            return this;
        }

        Builder logResponses(Boolean logResponses) {
            this.logResponses = logResponses;
            return this;
        }

        /**
         * @param logger an alternate {@link Logger} to be used instead of the default one provided by Langchain4J for logging requests and responses.
         * @return {@code this}.
         */
        Builder logger(Logger logger) {
            this.logger = logger;
            return this;
        }

        /**
         * Custom headers to be added to each HTTP request.
         *
         * @param customHeaders a map of headers
         * @return builder
         */
        Builder customHeaders(Map<String, String> customHeaders) {
            this.customHeadersSupplier = () -> customHeaders;
            return this;
        }

        /**
         * A supplier for custom headers to be added to each HTTP request.
         * The supplier is called before each request, allowing dynamic header values.
         * For example, this is useful for OAuth2 tokens that expire and need refreshing.
         *
         * @param customHeadersSupplier a supplier that provides a map of headers
         * @return builder
         */
        Builder customHeaders(Supplier<Map<String, String>> customHeadersSupplier) {
            this.customHeadersSupplier = customHeadersSupplier;
            return this;
        }

        VoyageAiClient build() {
            return new VoyageAiClient(this);
        }
    }
}
