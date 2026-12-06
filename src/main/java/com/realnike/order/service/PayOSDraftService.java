package com.realnike.order.service;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.realnike.order.dto.CheckoutRequest;
import com.realnike.order.entity.PayOSDraft;
import com.realnike.order.repository.PayOSDraftRepository;
import com.realnike.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.payos.PayOS;
import vn.payos.model.v2.paymentRequests.CreatePaymentLinkRequest;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service @RequiredArgsConstructor
public class PayOSDraftService {
 private final PayOSDraftRepository drafts;
 private final UserRepository users;
 private final OrderService orders;
 private final ObjectMapper json;
 private final PayOS payOS;
 @Value("${app.base-url}") private String baseUrl;
 public static final List<String> ACTIVE=List.of("CREATING","PENDING","REVIEW");
 public record View(Long code,String state,BigDecimal amount,String qrCode,String checkoutUrl,Long orderId) {}
 private View view(PayOSDraft d){return new View(d.getCode(),d.getState(),d.getAmount(),d.getQrCode(),d.getCheckoutUrl(),d.getOrderId());}
 @Transactional(readOnly=true)
 public View active(String email){var u=users.findByEmail(email).orElseThrow();return drafts.findFirstByUserIdAndStateInOrderByCreatedAtDesc(u.getId(),ACTIVE).map(this::view).orElse(null);}
 @Transactional
 public Long begin(String email,CheckoutRequest request){
  var u=users.lockByEmail(email).orElseThrow();
  var active=drafts.findFirstByUserIdAndStateInOrderByCreatedAtDesc(u.getId(),ACTIVE);
  if(active.isPresent()) return active.get().getCode();
  var snap=orders.snapshotPayOS(email,request);
  BigDecimal amount=snap.total().add(snap.shipping()).subtract(snap.discount());
  if(amount.signum()<=0)throw new IllegalArgumentException("Số tiền QR phải lớn hơn 0");
  amount.longValueExact();
  PayOSDraft d=new PayOSDraft();
  // Distinct code range from legacy timestamp-based order codes; unique PK is final safeguard.
  d.setCode(ThreadLocalRandom.current().nextLong(100000000000000L,999999999999999L));
  d.setUserId(u.getId());d.setAmount(amount);d.setState("CREATING");d.setCreatedAt(LocalDateTime.now());
  try{d.setSnapshot(json.writeValueAsString(snap));}catch(Exception e){throw new IllegalStateException("Không thể lưu phiên thanh toán",e);}
  drafts.save(d);return d.getCode();
 }
 private PayOSDraft owned(Long code,String email){
  var d=drafts.lock(code).orElseThrow();
  if(!users.findByEmail(email).orElseThrow().getId().equals(d.getUserId()))throw new IllegalArgumentException("Giao dịch không tồn tại");
  return d;
 }
 @Transactional
 public View prepare(Long code,String email){
  var d=owned(code,email);
  if(!"CREATING".equals(d.getState())||d.getCheckoutUrl()!=null)return view(d);
  try{
   var link=payOS.paymentRequests().create(CreatePaymentLinkRequest.builder().orderCode(code).amount(d.getAmount().longValueExact())
    .description("RN QR").expiredAt(java.time.Instant.now().plusSeconds(900).getEpochSecond()).returnUrl(baseUrl+"/payment/payos/checkout-return?code="+code)
    .cancelUrl(baseUrl+"/payment/payos/checkout-return?code="+code).build());
   d.setCheckoutUrl(link.getCheckoutUrl());d.setQrCode(link.getQrCode());d.setState("PENDING");
  }catch(Exception e){throw new IllegalStateException("Chưa tạo được QR. Kiểm tra lại giao dịch trước khi thử lại.",e);}
  return view(d);
 }
 @Transactional(readOnly=true)
 public View status(Long code,String email){var d=drafts.findById(code).orElseThrow();if(!users.findByEmail(email).orElseThrow().getId().equals(d.getUserId()))throw new IllegalArgumentException("Giao dịch không tồn tại");return view(d);}
 @Transactional
 public void sync(Long code){var d=drafts.lock(code).orElseThrow();reconcile(d);}
 @Transactional
 public View cancel(Long code,String email){
  var d=owned(code,email);
  if(List.of("CREATING","PENDING").contains(d.getState())){
   // Cancellation must be confirmed by PayOS, never by a browser flag.
   try{payOS.paymentRequests().cancel(code,"Khach huy thanh toan");}catch(Exception e){/* reconcile authoritative status below */}
   reconcile(d);
  }
  return view(d);
 }
 private void reconcile(PayOSDraft d){
  if(!List.of("PENDING","CREATING").contains(d.getState()))return;
  try{
   var info=payOS.paymentRequests().get(d.getCode());
   if(!d.getCode().equals(Long.valueOf(String.valueOf(info.getOrderCode())))||d.getAmount().compareTo(new BigDecimal(String.valueOf(info.getAmount())))!=0)throw new IllegalStateException("Sai mã hoặc số tiền");
   String status=info.getStatus().name(); BigDecimal received=new BigDecimal(String.valueOf(info.getAmountPaid()));
   if("PAID".equals(status)){
    if(received.compareTo(d.getAmount())!=0||new BigDecimal(String.valueOf(info.getAmountRemaining())).signum()!=0){d.setState("REVIEW");return;}
    var snap=json.readValue(d.getSnapshot(),OrderService.DraftSnapshot.class);
    Long id=orders.completePaidDraft(d,snap);
    d.setOrderId(id);d.setState(id==null?"REVIEW":"PAID");
   }else if("CANCELLED".equals(status)||"EXPIRED".equals(status)){d.setState(received.signum()==0?"CANCELLED":"REVIEW");}
   else if(d.getCheckoutUrl()!=null)d.setState("PENDING");
  }catch(Exception e){throw new IllegalStateException("Chưa thể đối soát giao dịch QR",e);}
 }
}
