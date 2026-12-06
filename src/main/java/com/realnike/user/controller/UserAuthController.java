package com.realnike.user.controller;

import com.realnike.user.dto.UserRequest;
import com.realnike.user.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequiredArgsConstructor
public class UserAuthController {

    private final UserService userService;
    private final com.realnike.announcement.AnnouncementService announcementService;
    private final com.realnike.voucher.VoucherRepository voucherRepository;

    @ModelAttribute
    public void accountNotice(Model model) {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        model.addAttribute("storeNotice", announcementService.activeMessage(now.toLocalDate()));
        model.addAttribute("homeVouchers", voucherRepository.findByStatus("ACTIVE").stream()
            .filter(v -> v.getCode()!=null && v.getDiscountValue()!=null && v.getDiscountValue().signum()>0)
            .filter(v -> v.getStartDate()==null || !now.isBefore(v.getStartDate()))
            .filter(v -> v.getEndDate()==null || !now.isAfter(v.getEndDate()))
            .filter(v -> v.getUsageLimit()==null || (v.getUsedCount()==null?0:v.getUsedCount())<v.getUsageLimit())
            .filter(v -> "PERCENT".equalsIgnoreCase(v.getDiscountType()) || "FIXED".equalsIgnoreCase(v.getDiscountType()))
            .sorted(java.util.Comparator.comparing(com.realnike.voucher.Voucher::getId)).limit(3).toList());

    }


    // --- XỬ LÝ AUTH ---
    @GetMapping("/login")
    public String legacyLogin(@RequestParam(required=false) String error, @RequestParam(required=false) String registered) {
        return "redirect:/auth" + (error != null ? "?error=" + (error.matches("[a-z_]+") ? error : "system") : registered != null ? "?registered" : "");
    }

    @GetMapping("/auth")
    public String showLoginForm(HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response, Model model, @RequestParam(defaultValue="login") String mode) {
        model.addAttribute("registerMode", "register".equals(mode));
        var saved = new org.springframework.security.web.savedrequest.HttpSessionRequestCache().getRequest(request, response);
        model.addAttribute("checkoutLogin", saved != null && "/checkout".equals(java.net.URI.create(saved.getRedirectUrl()).getPath()));
        model.addAttribute("userRequest", new UserRequest());
        HttpSession session = request.getSession(false);
        if (session != null) {
            Object lastEmail = session.getAttribute("SPRING_SECURITY_LAST_USERNAME");
            model.addAttribute("lastEmail", lastEmail);
        }
        return "auth/account";
    }

    @GetMapping("/register")
    public String showRegisterForm(Model model) {
        return "redirect:/auth?mode=register";
    }

    @PostMapping("/register")
    public String processRegister(@Valid @ModelAttribute("userRequest") UserRequest request,
                                  BindingResult bindingResult,
                                  Model model) {
        model.addAttribute("registerMode", true);
        // Check trùng email
        if (!bindingResult.hasFieldErrors("email") && userService.existsByEmail(request.getEmail())) {
            bindingResult.rejectValue("email", "error.email", "Email này đã được sử dụng!");
        }

        if (bindingResult.hasErrors()) {
            return "auth/account";
        }
        try {
            userService.create(request);
            return "redirect:/auth?registered";
        } catch (Exception e) {
            model.addAttribute("error", "Đăng ký thất bại. Vui lòng thử lại.");
            return "auth/account";
        }
    }

}