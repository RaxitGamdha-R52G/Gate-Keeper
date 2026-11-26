package tech.raxit.gatekeeper.gateway.client;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import tech.raxit.gatekeeper.gateway.exception.GatewayPolicyException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;

@Component
@RequiredArgsConstructor
public class TargetApiClient {

    private final HttpClient targetHttpClient;

    public ResponseEntity<byte[]> forward(
            URI targetUri,
            String method,
            HttpHeaders headers,
            byte[] body,
            Integer timeoutMs
    ) {
        int timeout = timeoutMs == null
                ? 5000
                : timeoutMs;

        HttpRequest.BodyPublisher bodyPublisher =
                body.length == 0
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofByteArray(body);

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(targetUri)
                .timeout(Duration.ofMillis(timeout))
                .method(method, bodyPublisher);

        headers.forEach((name, values) ->
                values.forEach(value ->
                        builder.header(name, value)
                )
        );

        try {
            HttpResponse<byte[]> response =
                    targetHttpClient.send(
                            builder.build(),
                            HttpResponse.BodyHandlers.ofByteArray()
                    );

            HttpHeaders responseHeaders = new HttpHeaders();

            response.headers().map().forEach((name, values) ->
                    values.forEach(value ->
                            responseHeaders.add(name, value)
                    )
            );

            return ResponseEntity
                    .status(response.statusCode())
                    .headers(responseHeaders)
                    .body(response.body());

        } catch (HttpTimeoutException exception) {

            throw new GatewayPolicyException(
                    HttpStatus.GATEWAY_TIMEOUT,
                    "Target service timed out",
                    "TARGET_TIMEOUT"
            );

        } catch (IOException exception) {

            throw new GatewayPolicyException(
                    HttpStatus.BAD_GATEWAY,
                    "Unable to communicate with target service",
                    "TARGET_ERROR"
            );

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            throw new GatewayPolicyException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Gateway request was interrupted",
                    "REQUEST_INTERRUPTED"
            );
        }
    }
}