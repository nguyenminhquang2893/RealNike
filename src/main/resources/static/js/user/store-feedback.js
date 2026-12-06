(() => {
  function toast(message, type = 'success', href) {
    let host = document.getElementById('rn-toast-host');
    if (!host) { host = document.createElement('div'); host.id='rn-toast-host'; host.setAttribute('aria-live','polite'); document.body.append(host); }
    const card=document.createElement('div'); card.className='rn-toast rn-toast--'+type;
    const icon=document.createElement('span'); icon.className='rn-toast-icon'; icon.textContent=type==='success'?'✓':type==='error'?'!':'i';
    const content=document.createElement('div'); const title=document.createElement('strong'); title.textContent=({success:'Thành công',error:'Không thể thực hiện',warning:'Lưu ý',info:'RealNike'})[type]||'RealNike';
    const text=document.createElement('p'); text.textContent=String(message||'Vui lòng thử lại.'); content.append(title,text);
    if(href==='/cart'){const link=document.createElement('a');link.href=href;link.textContent='Xem giỏ hàng →';content.append(link);}
    const close=document.createElement('button');close.type='button';close.textContent='×';close.setAttribute('aria-label','Đóng thông báo');close.onclick=()=>card.remove();card.append(icon,content,close);host.append(card);
    setTimeout(()=>card.remove(),6500);
  }
  function confirmAction(message) { return new Promise(resolve=>{
    const dialog=document.createElement('dialog');dialog.className='rn-confirm-dialog';
    const title=document.createElement('h3');title.textContent='Xác nhận thao tác';
    const body=document.createElement('p');body.textContent=message;
    const actions=document.createElement('div');actions.className='rn-confirm-actions';
    const cancel=document.createElement('button');cancel.textContent='Quay lại';cancel.type='button';cancel.onclick=()=>dialog.close('cancel');
    const ok=document.createElement('button');ok.textContent='Xác nhận';ok.type='button';ok.className='rn-confirm-primary';ok.onclick=()=>dialog.close('ok');actions.append(cancel,ok);dialog.append(title,body,actions);document.body.append(dialog);
    dialog.addEventListener('close',()=>{const result=dialog.returnValue==='ok';dialog.remove();resolve(result);},{once:true});dialog.showModal();cancel.focus();
  }); }
  window.RNFeedback={toast,confirm:confirmAction};
})();
