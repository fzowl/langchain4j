package dev.langchain4j.model.voyageai;

import static org.assertj.core.api.Assertions.assertThat;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.http.client.HttpRequest;
import dev.langchain4j.http.client.MockHttpClient;
import dev.langchain4j.http.client.MockHttpClientBuilder;
import dev.langchain4j.model.embedding.request.EmbeddingRequest;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class VoyageAiHeadersTest {

    private static HttpRequest requestOf(Consumer<MockHttpClientBuilder> call) {
        MockHttpClient mock = new MockHttpClient();
        try {
            call.accept(new MockHttpClientBuilder(mock));
        } catch (Exception ignored) {
            // the reply of the mock is empty, only the request matters
        }
        return mock.request();
    }

    private static void assertVoyageHeaders(HttpRequest request, String model) {
        assertThat(request.headers().get("X-Voyage-Model")).containsExactly(model);
        assertThat(request.headers().get("X-Voyage-Wrapper"))
                .singleElement()
                .satisfies(wrapper -> assertThat(wrapper).matches("langchain4j/\\d+\\.\\d+\\.\\d+.*"));
        // the User-Agent identifies the Voyage SDKs, LangChain4j must not claim to be one
        assertThat(request.headers().getOrDefault("User-Agent", List.of()))
                .noneMatch(userAgent -> userAgent.startsWith("voyageai-"));
    }

    @Test
    void should_send_the_model_and_wrapper_headers_on_every_endpoint() {
        assertVoyageHeaders(
                requestOf(http -> VoyageAiEmbeddingModel.builder()
                        .httpClientBuilder(http)
                        .apiKey("pa-key")
                        .modelName("voyage-4-lite")
                        .maxRetries(0)
                        .build()
                        .embed("hello")),
                "voyage-4-lite");

        assertVoyageHeaders(
                requestOf(http -> VoyageAiEmbeddingModel.builder()
                        .httpClientBuilder(http)
                        .apiKey("pa-key")
                        .modelName("voyage-multimodal-3.5")
                        .maxRetries(0)
                        .build()
                        .embed("hello")),
                "voyage-multimodal-3.5");

        assertVoyageHeaders(
                requestOf(http -> VoyageAiContextualizedEmbeddingModel.builder()
                        .httpClientBuilder(http)
                        .apiKey("pa-key")
                        .modelName("voyage-context-4")
                        .maxRetries(0)
                        .build()
                        .embedDocuments(List.of("doc"))),
                "voyage-context-4");

        assertVoyageHeaders(
                requestOf(http -> VoyageAiScoringModel.builder()
                        .httpClientBuilder(http)
                        .apiKey("pa-key")
                        .modelName("rerank-3")
                        .maxRetries(0)
                        .build()
                        .scoreAll(List.of(TextSegment.from("a")), "q")),
                "rerank-3");
    }

    @Test
    void should_keep_the_model_header_equal_to_the_body_model_when_custom_headers_are_set() {
        HttpRequest request = requestOf(http -> VoyageAiEmbeddingModel.builder()
                .httpClientBuilder(http)
                .apiKey("pa-key")
                .modelName("voyage-4")
                .customHeaders(Map.of("x-voyage-model", "other", "X-VOYAGE-MODEL", "other", "X-Custom", "1"))
                .maxRetries(0)
                .build()
                .embed(EmbeddingRequest.builder().input("hello").build()));

        assertThat(request.headers().get("X-Voyage-Model")).containsExactly("voyage-4");
        assertThat(request.headers().get("X-Custom")).containsExactly("1");
        assertThat(request.body()).contains("\"model\" : \"voyage-4\"");
    }
}
