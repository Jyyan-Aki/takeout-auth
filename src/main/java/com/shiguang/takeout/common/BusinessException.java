package com.shiguang.takeout.common;

/**
 * 业务异常
 *
 * 用法：service 层发现业务规则不满足时，直接抛出。
 * 不用写 try-catch —— 由 GlobalExceptionHandler 统一捕获并转成对应的 Result。
 *
 * 异常可以携带状态码（对应 {@link ResultCode}）：
 *   throw new BusinessException(ResultCode.PASSWORD_ERROR);
 *   throw new BusinessException(ResultCode.ACCOUNT_LOCKED, "连续失败 5 次，账号已锁定 5 分钟");
 * 不带码的构造器默认走业务失败码 0。
 */
public class BusinessException extends RuntimeException {

    private final Integer code;

    public BusinessException(String message) {
        this(ResultCode.BUSINESS_ERROR.getCode(), message);
    }

    public BusinessException(ResultCode resultCode) {
        this(resultCode.getCode(), resultCode.getMsg());
    }

    public BusinessException(ResultCode resultCode, String message) {
        this(resultCode.getCode(), message);
    }

    public BusinessException(Integer code, String message) {
        super(message);
        this.code = code;
    }

    public Integer getCode() {
        return code;
    }
}
