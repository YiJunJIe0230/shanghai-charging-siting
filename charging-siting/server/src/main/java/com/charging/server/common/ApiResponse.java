package com.charging.server.common;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一响应格式：{code, msg, data}。
 */
public class ApiResponse {

    public static Map<String, Object> ok(Object data) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", 0);
        m.put("msg", "ok");
        m.put("data", data);
        return m;
    }

    public static Map<String, Object> fail(int code, String msg) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("msg", msg);
        m.put("data", null);
        return m;
    }
}
