package com.mmpay.sdk;

import com.mmpay.sdk.model.Item;
import com.mmpay.sdk.model.PayCancelRequest;
import com.mmpay.sdk.model.PayGetRequest;
import com.mmpay.sdk.model.PaymentRequest;
import com.mmpay.sdk.model.SDKOptions;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MMPaySDKTest {

    private final MMPaySDK sdk = new MMPaySDK(new SDKOptions("app", "pub", "secret123", "http://api.com"));

    // Node: createHmac('sha256', 'secret123').update('123456789.{"status":"SUCCESS","amount":1000}').digest('hex')
    private static final String PAYLOAD = "{\"status\":\"SUCCESS\",\"amount\":1000}";
    private static final String SIGNATURE = "a69c7d08cb63351697e0918b6a5acdbd22c907b40a9ad7c98d6c8f279a1d1211";

    @Test
    void testSignatureVerification() {
        assertTrue(sdk.verifyCb(PAYLOAD, "123456789", SIGNATURE), "Signature should match");
        assertFalse(sdk.verifyCb("{\"status\":\"FAIL\"}", "123456789", SIGNATURE), "Signature should fail on modified payload");
    }

    @Test
    void listenEmitsOnlyVerifiedEvents() {
        List<String> events = new ArrayList<>();
        sdk.onTxSuccess(tx -> events.add("success")).onError(error -> events.add(error.getMessage()));
        sdk.listen(PAYLOAD, "123456789", SIGNATURE).listen(PAYLOAD, "123456789", "wrong");
        assertEquals(Arrays.asList("success", "Signature verification failed"), events);
    }

    @Test
    void requestBodiesMatchJsonStringify() throws Exception {
        List<String> requests = new ArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            requests.add(exchange.getRequestURI() + " " + exchange.getRequestHeaders().getFirst("X-Mmpay-Btoken") + " "
                    + body.replaceAll("\"nonce\":\"\\d+\"", "\"nonce\":\"N\""));
            byte[] answer = "{\"token\":\"T\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        server.start();
        try {
            MMPaySDK local = new MMPaySDK(new SDKOptions("MM1", "pk_test_1", "sk_test_1", "http://127.0.0.1:" + server.getAddress().getPort()));
            PaymentRequest request = new PaymentRequest();
            request.orderId = "A";
            request.amount = 5000;
            request.currency = "MMK";
            request.customMessage = "မြန်မာ & <b> /\u001f\n";
            request.items = Arrays.asList(new Item("Hat", 12345678.5, 1));
            local.pay(request);
            local.get(new PayGetRequest("A"));
            local.cancel(new PayCancelRequest("A"));
        } finally {
            server.stop(0);
        }
        String order = "{\"orderId\":\"A\",\"nonce\":\"N\"}";
        assertEquals(Arrays.asList(
                "/payments/sandbox-handshake null " + order,
                "/payments/sandbox-create T {\"appId\":\"MM1\",\"nonce\":\"N\",\"amount\":5000,\"orderId\":\"A\",\"customMessage\":\"မြန်မာ & <b> /\\u001f\\n\","
                        + "\"items\":[{\"name\":\"Hat\",\"amount\":12345678.5,\"quantity\":1}]}",
                "/payments/sandbox-handshake null " + order,
                "/payments/sandbox-get T " + order,
                "/payments/sandbox-handshake null " + order,
                "/payments/sandbox-cancel T " + order), requests);
    }

    @Test
    void verifyWebhookReturnsTheChallengeOnlyForTheRightToken() {
        assertEquals("abc123", sdk.verifyWebhook(query("subscribe", "my-verify-token", "abc123"), "my-verify-token"));
        assertNull(sdk.verifyWebhook(new HashMap<>(), "my-verify-token"));
        assertNull(sdk.verifyWebhook(query("other", "my-verify-token", "abc123"), "my-verify-token"));
        assertNull(sdk.verifyWebhook(query("subscribe", "wrong", "abc123"), "my-verify-token"));
        assertNull(sdk.verifyWebhook(query("subscribe", "my-verify-token", ""), "my-verify-token"));
        assertThrows(IllegalArgumentException.class, () -> sdk.verifyWebhook(query("subscribe", "", "x"), ""));
    }

    private static Map<String, String> query(String mode, String token, String challenge) {
        Map<String, String> query = new HashMap<>();
        query.put("mmpay_mode", mode);
        query.put("mmpay_verify_token", token);
        query.put("mmpay_challenge", challenge);
        return query;
    }
}
