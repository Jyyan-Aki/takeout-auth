package com.shiguang.takeout.service;

import com.shiguang.takeout.common.BusinessException;
import com.shiguang.takeout.common.JwtUtil;
import com.shiguang.takeout.common.ResultCode;
import com.shiguang.takeout.dto.AdminLoginDTO;
import com.shiguang.takeout.dto.PasswordDTO;
import com.shiguang.takeout.entity.Employee;
import com.shiguang.takeout.mapper.EmployeeMapper;
import com.shiguang.takeout.vo.AdminLoginVO;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 管理端账号业务：登录、新增账号、改密码
 */
@Service
@RequiredArgsConstructor
public class EmployeeService {

    /** 新增账号时的默认密码 */
    private static final String DEFAULT_PASSWORD = "123456";

    /** 同一账号允许的最大连续失败次数 */
    private static final int MAX_FAIL_COUNT = 5;

    /** 锁定时间窗口：5 分钟（毫秒） */
    private static final long LOCK_WINDOW_MILLIS = 5 * 60 * 1000L;

    private final EmployeeMapper employeeMapper;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    /**
     * 登录失败计数缓存：账号 -> 失败记录（次数 + 首次失败时间）
     * 演示环境用内存 Map；真实项目应放 Redis，方便多台机器共享并自动过期。
     */
    private final ConcurrentHashMap<String, LoginFail> failMap = new ConcurrentHashMap<>();

    /**
     * 登录：四道关卡，缺一不可
     *
     * ① 账号存在吗
     * ② 密码对得上吗
     * ③ 账号被停用了吗
     * ④ 签发令牌
     *
     * 注意 ① 和 ② 的报错文案完全一样 —— 这是刻意的。
     * 如果 ① 提示「账号不存在」、② 提示「密码错误」，攻击者就能靠报错差异
     * 一个个试出哪些账号是真实存在的（这叫「账号枚举」）。
     */
    public AdminLoginVO login(AdminLoginDTO dto) {
        String username = dto.getUsername().trim();

        // ⓪ 锁定检查：5 分钟内连续失败达到上限，直接拒绝；超过 5 分钟则清空计数重新开始
        LoginFail fail = failMap.get(username);
        long now = System.currentTimeMillis();
        if (fail != null && fail.count >= MAX_FAIL_COUNT) {
            if (now - fail.firstTime <= LOCK_WINDOW_MILLIS) {
                throw new BusinessException(ResultCode.ACCOUNT_LOCKED);
            }
            failMap.remove(username);
        }

        // ① 查账号。trim() 去掉用户误输入的首尾空格
        Employee employee = employeeMapper.getByUsername(username);
        if (employee == null) {
            throw new BusinessException(ResultCode.PASSWORD_ERROR);
        }

        // ② 校验密码：不是解密比对，而是把明文再算一遍哈希，比较结果
        if (!passwordEncoder.matches(dto.getPassword(), employee.getPassword())) {
            recordFail(username);
            LoginFail latest = failMap.get(username);
            if (latest.count >= MAX_FAIL_COUNT) {
                throw new BusinessException(ResultCode.ACCOUNT_LOCKED, "连续失败 " + MAX_FAIL_COUNT + " 次，账号已锁定 5 分钟");
            }
            throw new BusinessException(ResultCode.PASSWORD_ERROR);
        }

        // ③ 校验状态：密码对了，但账号可能已被管理员停用
        if (employee.getStatus() != null && employee.getStatus() == 0) {
            throw new BusinessException(ResultCode.ACCOUNT_DISABLED);
        }

        // ④ 登录成功，清空该账号的失败计数
        failMap.remove(username);

        // ⑤ 签发令牌。用管理端密钥签名，用户端接口验不过
        String token = jwtUtil.createAdminToken(employee.getId(), employee.getUsername(), employee.getName());
        return new AdminLoginVO(token, employee.getId(), employee.getUsername(), employee.getName(), employee.getRole());
    }

