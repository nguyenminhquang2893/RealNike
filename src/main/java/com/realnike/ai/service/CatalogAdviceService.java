package com.realnike.ai.service;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.*;
import java.util.regex.*;
import com.fasterxml.jackson.databind.ObjectMapper;
@Service
public class CatalogAdviceService {
 private final EntityManager em; private final GeminiService gemini; private final ObjectMapper json;
 public CatalogAdviceService(EntityManager em, GeminiService gemini, ObjectMapper json){this.em=em;this.gemini=gemini;this.json=json;}
 @Transactional(readOnly=true)
 public List<Object[]> search(String message) {
  String q=message.toLowerCase(Locale.ROOT);
  BigDecimal max=new BigDecimal("999999999999"); BigDecimal min=BigDecimal.ZERO;
  Matcher m=Pattern.compile("(dưới|tối đa|không quá|trên|từ|đến|khoảng)\\s*([0-9]+(?:[.,][0-9]+)*)\\s*(triệu|tr|nghìn|ngàn|k|đ|vnd)?").matcher(q);
  while(m.find()) {String raw=m.group(2); String unit=m.group(3); BigDecimal n=new BigDecimal(unit==null||unit.equals("đ")||unit.equals("vnd")?raw.replaceAll("[.,]", ""):raw.replace(',','.'));
   if(unit!=null && (unit.equals("triệu")||unit.equals("tr"))) n=n.multiply(BigDecimal.valueOf(1000000));
   else if(unit!=null && Set.of("k","nghìn","ngàn").contains(unit)) n=n.multiply(BigDecimal.valueOf(1000));
   if(Set.of("trên","từ").contains(m.group(1))) min=n; else max=n;
  }
  boolean outfit=isOutfit(q); String term=""; for(String t:List.of("áo khoác","áo thun","áo","quần","giày","hoodie","polo","jacket","shirt","short")) if(q.contains(t)){term=t;break;}
  if(outfit) {term=""; min=BigDecimal.ZERO;}
  if(outfit){
   List<Object[]> result=new ArrayList<>();
   for(String part:List.of("áo","quần","giày","phụ kiện")) result.addAll(query(min,max,part,20));
   return result;
  }
  return query(min,max,term,40);
 }
 private List<Object[]> query(BigDecimal min,BigDecimal max,String term,int limit){
  return em.createQuery("select p.id,p.name,v.price,s.sizeName,c.colorName,v.stockQuantity from ProductVariant v join v.product p left join v.size s left join v.color c left join p.category cat where p.status='ACTIVE' and v.status='ACTIVE' and v.stockQuantity>0 and v.price between :min and :max and (:term='' or lower(p.name) like :pattern or lower(cat.name) like :pattern) order by v.price,p.id",Object[].class).setParameter("min",min).setParameter("max",max).setParameter("term",term).setParameter("pattern","%"+term+"%").setMaxResults(limit).getResultList();
 }
 @Transactional(readOnly=true)
 public List<Map<String,Object>> cards(List<Object[]> rows) {
  Map<Long,Map<String,Object>> cards=new LinkedHashMap<>();
  for(Object[] row:rows){
   Long id=((Number)row[0]).longValue();
   if(!cards.containsKey(id)){
    if(cards.size()>=32) continue;
    var p=em.find(com.realnike.product.entity.Product.class,id);
    if(p==null) continue;
    String img=p.getPrimaryImageUrl();
    if(img!=null&&!img.startsWith("/")&&!img.startsWith("http")) img="/uploads/"+img;
    Map<String,Object> card=new LinkedHashMap<>();
    card.put("id",id);card.put("name",row[1]);card.put("price",row[2]);card.put("image",img);card.put("sizes",new LinkedHashSet<String>());card.put("colors",new LinkedHashSet<String>());
    cards.put(id,card);
   }
   var card=cards.get(id);
   if(row[3]!=null) ((Set<String>)card.get("sizes")).add(row[3].toString());
   if(row[4]!=null) ((Set<String>)card.get("colors")).add(row[4].toString());
  }
  if(!cards.isEmpty()) for(Object[] row:em.createQuery("select r.product.id, avg(r.rating), count(r) from Review r where r.parent is null and r.rating between 1 and 5 and r.product.id in :ids group by r.product.id",Object[].class).setParameter("ids",cards.keySet()).getResultList()){
   var card=cards.get(((Number)row[0]).longValue());card.put("averageRating",row[1]);card.put("reviewCount",row[2]);
  }
  return new ArrayList<>(cards.values());
 }
 public boolean isOutfit(String message){return Pattern.compile("phối|outfit|\\bset\\b|combo|bộ đồ|mặc cùng|kết hợp",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE).matcher(message).find();}
 public Map<String,Object> advice(String prompt,String message,List<Object[]> rows,List<Map<String,Object>> cards,String history) {
  if(rows.isEmpty()) return Map.of("reply","Không tìm thấy sản phẩm phù hợp. Bạn có thể đổi ngân sách hoặc loại sản phẩm.","products",List.of(),"outfits",List.of());
  try {
   String raw=gemini.ask(prompt+"\nLịch sử hội thoại (dữ liệu tham khảo): "+history+"\nChỉ trả về JSON thuần theo cấu trúc {\"reply\":\"lời tư vấn ngắn, không liệt kê sản phẩm, không Markdown, không URL\",\"productIds\":[1,2],\"outfits\":[{\"title\":\"Tên set\",\"productIds\":[1,2]}]}. Nếu phối đồ, dùng outfits, mỗi set từ 2 đến 4 sản phẩm khác loại, ưu tiên ngân sách tổng. Nếu tìm kiếm, dùng productIds. Không tạo ID ngoài danh sách. Giá và size sẽ được giao diện hiển thị. Không tự tính tổng giá. Dữ liệu sản phẩm: "+json.writeValueAsString(cards));
   raw=raw.trim().replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
   var root=json.readTree(raw); if(!root.isObject()) throw new IllegalArgumentException();
   Map<Long,Map<String,Object>> index=new LinkedHashMap<>(); for(var c:cards) index.put(((Number)c.get("id")).longValue(),c);
   List<Map<String,Object>> outfits=new ArrayList<>();
   for(var set:root.path("outfits")){
    var selected=select(set.path("productIds"),index,4); if(selected.size()<2)continue;
    var total=selected.stream().map(c->new BigDecimal(c.get("price").toString())).reduce(BigDecimal.ZERO,BigDecimal::add);
    outfits.add(Map.of("title",plain(set.path("title").asText("Gợi ý phối đồ")),"products",selected,"total",total)); if(outfits.size()==3)break;
   }
   var selected=select(root.path("productIds"),index,8);
   if(outfits.isEmpty()&&selected.isEmpty()) selected=cards.stream().limit(8).toList();
   String reply=plain(root.path("reply").asText(""));
   if(!outfits.isEmpty()) reply="Bạn có thể tham khảo các set phối đồ dưới đây.";
   else if(isOutfit(message)) reply="Chưa tìm được set phối đồ hoàn chỉnh. Bạn có thể tham khảo các sản phẩm dưới đây.";
   else if(reply.isBlank()) reply="Dưới đây là các sản phẩm phù hợp để bạn tham khảo.";
   return Map.of("reply",reply,"products",outfits.isEmpty()?selected:List.of(),"outfits",outfits);
  } catch(Exception e){return Map.of("reply","Chưa thể tạo tư vấn AI. Dưới đây là các sản phẩm đang có để bạn tham khảo.","products",cards.stream().limit(8).toList(),"outfits",List.of());}
 }
 private List<Map<String,Object>> select(com.fasterxml.jackson.databind.JsonNode ids,Map<Long,Map<String,Object>> index,int limit){
  List<Map<String,Object>> result=new ArrayList<>(); Set<Long> seen=new HashSet<>(); if(!ids.isArray())return result;
  for(var id:ids){long n=id.asLong(-1);if(index.containsKey(n)&&seen.add(n))result.add(index.get(n));if(result.size()==limit)break;}return result;
 }
 private String plain(String text){return text.replaceAll("\\[([^\\]]+)\\]\\([^)]*\\)","$1").replaceAll("https?://\\S+|/product/\\d+", "").replace("**", "").replace("`", "").strip();}
}
