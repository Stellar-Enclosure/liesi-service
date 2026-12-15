package top.egon.cola.tianshi.liesi.common;

import java.util.Locale;

public enum LiesiLocale {
    ZH_CN("zh-CN"),
    EN_US("en-US");

    private final String tag;

    LiesiLocale(String tag) {
        this.tag = tag;
    }

    public String tag() {
        return tag;
    }

    public boolean isEnglish() {
        return this == EN_US;
    }

    public String pick(String zh, String en) {
        if (this == EN_US) {
            return (en != null && !en.isBlank()) ? en : (zh == null ? "" : zh);
        }
        return (zh != null && !zh.isBlank()) ? zh : (en == null ? "" : en);
    }

    public static LiesiLocale fromAcceptLanguage(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return ZH_CN;
        }
        String firstSegment = acceptLanguage.split(",")[0].trim().toLowerCase(Locale.ROOT);
        if (firstSegment.startsWith("en")) {
            return EN_US;
        }
        return ZH_CN;
    }
}
