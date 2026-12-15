package com.medaxis.publicbooking.messaging;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class WhatsAppCloudMessageProvider implements MessageProvider {
    private final RestClient client = RestClient.create();
    @Value("${medaxis.messaging.whatsapp.enabled:false}") private boolean enabled;
    @Value("${medaxis.messaging.whatsapp.base-url:https://graph.facebook.com}") private String baseUrl;
    @Value("${medaxis.messaging.whatsapp.api-version:v23.0}") private String apiVersion;
    @Value("${medaxis.messaging.whatsapp.phone-number-id:}") private String phoneNumberId;
    @Value("${medaxis.messaging.whatsapp.access-token:}") private String accessToken;
    @Value("${medaxis.messaging.whatsapp.template-name:medaxis_otp}") private String templateName;
    @Value("${medaxis.messaging.whatsapp.language:en_US}") private String language;

    @Override
    public void sendAuthenticationCode(String mobile, String code) {
        if (!enabled || phoneNumberId.isBlank() || accessToken.isBlank())
            throw new IllegalStateException("WhatsApp OTP delivery is not configured.");
        Map<String,Object> body = Map.of(
            "messaging_product", "whatsapp",
            "recipient_type", "individual",
            "to", mobile,
            "type", "template",
            "template", Map.of(
                "name", templateName,
                "language", Map.of("code", language),
                "components", List.of(
                    Map.of("type", "body", "parameters", List.of(
                        Map.of("type", "text", "text", code)
                    )),
                    Map.of("type", "button", "sub_type", "url", "index", "0",
                        "parameters", List.of(Map.of("type", "text", "text", code)))
                )
            )
        );
        client.post().uri(baseUrl + "/" + apiVersion + "/" + phoneNumberId + "/messages")
            .contentType(MediaType.APPLICATION_JSON)
            .headers(h -> h.setBearerAuth(accessToken))
            .body(body).retrieve().toBodilessEntity();
    }
}
