package com.example.bookstore.config;

import io.smallrye.config.ConfigMapping;

@ConfigMapping(prefix = "app.vnpay")
public interface VnpayProperties {
    String payUrl();
    String returnUrl();
    String tmnCode();
    String hashSecret();
    String version();
    String command();
    String orderType();
}
