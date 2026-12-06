package com.realnike.dashboard.service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.math.BigDecimal;
import java.util.*;
@Service
public class BehaviorService {
 private final JdbcTemplate jdbc; private final EntityManager em;
 public BehaviorService(JdbcTemplate jdbc, EntityManager em){this.jdbc=jdbc;this.em=em;}
 public void cart(Long id,int qty){jdbc.update("insert into rn_cart_event(variant_id,quantity,created_at) values (?,?,CURRENT_TIMESTAMP)",id,qty);}
 public record Trend(String label, BigDecimal revenue, long registrations, long adds){}
 @Transactional(readOnly=true)
 public List<Trend> trends(LocalDate start,LocalDate end){
  boolean daily=java.time.temporal.ChronoUnit.DAYS.between(start,end)<31;
  LocalDateTime s=start.atStartOfDay(),e=end.plusDays(1).atStartOfDay();
  String sqlFormat=daily?"%Y-%m-%d":"%Y-%m";
  String jpGroup=daily?",day(u.createdAt)":"";
  String orderGroup=daily?",day(o.createdAt)":"";
  Map<String,Long> adds=new HashMap<>(),registrations=new HashMap<>(); Map<String,BigDecimal> revenue=new HashMap<>();
  jdbc.query("select date_format(created_at,'"+sqlFormat+"') as period,count(*) as n from rn_cart_event where created_at>=? and created_at<? group by period",rs->{adds.put(rs.getString(1),rs.getLong(2));},s,e);
  var users=em.createQuery("select year(u.createdAt),month(u.createdAt)"+jpGroup+",count(u) from User u where u.createdAt>=:s and u.createdAt<:e and u.role not in ('ADMIN','ROLE_ADMIN') group by year(u.createdAt),month(u.createdAt)"+jpGroup,Object[].class).setParameter("s",s).setParameter("e",e).getResultList();
  for(Object[] row:users)registrations.put(periodKey(row,daily),((Number)row[row.length-1]).longValue());
  var orders=em.createQuery("select year(o.createdAt),month(o.createdAt)"+orderGroup+",coalesce(sum(coalesce(o.totalPrice,0) + coalesce(o.shippingFee,0) - coalesce(o.discountAmount,0)),0) from Order o where o.orderStatus=com.realnike.order.enums.OrderStatus.DELIVERED and (o.restoredFromArchive=false or o.restoredFromArchive is null) and o.createdAt>=:s and o.createdAt<:e group by year(o.createdAt),month(o.createdAt)"+orderGroup,Object[].class).setParameter("s",s).setParameter("e",e).getResultList();
  for(Object[] row:orders)revenue.put(periodKey(row,daily),new BigDecimal(row[row.length-1].toString()));
  List<Trend> result=new ArrayList<>(); DateTimeFormatter keyFormat=DateTimeFormatter.ofPattern(daily?"uuuu-MM-dd":"uuuu-MM"), labelFormat=DateTimeFormatter.ofPattern(daily?"dd/MM":"MM/yyyy");
  for(LocalDate d=daily?start:start.withDayOfMonth(1);!d.isAfter(end);d=daily?d.plusDays(1):d.plusMonths(1)){String key=d.format(keyFormat);result.add(new Trend(d.format(labelFormat),revenue.getOrDefault(key,BigDecimal.ZERO),registrations.getOrDefault(key,0L),adds.getOrDefault(key,0L)));}
  return result;
 }
 private String periodKey(Object[] row,boolean daily){return String.format(java.util.Locale.ROOT,daily?"%04d-%02d-%02d":"%04d-%02d",((Number)row[0]).intValue(),((Number)row[1]).intValue(),daily?((Number)row[2]).intValue():1);}
 @Transactional(readOnly=true)
 public Map<String,Object> report(LocalDateTime start,LocalDateTime end){
  Map<String,Object> out=new LinkedHashMap<>();
  out.put("registrations",em.createQuery("select count(u) from User u where u.createdAt>=:s and u.createdAt<:e and u.role not in ('ADMIN','ROLE_ADMIN')",Long.class).setParameter("s",start).setParameter("e",end).getSingleResult());
  out.put("adds",jdbc.queryForObject("select count(*) from rn_cart_event where created_at>=? and created_at<?",Long.class,start,end));
  var rows=jdbc.queryForList("select variant_id,sum(quantity) as units,count(*) as events from rn_cart_event where created_at>=? and created_at<? group by variant_id order by units desc limit 50",start,end);
  Map<Long,long[]> grouped=new HashMap<>();
  for(var row:rows){Long id=((Number)row.get("variant_id")).longValue(); var v=em.find(com.realnike.product.entity.ProductVariant.class,id); if(v==null)continue; var counts=grouped.computeIfAbsent(v.getProduct().getId(),k->new long[2]); counts[0]+=((Number)row.get("units")).longValue();counts[1]+=((Number)row.get("events")).longValue();}
  var items=new ArrayList<Map<String,Object>>();
  for(var entry:grouped.entrySet()){var p=em.find(com.realnike.product.entity.Product.class,entry.getKey()); long sold=em.createQuery("select coalesce(sum(i.quantity),0) from OrderItem i where i.productVariant.product.id=:id and i.order.orderStatus=com.realnike.order.enums.OrderStatus.DELIVERED and (i.order.restoredFromArchive=false or i.order.restoredFromArchive is null) and i.order.createdAt>=:s and i.order.createdAt<:e",Long.class).setParameter("id",p.getId()).setParameter("s",start).setParameter("e",end).getSingleResult(); long stock=p.getVariants().stream().filter(v->"ACTIVE".equals(v.getStatus())).mapToLong(v->v.getStockQuantity()==null?0:v.getStockQuantity()).sum(); long added=entry.getValue()[0]; int discount=added>=20 && sold*2<added && stock>=10?10:added>=10 && sold*2<added && stock>=5?5:0; items.add(Map.of("name",p.getName(),"added",added,"events",entry.getValue()[1],"sold",sold,"stock",stock,"discount",discount));}
  items.sort(Comparator.comparingLong(x->-((Number)x.get("added")).longValue()));out.put("items",items);return out;
 }
}
