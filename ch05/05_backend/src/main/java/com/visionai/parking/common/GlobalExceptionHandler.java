package com.visionai.parking.common;

import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 모든 컨트롤러에서 발생한 예외를 한곳에서 처리한다.
 *
 * <p>컨트롤러마다 try-catch 를 넣으면 코드가 지저분해지고 응답 형식도
 * 제각각이 된다. @RestControllerAdvice 를 쓰면 예외 종류별 응답을
 * 한 파일에서 관리할 수 있다.</p>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log =
            LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 업무 규칙 위반 */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException ex) {
        ErrorCode code = ex.errorCode();
        log.warn("업무 예외: {} - {}", code, ex.getMessage());
        return ResponseEntity.status(code.status())
                .body(ApiResponse.fail(code, ex.getMessage()));
    }

    /** @Valid 검증 실패 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(
            MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining(", "));
        log.warn("검증 실패: {}", detail);
        return ResponseEntity.status(CommonErrorCode.INVALID_REQUEST.status())
                .body(ApiResponse.fail(CommonErrorCode.INVALID_REQUEST, detail));
    }

    /** 그 밖의 모든 예외 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception ex) {
        log.error("예상하지 못한 오류", ex);
        return ResponseEntity.status(CommonErrorCode.INTERNAL_ERROR.status())
                .body(ApiResponse.fail(CommonErrorCode.INTERNAL_ERROR,
                        CommonErrorCode.INTERNAL_ERROR.defaultMessage()));
    }
}
