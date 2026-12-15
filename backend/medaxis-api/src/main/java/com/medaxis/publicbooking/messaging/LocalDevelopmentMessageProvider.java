package com.medaxis.publicbooking.messaging;

import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Local-only OTP transport. The code is returned to the local test UI by the
 * service and is never sent to an external messaging provider.
 */
@Component
@Primary
@Profile("local")
public class LocalDevelopmentMessageProvider implements MessageProvider {
    @Override
    public void sendAuthenticationCode(String mobile, String code) {
        // Intentionally do not log OTPs or send them outside the local environment.
    }
}