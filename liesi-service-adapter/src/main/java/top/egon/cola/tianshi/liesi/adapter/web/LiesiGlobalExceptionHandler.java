package top.egon.cola.tianshi.liesi.adapter.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import top.egon.cola.platform.tianquan.auth.starter.datascope.TianquanDataScopeAccessDeniedException;
import top.egon.cola.tianshi.liesi.common.LiesiApiResponse;
import top.egon.cola.tianshi.liesi.common.LiesiBizException;
import top.egon.cola.tianshi.liesi.common.LiesiLocale;

@RestControllerAdvice
public class LiesiGlobalExceptionHandler {

    @ExceptionHandler(LiesiBizException.class)
    public ResponseEntity<LiesiApiResponse<Void>> handleBiz(LiesiBizException ex, HttpServletRequest req) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(req.getHeader(HttpHeaders.ACCEPT_LANGUAGE));
        return ResponseEntity.status(ex.getStatus())
                .body(LiesiApiResponse.fail(ex.getStatus(), ex.localizedMessage(locale)));
    }

    @ExceptionHandler({TianquanDataScopeAccessDeniedException.class, AccessDeniedException.class})
    public ResponseEntity<LiesiApiResponse<Void>> handleAccessDenied(
            AccessDeniedException ex,
            HttpServletRequest req
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(req.getHeader(HttpHeaders.ACCEPT_LANGUAGE));
        String msg = (ex.getMessage() != null && !ex.getMessage().isBlank())
                ? ex.getMessage()
                : locale.pick("当前账号缺少操作权限或超出数据权限范围", "Access denied by RBAC3 permission or data scope");
        return ResponseEntity.status(403).body(LiesiApiResponse.fail(403, msg));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<LiesiApiResponse<Void>> handleValidation(
            MethodArgumentNotValidException ex,
            HttpServletRequest req
    ) {
        LiesiLocale locale = LiesiLocale.fromAcceptLanguage(req.getHeader(HttpHeaders.ACCEPT_LANGUAGE));
        String fieldError = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .orElseGet(() -> locale.pick("请求参数不合法", "Invalid request parameters"));
        return ResponseEntity.badRequest().body(LiesiApiResponse.fail(400, fieldError));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<LiesiApiResponse<Void>> handleBadRequest(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(LiesiApiResponse.fail(400, ex.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<LiesiApiResponse<Void>> handleConflict(IllegalStateException ex) {
        return ResponseEntity.status(409).body(LiesiApiResponse.fail(409, ex.getMessage()));
    }
}
