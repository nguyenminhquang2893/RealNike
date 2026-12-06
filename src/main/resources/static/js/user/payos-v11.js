(() => {
 const root=document.getElementById('rn-pay-wait'); if(!root)return;
 const label=document.getElementById('rn-pay-status'); let busy=false,done=false,timer;
 async function check(){if(busy||done)return;busy=true;try{
 const response=await fetch(root.dataset.statusUrl,{credentials:'same-origin',cache:'no-store',headers:{Accept:'application/json'}});
 if(!response.ok||response.redirected)throw Error('Unavailable');
 const result=await response.json();
 if(result.status==='PAID'||result.status==='FAILED'){done=true;clearInterval(timer);const qr=document.getElementById('rn-pay-embed');if(qr)qr.hidden=true;label.textContent=result.status==='PAID'?'Đã thanh toán':'Giao dịch đã kết thúc';location.replace(root.dataset.successUrl);return;}
 label.textContent='Đang chờ PayOS xác nhận thanh toán';
 }catch(e){label.textContent='Chưa thể kiểm tra trạng thái. Hệ thống sẽ thử lại.';}finally{busy=false;}}
 async function prepare(){
 if(root.dataset.payable!=='true')return;
 const message=document.getElementById('rn-pay-embed-message');
 try {
 const form=document.getElementById('rn-pay-form');
 const response=await fetch(root.dataset.prepareUrl,{method:'POST',credentials:'same-origin',cache:'no-store',body:new URLSearchParams(new FormData(form)),headers:{Accept:'application/json'}});
 if(!response.ok||response.redirected)throw Error('Prepare failed');
 const result=await response.json();
 const url=new URL(result.checkoutUrl);
 if(url.protocol!=='https:'||!['pay.payos.vn','next.pay.payos.vn'].includes(url.hostname))throw Error('Invalid checkout URL');
 if(done)return;
 if(!result.qrCode){message.textContent='Đơn hàng cũ chưa lưu dữ liệu QR. Vui lòng mở trang PayOS bên dưới.';return;}
 window.RealNikeRenderQR(document.getElementById('rn-pay-qr'),result.qrCode);
 document.getElementById('rn-pay-embed').hidden=false;
 message.textContent='Quét mã QR bằng ứng dụng ngân hàng. Kiểm tra số tiền trước khi xác nhận.';
 }catch(e){message.textContent='Chưa thể hiển thị QR. Hãy thử nút mở trang PayOS hoặc kiểm tra lại kết nối và cấu hình.';}
 }
 prepare();
 timer=setInterval(check,5000);document.getElementById('rn-pay-check').addEventListener('click',check);check();
 window.addEventListener('pagehide',()=>clearInterval(timer),{once:true});
})();