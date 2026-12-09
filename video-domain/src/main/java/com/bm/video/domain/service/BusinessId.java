package com.bm.video.domain.service;

import java.util.regex.Pattern;

/** 对外的 assetId / jobId 业务标识：同时用于对象键与 Pekko entityId，必须是安全、可复用的字符串。 */
public final class BusinessId {

    private static final Pattern SAFE = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_.-]{0,127}$");

    private BusinessId() {}

    public static String requireValid(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " 不能为空");
        }
        String id = value.trim();
        if (".".equals(id) || "..".equals(id) || !SAFE.matcher(id).matches()) {
            throw new IllegalArgumentException(
                    fieldName + " 只能包含字母、数字、_ . -，长度 1~128，且以字母或数字开头");
        }
        return id;
    }
}
