# MMPay Java SDK

A Java client library for integrating with the MMPay Payment Gateway. This SDK provides utilities for payment creation, transaction retrieval, handshake authentication, and callback verification.

## Features

- Sandbox & Production Support: Dedicated methods for both environments.
- Payment Creation & Retrieval: Endpoints to create payments and fetch transaction statuses.
- HMAC SHA256 Signing: Automatic signature generation for request integrity.
- Callback Verification: Utility to verify incoming webhooks from MMPay.
- Object Models: Strongly typed request/response classes.

## ⬇️ 1. Installation

Add the dependency to your pom.xml (Maven):

```xml 
<dependency>     
    <groupId>com.mmpay</groupId>     
    <artifactId>mmpay-java-sdk</artifactId>
    <version>1.1.0</version> 
</dependency> 
```

To build it from source instead (Java 11 or higher), run `mvn install` in a clone of this repository.

----

## ⚙️ 2. Configuration

To use the SDK, you need your App ID, Publishable Key, and Secret Key provided by the MMPay dashboard.

| Parameter | Type | Required | Description |
| :--- | :--- | :--- | :--- |
| `appId` | String | **Yes** | Your unique Application ID. |
| `publishableKey` | String | **Yes** | Public key for authentication. |
| `secretKey` | String | **Yes** | Private key used for signing requests (HMAC). |
| `apiBaseUrl` | String | **Yes** | The base URL for the MMPay API. |

**Implementation**

```java 
import com.mmpay.sdk.MMPaySDK; 
import com.mmpay.sdk.model.SDKOptions;  
SDKOptions options = new SDKOptions(
    "YOUR_APP_ID",
    "YOUR_PUBLISHABLE_KEY", 
    "YOUR_SECRET_KEY",
    "https://ezapi.myanmyanpay.com" 
);  
MMPaySDK mmpayX = new MMPaySDK(options); 
```

----

## 💳 3. Make Payment

**Method Signature**

```java
pay(PaymentRequest payRequest)
```

**Implementation**

```java 
import com.mmpay.sdk.model.PaymentRequest; 
import com.mmpay.sdk.model.Item; 
import java.util.Arrays; 
import java.util.Map;

try {
    PaymentRequest payRequest = new PaymentRequest();
    payRequest.orderId = "ORD-SANDBOX-001";
    payRequest.amount = 5000.0;
    payRequest.callbackUrl = "https://your-site.com/webhook/mmpay";
    payRequest.customMessage = "Your Custom Message";

    Item item = new Item("Premium Subscription", 5000.0, 1);
    payRequest.items = Arrays.asList(item);

    Map<String, Object> response = mmpayX.pay(payRequest);
    System.out.println(response);  

} catch (Exception e) {     
    e.printStackTrace(); 
} 
```

**Request Body** (`payload` structure)

| Parameter | Type | Required | Description |
| :--- | :--- | :--- | :--- |
| `orderId` | String | **Yes** | Unique identifier for the order (e.g., "ORD-001"). |
| `amount` | double | **Yes** | Total transaction amount. |
| `items` | List<Item> | No | A list of items included in the order. |
| `callbackUrl` | String | No | URL where the webhook callback will be sent. |
| `customMessage` | String | No | Custom message to be attached to the transaction. |

**Item Object**

| Parameter | Type | Required | Description |
| :--- | :--- | :--- | :--- |
| `name` | String | **Yes** | Name of the product/service. |
| `amount` | double | **Yes** | Price per unit. |
| `quantity` | int | **Yes** | Quantity of the item. |

**Response Body** Code (`201`)

```json
{
  "orderId": "_trx_0012345",
  "status": "PENDING",
  "vendorQrRefId": "39233043003345",
  "transactionRefId": "39233043003345", // This is deprecated - transactionRefId will show only after payment is confirmed
  "amount": 2800,
  "currency": "MMK",
  "qr": "EMVco MMQR String => You_have_to_embed_as_qr_image_yourself"
}
```

----

## 🚀 4. Retrieve a Payment Information

**Method Signature**

```java
get(PayGetRequest getRequest)
```

**Implementation**

```java 
import com.mmpay.sdk.model.PayGetRequest; 
import java.util.Map;

try {
    PayGetRequest getRequest = new PayGetRequest("ORD-SANDBOX-001");

    Map<String, Object> response = mmpayX.get(getRequest);
    System.out.println("Status: " + response.get("status"));

} catch (Exception e) {
    e.printStackTrace(); 
} 
```

**Request Body** (`payload` structure)

| Field | Type | Required | Description | Example |
| :--- | :--- | :--- | :--- | :--- |
| **`orderId`**         | `string` | **Yes**    | Your generated order ID for the order or system initiating the payment. | `"ORD-3983833"` |

**Response Body** Code (`200`)

