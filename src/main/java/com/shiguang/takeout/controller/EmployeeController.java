package com.shiguang.takeout.controller;

import com.shiguang.takeout.common.Result;
import com.shiguang.takeout.entity.Employee;
import com.shiguang.takeout.service.EmployeeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端账号创建接口
 *
 * 这就是管理端的「注册」入口：由已登录的管理员在后台新增一个员工账号。
 * 和用户端的自助注册不同 —— 管理端不允许自己注册自己，
 * 只能由已有管理员开通，这是权限上的基本要求。
 *
 * 这个接口需要令牌（不在 excludePathPatterns 里），
 * 所以它也顺带演示了「带令牌才能调用受保护接口」。
 */
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class EmployeeController {

    private final EmployeeService employeeService;

    /**
     * 新增员工账号
     *
     * 请求体示例：
     * {
     *   "username": "wangwu",
     *   "password": "123456",
     *   "name": "王五",
     *   "phone": "13800000002",
     *   "role": "EMPLOYEE"
     * }
     */
    @PostMapping("/employee")
    public Result<Void> save(@RequestBody Employee employee) {
        employeeService.save(employee);
        return Result.success("账号创建成功", null);
    }

    /**
     * 按编号查账号
     *
     * 路径里的 {id} 用 @PathVariable 取出，交给 service 查询。
     * 查不到时 service 返回 null，这里 data=null，不抛 500。
     */
    @GetMapping("/employee/{id}")
    public Result<Employee> getById(@PathVariable("id") Long id) {
        return Result.success(employeeService.getById(id));
    }

    /**
     * 带可选条件的账号列表
     *
     * name 模糊匹配姓名、status 精确匹配启用状态，两个查询参数都可缺省。
     */
    @GetMapping("/employees")
    public Result<List<Employee>> list(@RequestParam(required = false) String name,
                                       @RequestParam(required = false) Integer status) {
        return Result.success(employeeService.list(name, status));
    }

    /**
     * 批量停用
     *
     * 请求体是 id 数组，例如 [2, 4]。空数组由 service 拦下返回参数错误。
     */
    @PutMapping("/employees/disable")
    public Result<Void> disable(@RequestBody List<Long> ids) {
        employeeService.disableByIds(ids);
        return Result.success("账号已停用", null);
    }

    /**
     * 批量切换账号状态（启用 ↔ 停用）
     *
     * 请求体是 id 数组，例如 [2, 4]。原来是启用的会被停用，原来是停用的会被启用。
     * 空数组由 service 拦下返回参数错误；id 全都不存在时返回业务提示。
     */
    @PutMapping("/employees/toggle")
    public Result<Void> toggle(@RequestBody List<Long> ids) {
        employeeService.toggleStatusByIds(ids);
        return Result.success("账号状态已切换", null);
    }
}
