package com.example.ratelimiter.filter;

import com.example.ratelimiter.service.RateLimitingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

@Component
public class TokenBucketRateLimiterFilter extends AbstractGatewayFilterFactory<TokenBucketRateLimiterFilter.Config>{

    private final RateLimitingService service;

    public TokenBucketRateLimiterFilter(RateLimitingService service) {
        super(Config.class);
        this.service = service;
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            ServerHttpRequest request = exchange.getRequest();
            ServerHttpResponse response = exchange.getResponse();
            String clientId = getClientId(request);
            if(!service.isAllowed(clientId)) {
                response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
                addRateLimitHeaders(response, clientId);

                String errorBody = String.format(
                        "{\"error\":\"Rate limited exceeded\",\"clientId\":\"%s\"}",
                        clientId
                );

                return response.writeWith(
                        Mono.just(response.bufferFactory().wrap(errorBody.getBytes(StandardCharsets.UTF_8)))
                );
            }
            return chain.filter(exchange).then(Mono.fromRunnable(() ->
                addRateLimitHeaders(response, clientId)
            ));
        };


    }


    private void addRateLimitHeaders(ServerHttpResponse response, String clientId){
        response.getHeaders().add("X-RateLimit-Limit",
                String.valueOf(service.getCapacity(clientId)));
        response.getHeaders().add("X-RateLimit-Remaining",
                String.valueOf(service.getAvailableTokens(clientId)));
    }

    private String getClientId(ServerHttpRequest request){
        String xForwardFor = request.getHeaders().getFirst("X-Forwarded-For");
        if(xForwardFor != null && !xForwardFor.isEmpty()){
            return xForwardFor.split(",")[0].trim();
        }

        //Fallback to direct connection IP
        var remoteAddress=  request.getRemoteAddress();
        if(remoteAddress != null && remoteAddress.getHostName() != null){
            return remoteAddress.getAddress().getHostAddress();
        }

        //Default fallback
        return "unknown";
    }

    public static class Config {

    }

    @Override
    public TokenBucketRateLimiterFilter.Config newConfig() {
        return new Config();
    }
}
