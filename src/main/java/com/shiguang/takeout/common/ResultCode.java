package com.shiguang.takeout.common;

import lombok.Getter;

/**
 * 统一响应状态码枚举
 *
 * 全项目响应体里的 code 统一从这里取，避免各处手写魔法数字：
 *   200    成功
 *   400    参数错误（用户名/手机号/验证码为空或格式不对）
 *   4001   账号或密码错误
 *   4002   账号已被禁用
 *   4003   账号已锁定
 *   401    未登录 / 登录已失效
 *   0      其他业务失败
 */
@Getter
public enum ResultCode {

    SUCCESS(200, "操作成功"),
    PARAM_ERROR(400, "参数错误"),
    PASSWORD_ERROR(4001, "账号或密码错误"),
    ACCOUNT_DISABLED(4002, "该账号已被禁用，请联系管理员"),
    ACCOUNT_LOCKED(4003, "账号已锁定，请 5 分钟后再试"),
    BUSINESS_ERROR(0, "业务失败"),
    UNAUTHORIZED(401, "登录已失效，请重新登录");

    private final Integer code;
    private final String msg;

    ResultCode(Integer code, String msg) {
        this.code = code;
        this.msg = msg;
    }
}
