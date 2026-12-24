package com.internmeet.web.ui;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.internmeet.web.security.AppUserDetails;
import com.internmeet.web.user.Role;
import com.internmeet.web.user.UserService;

@Controller
@RequestMapping("/admin")
public class AdminPagesController {

    private final UserService userService;

    public AdminPagesController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/users")
    public String users(@AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("users", userService.listAll(me.id()));
        model.addAttribute("roles", Role.values());
        return "admin/users";
    }

    @PostMapping("/users/{id}/role")
    public String changeRole(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
            @RequestParam Role role, RedirectAttributes ra) {
        return WebSupport.run(ra, "/admin/users", "Rol güncellendi.", () -> userService.changeRole(me.id(), id, role));
    }
}
