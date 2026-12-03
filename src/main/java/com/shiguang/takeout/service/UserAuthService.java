package com.shiguang.takeout.service;

import com.shiguang.takeout.common.BusinessException;
import com.shiguang.takeout.common.JwtUtil;
import com.shiguang.takeout.dto.UserLoginDTO;
import com.shiguang.takeout.entity.User;
import com.shiguang.takeout.mapper.UserMapper;
import com.shiguang.takeout.vo.UserLoginVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 用户端登录：手机号 + 短信验证码
 *
 * 这个类是全篇最值得看的一段代码：注册和登录被合并成了同一个方法。
 *
 * 为什么可以合并？
 *   手机号 + 验证码的方式里，「能不能证明这个手机号是你的」这一步，
 *   登录和注册是完全一样的。既然已经验证过了，就没必要再让用户填一次表单。
 *
 * 流程：
 *   验证码对不对 → 按手机号查人 → 查不到就插入 → 签发令牌
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserAuthService {

    private final UserMapper userMapper;
    private final JwtUtil jwtUtil;

    /**
     * 验证码内存缓存：手机号 -> 6 位验证码
     * 真实项目应放 Redis 并设置 5 分钟过期；演示环境用内存 Map 代替。
     */
    private final Map<String, String> smsCodeCache = new ConcurrentHashMap<>();

    /**
     * 发送验证码
     *
     * 生成 6 位随机数，打印到控制台代替发短信，**不再把验证码返回给前端**。
     * 真实项目这里应该：调用短信服务商接口发出，并把验证码存进 Redis 设过期时间。
     *
     * @return 生成的验证码（仅用于后端日志，不放进响应体）
     */
    public String sendCode(String phone) {
        if (phone == null || !phone.matches("^1[3-9]\\d{9}$")) {
            throw new BusinessException("手机号格式不正确");
        }
        // 6 位随机数，不足 6 位前面补 0，例如 008521
        String code = String.format("%06d", new Random().nextInt(1000000));
        smsCodeCache.put(phone, code);
        // 模拟发短信：演示环境打印到控制台，真实项目改为调用短信服务商接口
        log.info("【模拟短信】手机号 {} 的验证码为：{}（5 分钟内有效）", phone, code);
        return code;
    }

    /**
     * 登录 / 注册
     */
    public UserLoginVO login(UserLoginDTO dto) {
        // ① 校验验证码：按手机号从缓存取出比对，验证通过后立即作废（一次性验证码）
        String cacheCode = smsCodeCache.get(dto.getPhone());
        if (cacheCode == null || !cacheCode.equals(dto.getCode())) {
            throw new BusinessException("验证码不正确");
        }
        smsCodeCache.remove(dto.getPhone());

        // ② 按手机号查人
        User user = userMapper.getByPhone(dto.getPhone());
        boolean isNew = false;

        // ③ 查不到 —— 这就是新用户，就地完成注册
        if (user == null) {
            user = new User();
            user.setPhone(dto.getPhone());
            // 昵称自动生成：食光用户 + 手机后四位，例如「食光用户1111」
            user.setName("食光用户" + dto.getPhone().substring(7));
            userMapper.insert(user);
            isNew = true;
        }

        // ④ 签发用户端令牌（用 user-secret，管理端接口验不过）
        String token = jwtUtil.createUserToken(user.getId());
        return new UserLoginVO(token, user.getId(), user.getPhone(), user.getName(), isNew);
    }

    public User getById(Long id) {
        return userMapper.getById(id);
    }
}
