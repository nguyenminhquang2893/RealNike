(()=>{
 const form=document.getElementById('rn-checkout-form'),panel=document.getElementById('rn-inline-pay');if(!form||!panel)return;
 const qr=form.querySelector('[name="paymentMethod"][value="PAYOS"]'),cod=form.querySelector('[name="paymentMethod"][value="COD"]'),submit=form.querySelector('.btn-place-order');
 const status=document.getElementById('rn-inline-status'),amount=document.getElementById('rn-inline-amount'),canvas=document.getElementById('rn-inline-qr'),fallback=document.getElementById('rn-inline-fallback'),retry=document.getElementById('rn-inline-retry'),order=document.getElementById('rn-inline-order');
 let current=null,busy=false,timer,done=false,verified=false;
 const base='/api/payment/payos/checkout';
 async function request(path,options={}){const res=await fetch(base+path,{credentials:'same-origin',cache:'no-store',headers:{Accept:'application/json','X-RN-Checkout':'1'},...options});if(res.redirected||!res.ok)throw Error('Chưa thể thực hiện. Kiểm tra kết nối hoặc giao dịch đang chờ.');return res.json();}
 function lock(on){form.querySelectorAll('[name="addressId"],#voucherCode,#btnApplyVoucher,#btnCancelVoucher,.btn-select-voucher').forEach(el=>el.disabled=on);cod.disabled=busy||done;qr.disabled=busy||done;submit.disabled=on||!form.querySelector('[name="addressId"]:checked');}
 function show(d){
  if(d.state==='NONE')return;
  current=d;panel.hidden=false;qr.checked=true;lock(true);
  amount.textContent=Number(d.amount).toLocaleString('vi-VN')+' đ';
  canvas.hidden=true;fallback.hidden=true;order.hidden=true;retry.hidden=false;
  panel.classList.remove('rn-paid','rn-review');
  if(d.state==='PAID'){done=true;lock(true);clearInterval(timer);panel.classList.add('rn-paid');status.textContent='✓ Thanh toán thành công! Đơn hàng đã được tạo.';retry.hidden=true;order.href='/checkout/success/'+d.orderId;order.hidden=false;window.updateCartBadge?.();return;}
  if(d.state==='REVIEW'){done=true;lock(true);clearInterval(timer);panel.classList.add('rn-review');status.textContent='Giao dịch cần đối soát thủ công. Không chuyển tiền lần nữa. Vui lòng liên hệ cửa hàng.';retry.hidden=true;return;}
  if(d.state==='CANCELLED'){clearInterval(timer);current=null;done=false;status.textContent='Phiên thanh toán đã hủy hoặc hết hạn. Bạn có thể chọn lại phương thức.';retry.hidden=true;cod.checked=true;panel.hidden=true;lock(false);return;}
  status.textContent=d.state==='CREATING'?'Đang tạo hoặc kiểm tra phiên QR...':'Đang chờ thanh toán — quét mã bằng ứng dụng ngân hàng. Phiên QR có hiệu lực tối đa 15 phút kể từ lúc tạo link.';
  if(d.qrCode){try{window.RealNikeRenderQR(canvas,d.qrCode);canvas.hidden=false;}catch(e){status.textContent='Không thể vẽ QR. Hãy mở PayOS dự phòng.';}}
  if(d.checkoutUrl){try{const u=new URL(d.checkoutUrl);if(u.protocol==='https:'&&['pay.payos.vn','next.pay.payos.vn'].includes(u.hostname)){fallback.href=u.href;fallback.hidden=false;}}catch(e){}}
 }
 async function poll(){if(busy||done||!current)return;busy=true;cod.disabled=qr.disabled=true;try{show(await request('/'+current.code));}catch(e){status.textContent='Chưa thể kiểm tra trạng thái. Hệ thống sẽ thử lại.';}finally{busy=false;cod.disabled=qr.disabled=done;}}
 function startTimer(){clearInterval(timer);timer=setInterval(poll,5000);}
 async function prepare(){if(busy||done)return; if(!form.querySelector('[name="addressId"]:checked')){panel.hidden=false;status.textContent='Vui lòng chọn địa chỉ nhận hàng.';cod.checked=true;return;}busy=true;panel.hidden=false;status.textContent='Đang tạo mã QR...';const body=new URLSearchParams(new FormData(form));lock(true);try{show(await request('/prepare',{method:'POST',body}));startTimer();}catch(e){status.textContent=e.message;try{let a=await request('/active');if(a.state!=='NONE'){show(a);startTimer();}else{lock(false);cod.checked=true;}}catch(_){status.textContent='Chưa xác định được giao dịch. Hãy tải lại trang, không thanh toán lần nữa.';}}finally{busy=false;cod.disabled=qr.disabled=done;}}
 qr.addEventListener('change',()=>{if(qr.checked)prepare();});
 form.addEventListener('submit',e=>{if(!verified||qr.checked||current||busy||done){e.preventDefault();if(verified&&!current&&!busy&&!done&&qr.checked)prepare();}});
 retry.onclick=()=>current&&current.state==='PENDING'?poll():prepare();
 cod.addEventListener('change',async()=>{
  if(!cod.checked||!current||busy||done)return;
  busy=true;lock(true);clearInterval(timer);canvas.hidden=true;fallback.hidden=true;retry.hidden=true;
  status.textContent='Đang chuyển sang COD và xác nhận hủy phiên VietQR...';
  try{
   const result=await request('/'+current.code+'/cancel',{method:'POST'});
   show(result);
   if(result.state==='CANCELLED')return;
   if(!done){status.textContent='PayOS chưa xác nhận hủy. Vui lòng chọn COD lại sau khi kiểm tra trạng thái.';startTimer();}
  }catch(e){qr.checked=true;panel.hidden=false;status.textContent='Chưa xác nhận hủy VietQR. Không đặt đơn COD lúc này. Vui lòng chọn COD lại.';retry.hidden=false;startTimer();}
  finally{busy=false;cod.disabled=qr.disabled=done;}
 });
 // Restore an existing draft on refresh; until checked, block placing another order.
 busy=true;lock(true);request('/active').then(d=>{verified=true;if(d.state==='NONE'){lock(false);if(qr.checked)cod.checked=true;}else{show(d);startTimer();}}).catch(()=>{panel.hidden=false;status.textContent='Không kiểm tra được phiên QR. Vui lòng tải lại trang.';}).finally(()=>{busy=false;if(current||panel.hidden){cod.disabled=qr.disabled=done;}});
 window.addEventListener('pagehide',()=>clearInterval(timer),{once:true});
})();
