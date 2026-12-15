package top.egon.cola.tianshi.liesi.common;

import lombok.Getter;

@Getter
public class LiesiBizException extends RuntimeException {

    private final int status;
    private final String errorCode;
    private final String messageZh;
    private final String messageEn;

    public LiesiBizException(int status, String errorCode, String messageZh, String messageEn) {
        super(messageZh);
        this.status = status;
        this.errorCode = errorCode;
        this.messageZh = messageZh;
        this.messageEn = messageEn;
    }

    public String localizedMessage(LiesiLocale locale) {
        return (locale == null ? LiesiLocale.ZH_CN : locale).pick(messageZh, messageEn);
    }

    public static LiesiBizException badRequest(String errorCode, String zh, String en) {
        return new LiesiBizException(400, errorCode, zh, en);
    }

    public static LiesiBizException unauthorized(String errorCode, String zh, String en) {
        return new LiesiBizException(401, errorCode, zh, en);
    }

    public static LiesiBizException forbidden(String errorCode, String zh, String en) {
        return new LiesiBizException(403, errorCode, zh, en);
    }

    public static LiesiBizException notFound(String errorCode, String zh, String en) {
        return new LiesiBizException(404, errorCode, zh, en);
    }

    public static LiesiBizException conflict(String errorCode, String zh, String en) {
        return new LiesiBizException(409, errorCode, zh, en);
    }
}
