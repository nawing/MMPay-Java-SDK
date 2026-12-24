// File: MMPay-Java-SDK/src/main/java/com/mmpay/sdk/MMPaySDK.java

package com.mmpay.sdk;

import com.mmpay.sdk.model.PaymentRequest;
import com.mmpay.sdk.model.PayGetRequest;
import com.mmpay.sdk.model.PayCancelRequest;
import com.mmpay.sdk.model.SDKOptions;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.SerializableString;
import com.fasterxml.jackson.core.io.CharacterEscapes;
import com.fasterxml.jackson.core.io.SerializedString;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

// --- Main SDK Class ---
public class MMPaySDK {

    private final String appId;
    private final String publishableKey;
    private final String secretKey;
    private final String apiBaseUrl;
    private final boolean isSandbox;
    private final HttpClient httpClient;
    private final ObjectMapper mapper;

    // Event listeners
    private final Map<String, List<Consumer<Object>>> listeners = new HashMap<>();

    public MMPaySDK(SDKOptions options) {
        this.appId = options.appId;
        this.publishableKey = options.publishableKey;
        this.secretKey = options.secretKey;
        this.apiBaseUrl = options.apiBaseUrl.replaceAll("/$", ""); // Remove trailing slash
        this.isSandbox = this.publishableKey.contains("_test_") || this.secretKey.contains("_test_");
        
        this.httpClient = HttpClient.newHttpClient();
        
        // Configure Jackson to match JS JSON.stringify, the form the server signs: compact,
        // no nulls, and 5000.0 written as 5000 (any other form fails with KA0003)
        this.mapper = new ObjectMapper();
        this.mapper.setSerializationInclusion(JsonInclude.Include.NON_NULL);
        JsonSerializer<Double> jsNumber = new JsonSerializer<Double>() {
            @Override
            public void serialize(Double value, JsonGenerator gen, SerializerProvider provider) throws IOException {
                gen.writeNumber(BigDecimal.valueOf(value).stripTrailingZeros().toPlainString());
            }
        };
        this.mapper.registerModule(new SimpleModule()
                .addSerializer(Double.class, jsNumber)
                .addSerializer(Double.TYPE, jsNumber));
        this.mapper.getFactory().setCharacterEscapes(new JsEscapes());
    }

    // Jackson writes control characters in upper case hex, JavaScript in lower case
    private static class JsEscapes extends CharacterEscapes {
        private static final long serialVersionUID = 1L;

        @Override
        public int[] getEscapeCodesForAscii() {
            int[] escapes = CharacterEscapes.standardAsciiEscapesForJSON();
            for (int c = 0; c < 0x20; c++) {
                if (escapes[c] == ESCAPE_STANDARD) escapes[c] = ESCAPE_CUSTOM;
            }
            return escapes;
        }

        @Override
        public SerializableString getEscapeSequence(int c) {
            return c < 0x20 ? new SerializedString(String.format("\\u%04x", c)) : null;
        }
    }

    // --- Core Helpers ---

    private String getNonce() {
        return String.valueOf(Instant.now().toEpochMilli());
    }
    
