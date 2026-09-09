package com.water.supply.controller;

import com.water.supply.annotation.SysLog;
import com.water.supply.dto.*;
import com.water.supply.result.Result;
import com.water.supply.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@Tag(name = "用户管理")
@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @SysLog(module = "用户管理", operation = "用户登录")
    @Operation(summary = "用户登录")
    @PostMapping("/login")
    public Map<String, Object> login(@Valid @RequestBody LoginRequest request) {
        String token = userService.login(request);
        return Map.of("code", 200, "message", "登录成功", "token", token);
    }

    @SysLog(module = "用户管理", operation = "用户注册")
    @Operation(summary = "注册用户")
    @PostMapping("/register")
    public Map<String, Object> register(@Valid @RequestBody RegisterRequest request) {
        userService.register(request);
        return Map.of("code", 200, "message", "注册成功");
    }

    @Operation(summary = "当前用户信息")
    @GetMapping("/me")
    public Map<String, Object> me() {
        return Map.of("code", 200, "message", "操作成功", "data", userService.getCurrentUser());
    }

    @SysLog(module = "用户管理", operation = "修改个人信息")
    @Operation(summary = "修改个人信息")
    @PutMapping("/update-profile")
    public Result<UserVO> updateProfile(@Valid @RequestBody UpdateProfileDTO dto) {
        return Result.success(userService.updateProfile(dto));
    }

    @SysLog(module = "用户管理", operation = "用户登出")
    @Operation(summary = "登出")
    @PostMapping("/logout")
    public Map<String, Object> logout() {
        userService.logout();
        return Map.of("code", 200, "message", "登出成功");
    }

    @SysLog(module = "用户管理", operation = "修改密码")
    @Operation(summary = "修改密码")
    @PutMapping("/change-password")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordDTO dto) {
        userService.changePassword(dto);
        return Result.success();
    }
}
