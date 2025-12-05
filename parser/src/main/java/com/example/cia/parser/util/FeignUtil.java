package com.example.cia.parser.util;

public final class FeignUtil {
    private FeignUtil() {}

    public static final String[] FEIGN_QUALIFIED = new String[] {
            "org.springframework.cloud.openfeign.FeignClient",
            "com.abchina.air.accm.annotation.ApiClient"
    };

    public static final String[] FEIGN_SIMPLE = new String[] { "FeignClient", "ApiClient" };
}
