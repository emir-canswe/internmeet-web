package com.internmeet.web.api;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.internmeet.web.api.ApiModels.ChangeRoleRequest;
import com.internmeet.web.api.ApiModels.UserResponse;
import com.internmeet.web.security.AppUserDetails;
import com.internmeet.web.user.UserService;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final UserService userService;

    public AdminController(UserService userService) {
        this.userService = userService;
    }

    @PatchMapping("/users/{id}/role")
    public UserResponse changeRole(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
            @Valid @RequestBody ChangeRoleRequest req) {
        return UserResponse.from(userService.changeRole(me.id(), id, req.role()));
    }
}
