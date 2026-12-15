package top.egon.cola.tianshi.liesi.common;

public record LiesiApiResponse<T>(
        boolean success,
        int code,
        String message,
        T data
) {
    public static <T> LiesiApiResponse<T> ok(T data, String message) {
        return new LiesiApiResponse<>(true, 200, message, data);
    }

    public static <T> LiesiApiResponse<T> ok(T data, LiesiLocale locale) {
        return new LiesiApiResponse<>(true, 200, locale.pick("操作成功", "OK"), data);
    }

    public static <T> LiesiApiResponse<T> fail(int code, String message) {
        return new LiesiApiResponse<>(false, code, message, null);
    }
}
