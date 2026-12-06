package com.realnike.config;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import java.security.Principal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
@ControllerAdvice
public class GlobalModelAttribute {
 private final com.realnike.user.repository.UserRepository users;
 public GlobalModelAttribute(com.realnike.user.repository.UserRepository users){this.users=users;}
 @ModelAttribute("currentAvatar") public String currentAvatar(Principal principal){
   return com.realnike.user.service.AvatarService.display(principal==null?null:users.findByEmail(principal.getName()).map(com.realnike.user.entity.User::getAvatarUrl).orElse(null));
 }

 @ModelAttribute("currentUri") public String currentUri(HttpServletRequest request){return request.getRequestURI();}
 @ModelAttribute("chatOwner") public String chatOwner(Principal principal){return principal==null?"guest":UUID.nameUUIDFromBytes(principal.getName().getBytes(StandardCharsets.UTF_8)).toString();}
}