```json
{
  "orderId": "ORD-111111111",
  "appId": "MMP3883483",
  "amount": 1000,
  "vendor": "KBZPay",
  "method": "QR",
  "customMessage": "",
  "callbackUrl": "",
  "callbackUrlAt": "JSDateObject",
  "callbackUrlStatus": "SUCCESS",
  "status": "SUCCESS", //  'PENDING' | 'SUCCESS' | 'FAILED' | 'REFUNDED' | 'CANCELLED' | 'EXPIRED';
  "disbursementId": "289348734939",
  "disStatus": "SUCCESS",
  "condition": "TOUCHED", // TOUCHED | 'PRISTINE' | 'DIRTY' | 'EXPIRED'
  "createdAt": "JSDateObject",
  "transactionRefId": "939583046594",
  "vendorQrRefId": "48309449034",
  "qr": "EMVCo QR String::MMQR Standard",
}
```

----

## 🚀 5. Cancel a Payment

**Method Signature**

```java
cancel(PayCancelRequest cancelRequest)
```

**Implementation**

```java 
import com.mmpay.sdk.model.PayCancelRequest; 
import java.util.Map;

try {
    PayCancelRequest cancelRequest = new PayCancelRequest("ORD-SANDBOX-001");

    Map<String, Object> response = mmpayX.cancel(cancelRequest);
    System.out.println("Status: " + response.get("status"));

} catch (Exception e) {
    e.printStackTrace(); 
} 
```

**Request Body** (`payload` structure)

| Field | Type | Required | Description | Example |
| :--- | :--- | :--- | :--- | :--- |
| **`orderId`**         | `string` | **Yes**    | Your generated order ID for the order or system initiating the payment. | `"ORD-3983833"` |

**Response Body** Code (`200`)

```json
{
  "amount": 1000,
  "orderId": "ORD-111111111",
  "status": "CANCELLED",
  "vendorQrRefId": "289348734939",
}
```

----

## 🔐 6. Handling Webhooks
To secure your webhook endpoint that receives callbacks from the MMPay server, use this event listener to handle the events.
The **listen** performs the mandatory Signature and Nonce verification and emits events

**Incoming Headers**

| Field Name | Type | Required | Description |
| :--- | :--- | :--- | :--- |
| **Content-Type** | `string` | Yes | 'application/json' |
| **X-Mmpay-Signature** | `string` | Yes | '34834890vfgh9hnf94irfg_48932i4rt90349849' |
| **X-Mmpay-Nonce** | `string` | Yes | '94843943949349' |

**Incoming Body**

| Field Name    | Type | Required | Description |
| :--- | :--- | :--- | :--- |
| **orderId**           | `string` | Yes | Unique identifier for the specific order. |
| **amount**            | `number` | Yes | The transaction amount. |
| **currency**          | `string` | Yes | The 3-letter currency code (e.g., MMK, USD). |
| **vendor**            | `string` | Yes | Identifier for the vendor initiating the request. |
| **method**            | `'QR', 'PIN', 'PWA', 'CARD'`  | Yes | Identifier for the method. |
| **status**            | `'PENDING','SUCCESS','FAILED','REFUNDED', 'EXPIRED', 'CANCELLED'` | Yes | Current status of the transaction. |
| **condition**         | `'PRESTINE', 'TOUCHED', 'EXPIRED', 'DIRTY'`  | Yes | Used QR Code scan again or not |
| **transactionRefId**  | `string` | Yes | The reference ID generated by the payment provider after success payment |
| **vendorQrRefId**     | `string` | Yes | The MMQR reference ID generated by the payment provider. |
| **callbackUrl**       | `string` | No | Optional URL to receive webhooks or updates. |
| **customMessage**     | `string` | No | User provided custom message |


**Implementation With Spring Boot**

```properties
# application.properties
mmpay.app-id=${MMPAY_APP_ID}
mmpay.publishable-key=${MMPAY_PUBLISHABLE_KEY}
mmpay.secret-key=${MMPAY_SECRET_KEY}
mmpay.api-base-url=${MMPAY_API_URL}
mmpay.verify-token=${MMPAY_VERIFY_TOKEN}
```

```java
package com.yourcompany.app.config;

import com.mmpay.sdk.MMPaySDK;
import com.mmpay.sdk.model.SDKOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MMPayConfig {

    private static final Logger log = LoggerFactory.getLogger(MMPayConfig.class);

    @Bean
    public MMPaySDK mmPaySDK(
            @Value("${mmpay.app-id}") String appId,
            @Value("${mmpay.publishable-key}") String publishableKey,
            @Value("${mmpay.secret-key}") String secretKey,
            @Value("${mmpay.api-base-url}") String apiBaseUrl) {

        // Attach listeners once, during application startup
        return new MMPaySDK(new SDKOptions(appId, publishableKey, secretKey, apiBaseUrl))
                .onTxCreate(tx -> log.info("Created: {}", tx.get("orderId")))
                .onTxSuccess(tx -> {
                    // Update your database order status here
                    log.info("Success: {}", tx.get("orderId"));
                })
                .onTxFail(tx -> log.info("Failed: {}", tx.get("orderId")))
                .onTxRefund(tx -> log.info("Refunded: {}", tx.get("orderId")))
                .onTxCancel(tx -> log.info("Cancelled: {}", tx.get("orderId")))
                .onTxExpire(tx -> log.info("Expired: {}", tx.get("orderId")))
                .onHeartbeat(tx -> log.info("Already sent event coming in again: {}", tx.get("orderId")))
                .onError(error -> log.error("MMPay webhook", error));
    }
}
```

