package com.realnike.dashboard.controller;
import com.realnike.dashboard.service.BehaviorService;
import com.realnike.dashboard.service.DashboardService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDate;
import java.math.BigDecimal;
@Controller
public class BehaviorReportController {
 private final BehaviorService behavior; private final DashboardService dashboard;
 public BehaviorReportController(BehaviorService behavior,DashboardService dashboard){this.behavior=behavior;this.dashboard=dashboard;}
 @GetMapping("/admin/reports") public String report(@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate startDate,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate endDate,Model model){
  LocalDate end=endDate==null?LocalDate.now():endDate; LocalDate start=startDate==null?end.withDayOfMonth(1):startDate;
  if(start.isAfter(end)||start.plusYears(2).isBefore(end)) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Khoảng ngày không hợp lệ");
  var series=behavior.trends(start,end);
  model.addAttribute("startDate",start);model.addAttribute("endDate",end);model.addAttribute("report",behavior.report(start.atStartOfDay(),end.plusDays(1).atStartOfDay()));
  model.addAttribute("bestProducts",dashboard.getBestSellingProducts(start.atStartOfDay(),end.plusDays(1).atStartOfDay().minusNanos(1000)));
  model.addAttribute("trends",series); model.addAttribute("revenue",series.stream().map(BehaviorService.Trend::revenue).reduce(BigDecimal.ZERO,BigDecimal::add));
  return "admin/reports";
 }
}
