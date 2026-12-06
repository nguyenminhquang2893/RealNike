package com.realnike.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
// ĐÃ XÓA @RequiredArgsConstructor ở đây
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // Tiêm CustomOAuth2UserService trực tiếp qua tham số của hàm để phá vòng lặp khởi tạo
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, CustomOAuth2UserService customOAuth2UserService, com.realnike.user.repository.UserRepository users) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                       // public
                        .requestMatchers("/api/cart/add", "/api/cart/update/**", "/api/cart/remove/**", "/api/cart/guest/import").authenticated()
                        .requestMatchers(
                                "/",
                                "/login",
                                "/auth",
                                "/register",
                                "/products/**",
                                "/css/**",
                                "/js/**",
                                "/images/**",
                                "/product/{id}",
                                "/category/{id}",
                                "/uploads/**",
                                "/cart",
                                "/api/cart/**",
                                "/403",
                                "/404",
                                "/500",
                                "/payment/payos/return",
                                "/payment/payos/cancel",
                                "/api/payment/payos/webhook",
                                "/forgot-password",
                                "/reset-password",
                                "/promotions/{id}",
                                "/error",
                                "/favicon.ico"
                                ,"/about"
                                ,"/api/try-on/**"
                                ,"/search"
                                ,"/api/size-advice"
                                ,"/api/chat"
                                ,"/promotions"
                                ,"/api/auth/login-password"
                                ,"/api/products/**"
                        )
                        .permitAll()

                        // CHỈ ADMIN MỚI ĐƯỢC VÀO CÁC ĐƯỜNG DẪN NÀY
                        .requestMatchers("/admin/**").hasRole("ADMIN")

                        // Các yêu cầu khác phải đăng nhập (USER hoặc ADMIN)
                        .anyRequest().authenticated()
                )
                .formLogin(form -> form
                        .loginPage("/auth")
                        .loginProcessingUrl("/login")
                        .failureHandler((request, response, exception) -> {
                            String email = request.getParameter("username");
                            String code = "system";
                            if (email == null || !email.matches("^[^\\s@]+@[^\\s@]+[.][^\\s@]+$")) code = "invalid_email";
                            else if (request.getParameter("password") == null || request.getParameter("password").isBlank()) code = "empty_password";
                            else if (exception instanceof org.springframework.security.authentication.LockedException) code = "locked";
                            else if (exception instanceof org.springframework.security.authentication.BadCredentialsException) {
                                try { code = users.findByEmail(email).map(u -> u.getPassword() == null || u.getPassword().isBlank() ? "social" : "wrong_password").orElse("not_found"); } catch (RuntimeException ignored) { code = "system"; }
                            }
                            request.getSession().setAttribute("SPRING_SECURITY_LAST_USERNAME", email);
                            response.sendRedirect(request.getContextPath() + "/auth?error=" + code);
                        })
                        .successHandler(customSuccessHandler())
                )
                .oauth2Login(oauth2 -> oauth2
                        .loginPage("/auth")
                        .successHandler(customSuccessHandler())
                        .userInfoEndpoint(userInfo -> userInfo
                                .userService(customOAuth2UserService)
                        )
                )
                .logout(logout -> logout
                        .logoutSuccessUrl("/?logout=1")
                        .permitAll()
                )
                .exceptionHandling(exception -> exception
                        .accessDeniedPage("/403")
                )
        ;
        return http.build();
    }

    @Bean
    public CustomSuccessHandler customSuccessHandler() {
        return new CustomSuccessHandler();
    }
}