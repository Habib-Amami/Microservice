package org.example.achat.infrastructure.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.reactivestreams.Publisher;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.NettyWriteResponseFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Adds a public {@code /api} server to the OpenAPI documents proxied by the
 * gateway, so the aggregated Swagger UI's "Try it out" calls the gateway
 * (which strips {@code /api}) instead of the service-local path.
 *
 * <p>Only the six named {@code /v3/api-docs/*} routes are touched. Direct
 * service Swagger UIs keep their own relative server URL.
 */
@Component
public class OpenApiServerRewriteFilter implements GlobalFilter, Ordered {

    private static final Set<String> DOC_PATHS = Set.of(
            "/v3/api-docs/product",
            "/v3/api-docs/inventory",
            "/v3/api-docs/supplier",
            "/v3/api-docs/user",
            "/v3/api-docs/procurement",
            "/v3/api-docs/payment");

    private final ObjectMapper objectMapper;

    public OpenApiServerRewriteFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!DOC_PATHS.contains(exchange.getRequest().getURI().getPath())) {
            return chain.filter(exchange);
        }

        ServerHttpResponseDecorator decorated = new ServerHttpResponseDecorator(exchange.getResponse()) {
            @Override
            public Mono<Void> writeWith(Publisher<? extends DataBuffer> body) {
                if (getStatusCode() == null || getStatusCode().value() != HttpStatus.OK.value()) {
                    return super.writeWith(body);
                }
                return DataBufferUtils.join(body)
                        .flatMap(buffer -> {
                            byte[] original = new byte[buffer.readableByteCount()];
                            buffer.read(original);
                            DataBufferUtils.release(buffer);
                            byte[] rewritten = withGatewayServer(original);
                            getHeaders().setContentLength(rewritten.length);
                            return super.writeWith(Mono.just(
                                    getDelegate().bufferFactory().wrap(rewritten)));
                        });
            }
        };

        return chain.filter(exchange.mutate().response(decorated).build());
    }

    private byte[] withGatewayServer(byte[] body) {
        try {
            JsonNode root = objectMapper.readTree(body);
            if (!(root instanceof ObjectNode document)) {
                return body;
            }
            ArrayNode servers = objectMapper.createArrayNode();
            servers.addObject().put("url", "/api");
            document.set("servers", servers);
            removeInternalPaths(document);
            return objectMapper.writeValueAsBytes(document);
        } catch (Exception ex) {
            // A malformed or compressed body is passed through untouched.
            return body;
        }
    }

    /**
     * The gateway rejects {@code /api/internal/**}, so internal service-to-
     * service endpoints are not part of the public surface. Hide them from the
     * aggregated UI to keep "Try it out" meaningful.
     */
    private void removeInternalPaths(ObjectNode document) {
        if (!(document.get("paths") instanceof ObjectNode paths)) {
            return;
        }
        List<String> internal = new ArrayList<>();
        paths.fieldNames().forEachRemaining(path -> {
            if (path.startsWith("/internal/")) {
                internal.add(path);
            }
        });
        internal.forEach(paths::remove);
    }

    @Override
    public int getOrder() {
        // Run outside NettyWriteResponseFilter so the decorated response is the
        // one that actually gets written.
        return NettyWriteResponseFilter.WRITE_RESPONSE_FILTER_ORDER - 1;
    }
}
