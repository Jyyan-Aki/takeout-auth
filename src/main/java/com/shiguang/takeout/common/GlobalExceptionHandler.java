package com.shiguang.takeout.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理
 *
 * 在这里把各种异常「翻译」成统一的 Result：
 *   1. BusinessException        —— 业务规则不满足，带上对应的状态码（密码错 4001、锁定、禁用……）
 *   2. 参数校验异常              —— @Valid 不通过（用户名为空、手机号格式不对），统一返回 400
 *   3. DuplicateKeyException    —— 数据库唯一索引冲突（并发注册同一手机号）
 *   4. Exception 兜底           —— 未预料到的系统异常
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 业务异常：带上异常里的状态码，没有则走业务失败码 */
    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusiness(BusinessException e) {
        log.warn("业务异常: code={}, msg={}", e.getCode(), e.getMessage());
        Integer code = e.getCode() != null ? e.getCode() : ResultCode.BUSINESS_ERROR.getCode();
        return Result.error(code, e.getMessage());
    }

    /** 参数校验失败：取出第一条校验消息，统一返回 400（如用户名为空） */
    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    public Result<Void> handleValid(Exception e) {
        String msg = "参数校验失败";
        if (e instanceof MethodArgumentNotValidException ex && ex.getBindingResult().getFieldError() != null) {
            msg = ex.getBindingResult().getFieldError().getDefaultMessage();
        } else if (e instanceof BindException ex && ex.getFieldError() != null) {
            msg = ex.getFieldError().getDefaultMessage();
        }
        return Result.error(ResultCode.PARAM_ERROR, msg);
    }

    /** 唯一索引冲突：并发注册同一手机号时，第二条 insert 会走到这里 */
    @ExceptionHandler(DuplicateKeyException.class)
    public Result<Void> handleDuplicate(DuplicateKeyException e) {
        log.warn("唯一约束冲突: {}", e.getMessage());
        return Result.error("该手机号已注册，请直接登录");
    }

    /** 兜底：任何没预料到的异常 */
    @ExceptionHandler(Exception.class)
    public Result<Void> handleOther(Exception e) {
        log.error("系统异常", e);
        return Result.error("服务器开小差了：" + e.getMessage());
    }
}
