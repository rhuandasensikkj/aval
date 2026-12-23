package com.eloeeducacao;

import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class Sig {
    private static final SecureRandom R = new SecureRandom();
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private Sig() {}

    private static String hex(byte[] b) {
        char[] c = new char[b.length * 2];
        for (int i = 0; i < b.length; i++) {
            c[i * 2] = HEX[(b[i] >> 4) & 0xF];
            c[i * 2 + 1] = HEX[b[i] & 0xF];
        }
        return new String(c);
    }

    public static String hmac(String s) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(Cfg.TOKEN.getBytes("UTF-8"), "HmacSHA256"));
            return hex(m.doFinal(s.getBytes("UTF-8")));
        } catch (Exception e) {
            return "";
        }
    }

    public static String campo(String json, String k) {
        java.util.regex.Matcher m = java.util.regex.Pattern
            .compile("\"" + k + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json);
        return m.find() ? m.group(1) : "";
    }

    public static String assina(String json) {
        if (json == null || json.length() < 3 || json.charAt(0) != '{') return json;
        try {
            String n = Long.toString(R.nextLong() & Long.MAX_VALUE, 36);
            String h = hmac(campo(json, "t") + "|" + n).substring(0, 16);
            if (h.length() < 16) return json;
            return "{\"n\":\"" + n + "\",\"h\":\"" + h + "\"," + json.substring(1);
        } catch (Exception e) {
            return json;
        }
    }
}