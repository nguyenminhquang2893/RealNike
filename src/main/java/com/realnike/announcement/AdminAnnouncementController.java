package com.realnike.announcement;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDate;
@Controller
@RequestMapping("/admin/announcements")
public class AdminAnnouncementController {
 private final AnnouncementService service;
 public AdminAnnouncementController(AnnouncementService service){this.service=service;}
 @GetMapping public String page(Model model){model.addAttribute("notice",service.get());return "admin/announcements";}
 @PostMapping public String save(@RequestParam String message,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate startDate,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate endDate,@RequestParam(defaultValue="false") boolean enabled,Model model){
 message=message.strip();
 if(message.length()>240||(enabled&&message.isBlank())||(startDate!=null&&endDate!=null&&startDate.isAfter(endDate))){model.addAttribute("error","Nội dung tối đa 240 ký tự, không được trống khi bật và ngày kết thúc phải từ ngày bắt đầu.");model.addAttribute("notice",new AnnouncementService.Notice(message,startDate,endDate,enabled));return "admin/announcements";}
 try{service.save(message,startDate,endDate,enabled);}catch(IllegalStateException e){model.addAttribute("error",e.getMessage());model.addAttribute("notice",new AnnouncementService.Notice(message,startDate,endDate,enabled));return "admin/announcements";}return "redirect:/admin/announcements?saved";
 }
}
