package com.medaxis.publicbooking.messaging;

public interface MessageProvider {
    void sendAuthenticationCode(String mobile, String code);
}
