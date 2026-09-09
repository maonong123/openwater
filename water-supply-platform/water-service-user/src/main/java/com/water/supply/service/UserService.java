package com.water.supply.service;

import com.water.supply.dto.*;

public interface UserService {
    String login(LoginRequest request);
    void register(RegisterRequest request);
    UserVO getCurrentUser();
    void logout();
    void changePassword(ChangePasswordDTO dto);
    com.water.supply.dto.UserVO updateProfile(UpdateProfileDTO dto);
}