    private String generateSignature(String bodyString, String nonce) throws Exception {
        String stringToSign = nonce + "." + bodyString;
        Mac sha256_HMAC = Mac.getInstance("HmacSHA256");
        SecretKeySpec secret_key = new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        sha256_HMAC.init(secret_key);
        byte[] bytes = sha256_HMAC.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8));
        
        StringBuilder hexString = new StringBuilder();
        for (byte b : bytes) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) hexString.append('0');
            hexString.append(hex);
        }
        return hexString.toString();
    }

    private Map<String, Object> sendRequest(String endpoint, Object payload, String nonce, String btoken) throws Exception {
        String bodyString = mapper.writeValueAsString(payload); // Jackson produces compact JSON by default
        String signature = generateSignature(bodyString, nonce);

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(apiBaseUrl + endpoint))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + publishableKey)
                .header("X-Mmpay-Nonce", nonce)
                .header("X-Mmpay-Signature", signature)
                .POST(HttpRequest.BodyPublishers.ofString(bodyString));

        if (btoken != null) {
            builder.header("X-Mmpay-Btoken", btoken);
        }

        HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() >= 400) {
            throw new RuntimeException("API Error: " + response.statusCode() + " " + response.body());
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> responseMap = mapper.readValue(response.body(), Map.class);
        return responseMap;
    }

    // --- Event Emitter ---

    public MMPaySDK on(String event, Consumer<Object> callback) {
        listeners.computeIfAbsent(event, k -> new ArrayList<>()).add(callback);
        return this;
    }

    private void emit(String event, Object data) {
        List<Consumer<Object>> eventListeners = listeners.get(event);
        if (eventListeners != null) {
            for (Consumer<Object> listener : eventListeners) {
                listener.accept(data);
            }
        }
    }

    @SuppressWarnings("unchecked")
    public MMPaySDK onTxCreate(Consumer<Map<String, Object>> cb) { return on("tx:create", obj -> cb.accept((Map<String, Object>) obj)); }
    @SuppressWarnings("unchecked")
    public MMPaySDK onTxSuccess(Consumer<Map<String, Object>> cb) { return on("tx:success", obj -> cb.accept((Map<String, Object>) obj)); }
    @SuppressWarnings("unchecked")
    public MMPaySDK onTxFail(Consumer<Map<String, Object>> cb) { return on("tx:failed", obj -> cb.accept((Map<String, Object>) obj)); }
    @SuppressWarnings("unchecked")
    public MMPaySDK onTxRefund(Consumer<Map<String, Object>> cb) { return on("tx:refunded", obj -> cb.accept((Map<String, Object>) obj)); }
    @SuppressWarnings("unchecked")
    public MMPaySDK onTxCancel(Consumer<Map<String, Object>> cb) { return on("tx:cancel", obj -> cb.accept((Map<String, Object>) obj)); }
    @SuppressWarnings("unchecked")
    public MMPaySDK onTxExpire(Consumer<Map<String, Object>> cb) { return on("tx:expire", obj -> cb.accept((Map<String, Object>) obj)); }
    @SuppressWarnings("unchecked")
    public MMPaySDK onHeartbeat(Consumer<Map<String, Object>> cb) { return on("tx:heartbeat", obj -> cb.accept((Map<String, Object>) obj)); }
    public MMPaySDK onError(Consumer<Exception> cb) { return on("error", obj -> cb.accept((Exception) obj)); }

    // --- Methods ---

    public Map<String, Object> handShake(String orderId, String nonce) throws Exception {
        String segment = this.isSandbox ? "sandbox-handshake" : "handshake";
        return sendRequest("/payments/" + segment, orderPayload(orderId, nonce), nonce, null);
    }

    // The token stays local to this call, so parallel payments never swap tokens.
    private Map<String, Object> sendWithToken(String action, String orderId, String nonce, Map<String, Object> payload) throws Exception {
        String btoken = (String) handShake(orderId, nonce).get("token");
        return sendRequest("/payments/" + (this.isSandbox ? "sandbox-" : "") + action, payload, nonce, btoken);
    }

    private Map<String, Object> orderPayload(String orderId, String nonce) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", orderId);
        payload.put("nonce", nonce);
        return payload;
    }

    // The currency is always MMK. The server rejects fields it does not know, so it is not sent.
    private Map<String, Object> payPayload(PaymentRequest params, String nonce) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("appId", this.appId);
        payload.put("nonce", nonce);
        payload.put("amount", params.amount);
        payload.put("orderId", params.orderId);
        if (params.callbackUrl != null) payload.put("callbackUrl", params.callbackUrl);
        if (params.customMessage != null) payload.put("customMessage", params.customMessage);
        if (params.items != null) payload.put("items", params.items);
        return payload;
    }

    public Map<String, Object> pay(PaymentRequest params) throws Exception {
        String nonce = getNonce();
        return sendWithToken("create", params.orderId, nonce, payPayload(params, nonce));
    }

    public Map<String, Object> get(PayGetRequest params) throws Exception {
        String nonce = getNonce();
        return sendWithToken("get", params.orderId, nonce, orderPayload(params.orderId, nonce));
    }

    public Map<String, Object> cancel(PayCancelRequest params) throws Exception {
        String nonce = getNonce();
        return sendWithToken("cancel", params.orderId, nonce, orderPayload(params.orderId, nonce));
    }

    // --- Verification & Listening ---

    public boolean verifyCb(String payload, String nonce, String expectedSignature) {
        try {
            if (payload == null || nonce == null || expectedSignature == null) return false;
            String generatedSignature = generateSignature(payload, nonce);
            return safeEquals(generatedSignature, expectedSignature);
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Answers the GET request MMPay sends to your callback URL when you press "Verify and save"
     * in the developer console. Returns the challenge to send back as plain text with status 200,
     * or null when the request is not a valid verification: answer 403 then.
     */
    public String verifyWebhook(Map<String, String> query, String verifyToken) {
        if (verifyToken == null || verifyToken.isEmpty()) {
            throw new IllegalArgumentException("Webhook verification failed: Missing verify token.");
        }
        String token = query.get("mmpay_verify_token");
        String challenge = query.get("mmpay_challenge");
        if (!"subscribe".equals(query.get("mmpay_mode")) || token == null || challenge == null || challenge.isEmpty()) {
            return null;
        }
        return safeEquals(token, verifyToken) ? challenge : null;
    }

    private static boolean safeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    public MMPaySDK listen(String payload, String nonce, String expectedSignature) {
        try {
            if (!verifyCb(payload, nonce, expectedSignature)) {
                throw new RuntimeException("Signature verification failed");
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> tx = mapper.readValue(payload, Map.class);
            String status = (String) tx.get("status");
            String condition = (String) tx.get("condition");

            if ("PENDING".equals(status)) {
                emit("tx:create", tx);
            } else if ("SUCCESS".equals(status)) {
                if ("TOUCHED".equals(condition)) {
                    emit("tx:heartbeat", tx);
                } else {
                    emit("tx:success", tx);
                }
            } else if ("FAILED".equals(status)) {
                emit("tx:failed", tx);
            } else if ("REFUNDED".equals(status)) {
                emit("tx:refunded", tx);
            } else if ("CANCELLED".equals(status)) {
                emit("tx:cancel", tx);
            } else if ("EXPIRED".equals(status)) {
                emit("tx:expire", tx);
            } else {
                emit("tx:unknown", tx);
            }
        } catch (Exception e) {
            emit("error", e);
        }

        return this;
    }
}