```java
package com.yourcompany.app.controller;

import com.mmpay.sdk.MMPaySDK;
import com.mmpay.sdk.model.PaymentRequest;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class PaymentController {

    private final MMPaySDK mmPaySDK;

    public PaymentController(MMPaySDK mmPaySDK) {
        this.mmPaySDK = mmPaySDK;
    }

    @PostMapping("/orders/{order}/pay")
    public Map<String, Object> pay(@PathVariable("order") String order) throws Exception {
        PaymentRequest request = new PaymentRequest();
        request.orderId = order;
        request.amount = 5000; // Read the amount from your database, never from the browser

        return Map.of("qr", mmPaySDK.pay(request).get("qr"));
    }
}
```

```java
package com.yourcompany.app.controller;

import com.mmpay.sdk.MMPaySDK;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/webhooks/mmpay")
public class MMPayWebhookController {

    private final MMPaySDK mmPaySDK;
    private final String verifyToken;

    public MMPayWebhookController(MMPaySDK mmPaySDK, @Value("${mmpay.verify-token}") String verifyToken) {
        this.mmPaySDK = mmPaySDK;
        this.verifyToken = verifyToken;
    }

    // Receives payment events. A wrong signature goes to the onError listener.
    @PostMapping
    public Map<String, Boolean> handle(
            @RequestHeader("X-Mmpay-Nonce") String nonce,
            @RequestHeader("X-Mmpay-Signature") String signature,
            @RequestBody String payload) {
        mmPaySDK.listen(payload, nonce, signature);
        return Map.of("received", true);
    }

    // Answers the console's "Verify and save" check, see section 7
    @GetMapping(produces = "text/plain")
    public ResponseEntity<String> verify(@RequestParam Map<String, String> query) {
        String challenge = mmPaySDK.verifyWebhook(query, verifyToken);
        if (challenge == null) {
            return ResponseEntity.status(403).body("Forbidden");
        }
        return ResponseEntity.ok(challenge);
    }
}
```

---

## ✅ 7. Verifying Your Webhook (Going Live)

Needs version 1.1.0 or later.

Your production keys go live once your production callback URL is verified in the developer console.

1. Choose a verify token (8 to 128 characters) and set it on your server, for example as `MMPAY_VERIFY_TOKEN`.
2. Add a `GET` handler on the same path as your `POST` webhook, and deploy it.
3. In the console, open your application, go to **Go live**, enter the callback URL and the same token, and press **Verify and save**.

MMPay then sends a `GET` request to your callback URL with these query parameters:

| Parameter | Description |
| :--- | :--- |
| **`mmpay_mode`** | Always `subscribe` |
| **`mmpay_verify_token`** | The verify token you entered in the console |
| **`mmpay_challenge`** | A random string that you must send back |

Answer with status `200` and the challenge as plain text within 10 seconds. The URL must be public and use `https`. Redirects are not followed.

**Method Signature**

```java
verifyWebhook(Map<String, String> query, String verifyToken)
```

It returns the challenge when the request is valid, and `null` when it is not. It throws `IllegalArgumentException` if `verifyToken` is empty.

**Implementation With Spring Boot**

```java
@GetMapping(produces = "text/plain")
public ResponseEntity<String> verify(@RequestParam Map<String, String> query) {
    String challenge = mmPaySDK.verifyWebhook(query, verifyToken);
    if (challenge == null) {
        return ResponseEntity.status(403).body("Forbidden");
    }
    return ResponseEntity.ok(challenge);
}
```

---

## 💡 8. Error Codes

**HMac Layer (SERVER Side)**

| Code | Description |
| :--- | :--- |
| `KA0001` | Bearer Token Not Included |
| `KA0002` | API Key Not 'LIVE' |
| `KA0003` | Signature mismatch |
| `KA0004` | Internal Server Error |
| `KA0005` | IP Not whitelisted |
| `429` | Rate limit hit (1000 req/min) |

**JWT Layer (SERVER Side)**

| Code | Description |
| :--- | :--- |
| `BA001` | `Btoken` nonce token missing |
| `BA002` | `Btoken` nonce mismatch |


**Response Codes**

| Code | Status | Description |
| :--- | :--- | :--- |
| **`201`** | Created | Transaction initiated successfully. Response contains QR code URL/details. |
| **`401`** | Unauthorized | Invalid or missing Publishable Key. |
| **`400`** | Bad Request | Missing required body fields (validated by schema, if implemented). |
| **`503`** | Service Unavailable | Upstream payment API failed or is unreachable. |
| **`500`** | Internal Server Error | General server error during payment initiation. |


---

## 📄 License

[MIT](LICENSE)