    /** 记录一次登录失败：累计次数，并在第一次失败时记下时间窗口起点 */
    private void recordFail(String username) {
        long now = System.currentTimeMillis();
        failMap.compute(username, (k, f) -> {
            if (f == null) {
                f = new LoginFail();
                f.firstTime = now;
            }
            f.count++;
            return f;
        });
    }

    /** 查当前登录人。返回前把密码哈希抹掉，避免跟着响应泄露出去 */
    public Employee getById(Long id) {
        Employee e = employeeMapper.getById(id);
        if (e != null) {
            e.setPassword(null);
        }
        return e;
    }

    /** 条件列表：name 模糊、status 精确，都可缺省；返回前同样抹掉密码 */
    public List<Employee> list(String name, Integer status) {
        List<Employee> list = employeeMapper.list(name, status);
        if (list != null) {
            list.forEach(e -> e.setPassword(null));
        }
        return list;
    }

    /**
     * 批量停用：入参为空直接拦下，避免拼出空 in () 的非法 SQL。
     */
    public void disableByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择要停用的账号");
        }
        employeeMapper.disableByIds(ids);
    }

    /**
     * 批量切换账号状态：启用 ↔ 停用。
     *
     * 翻转在 SQL 里用 1 - status 完成，不用先查再改，避免并发下两次请求互相覆盖。
     * 受影响行数为 0 说明这些 id 一个都不存在，提示前端刷新。
     */
    public void toggleStatusByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "请选择要切换状态的账号");
        }
        int rows = employeeMapper.toggleStatusByIds(ids);
        if (rows == 0) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "账号不存在，请刷新后重试");
        }
    }

    /**
     * 新增账号（管理端的「注册」）
     *
     * 三个关键动作：
     *   1. 查重 —— 应用层先挡一次
     *   2. encode —— 明文转哈希，绝不明文入库
     *   3. 兜底 —— 数据库唯一索引 uk_employee_username 挡住并发插入
     */
    public void save(Employee employee) {
        if (!StringUtils.hasText(employee.getUsername())) {
            throw new BusinessException("请输入登录账号");
        }
        if (!StringUtils.hasText(employee.getName())) {
            throw new BusinessException("请输入姓名");
        }
        if (employeeMapper.countByUsername(employee.getUsername().trim(), null) > 0) {
            throw new BusinessException("账号已存在，请更换");
        }

        // 没填密码就用默认密码
        String raw = StringUtils.hasText(employee.getPassword()) ? employee.getPassword() : DEFAULT_PASSWORD;

        employee.setUsername(employee.getUsername().trim());
        // ★ 核心：明文 → BCrypt 哈希。同一个密码每次 encode 结果都不同（因为盐随机）
        employee.setPassword(passwordEncoder.encode(raw));
        employee.setRole(StringUtils.hasText(employee.getRole()) ? employee.getRole() : "EMPLOYEE");
        employee.setStatus(employee.getStatus() == null ? 1 : employee.getStatus());

        employeeMapper.insert(employee);
    }

    /**
     * 修改密码
     *
     * 必须先验原密码，否则令牌被盗后攻击者可以直接改密占号。
     */
    public void changePassword(Long id, PasswordDTO dto) {
        Employee employee = employeeMapper.getById(id);
        if (employee == null) {
            throw new BusinessException("账号不存在");
        }
        if (!passwordEncoder.matches(dto.getOldPassword(), employee.getPassword())) {
            throw new BusinessException("原密码不正确");
        }
        if (dto.getNewPassword().length() < 6) {
            throw new BusinessException("新密码至少 6 位");
        }

        Employee update = new Employee();
        update.setId(id);
        update.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        employeeMapper.update(update);
    }

    /** 登录失败记录：连续失败次数 + 时间窗口起点（首次失败时间） */
    private static class LoginFail {
        int count;
        long firstTime;
    }
}
