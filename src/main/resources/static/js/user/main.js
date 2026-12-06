window.RNInitNotice=function(){
  const notice=document.querySelector('.rn-home-notice'),line=notice?.querySelector('.rn-notice-line'),pause=notice?.querySelector('.rn-notice-pause');
  if(line&&!line.classList.contains('rn-running')){const original=document.createElement('div');original.className='rn-notice-copy';original.append(...line.childNodes);line.append(original);const clone=original.cloneNode(true);clone.setAttribute('aria-hidden','true');line.append(clone);line.style.setProperty('--rn-notice-min',line.parentElement.clientWidth+'px');line.style.setProperty('--rn-duration',Math.max(14,Math.max(original.scrollWidth,line.parentElement.clientWidth)/55)+'s');line.classList.add('rn-running');pause?.addEventListener('click',()=>{const stopped=notice.classList.toggle('rn-paused');pause.textContent=stopped?'▶':'Ⅱ';pause.setAttribute('aria-pressed',String(stopped));pause.setAttribute('aria-label',stopped?'Tiếp tục thông báo':'Tạm dừng thông báo');});}
};
document.addEventListener('DOMContentLoaded', async function () {
  const header=document.getElementById('main-header');
  window.addEventListener('scroll',()=>header?.classList.toggle('scrolled',window.scrollY>50),{passive:true});
  const menu=header?.querySelector('.has-mega'),toggle=menu?.querySelector('.rn-category-toggle');
  function closeMenu(){menu?.classList.remove('rn-open');toggle?.setAttribute('aria-expanded','false');}
  toggle?.addEventListener('click',e=>{e.preventDefault();toggle.setAttribute('aria-expanded',String(menu.classList.toggle('rn-open')));});
  document.addEventListener('click',e=>{if(menu&&!menu.contains(e.target))closeMenu();});document.addEventListener('keydown',e=>{if(e.key==='Escape')closeMenu();});
  const profile=header?.querySelector('.account-dropdown > a'),dropdown=header?.querySelector('.account-dropdown .dropdown-menu');profile?.addEventListener('click',e=>{e.preventDefault();dropdown?.classList.toggle('show');});document.addEventListener('click',e=>{if(!e.target.closest('.profile-dropdown-container'))dropdown?.classList.remove('show');});
  window.updateCartBadge=async()=>{try{const count=RNGuestCart.isGuest()?RNGuestCart.read().reduce((sum,i)=>sum+i.quantity,0):await fetch('/api/cart/count',{credentials:'same-origin',cache:'no-store'}).then(r=>{if(!r.ok)throw Error();return r.json();});const badge=document.querySelector('.cart-badge');if(badge){badge.textContent=count;badge.style.display=count>0?'inline-block':'none';}}catch{}};
  window.RNInitNotice();
  const params=new URLSearchParams(location.search);if(params.has('logout')||params.has('login')){RNFeedback.toast(params.has('logout')?'Bạn đã đăng xuất. Hẹn gặp lại tại RealNike!':'Chào mừng bạn trở lại RealNike!');params.delete('login');params.delete('logout');history.replaceState(null,'',location.pathname+(params.size?'?'+params.toString():'')+location.hash);}
  window.updateCartBadge();
  if(RNGuestCart.isGuest()){RNGuestCart.render();window.addEventListener('storage',e=>{if(e.key==='realnike.guest-cart.v5'){window.updateCartBadge();RNGuestCart.render();}});return;}
  const cartPage=location.pathname==='/cart',checkoutPage=location.pathname==='/checkout';
  if(checkoutPage&&RNGuestCart.read().length){location.replace('/cart?checkout=1');return;}
  const flash=document.getElementById('rn-store-flash');if(flash?.dataset.success)RNFeedback.toast(flash.dataset.success);if(flash?.dataset.error)RNFeedback.toast(flash.dataset.error,'error');
  try{const result=await RNGuestCart.sync();if(result.changed){if(result.adjusted.length){sessionStorage.setItem('rn-cart-adjusted','1');location.replace('/cart');return;}RNFeedback.toast('Đã đồng bộ giỏ hàng vào tài khoản.');await window.updateCartBadge();if(cartPage&&params.get('checkout')==='1'){location.replace('/checkout');return;}if(cartPage||checkoutPage){location.reload();return;}}
    if(cartPage&&params.get('checkout')==='1'){location.replace('/checkout');return;}
    if(sessionStorage.getItem('rn-cart-adjusted')){sessionStorage.removeItem('rn-cart-adjusted');RNFeedback.toast('Một số sản phẩm đã hết hàng hoặc được điều chỉnh theo tồn kho. Vui lòng kiểm tra giỏ hàng.','warning');}
  }catch(e){RNFeedback.toast('Chưa thể đồng bộ giỏ hàng đã lưu. Dữ liệu vẫn được giữ trên trình duyệt. Vui lòng tải lại trang để thử lại.','error');}
});
