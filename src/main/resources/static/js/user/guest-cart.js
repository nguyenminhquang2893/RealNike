(() => {
  const KEY='realnike.guest-cart.v5', BATCH=KEY+'.batch';
  const isGuest=()=>document.getElementById('main-header')?.dataset.authenticated!=='true';
  const money=n=>new Intl.NumberFormat('vi-VN').format(n)+'đ';
  const read=()=>{try{const data=JSON.parse(localStorage.getItem(KEY)||'[]');return Array.isArray(data)?data.filter(i=>Number.isSafeInteger(i.productVariantId)&&i.productVariantId>0&&Number.isInteger(i.quantity)&&i.quantity>0&&i.quantity<=999).slice(0,100):[];}catch{return [];}};
  const write=items=>{localStorage.setItem(KEY,JSON.stringify(items));localStorage.removeItem(BATCH);};
  async function post(path,body){const response=await fetch('/api/cart/guest/'+path,{method:'POST',credentials:'same-origin',headers:{'Content-Type':'application/json','Accept':'application/json'},body:JSON.stringify(body)});if(!response.ok||response.redirected)throw new Error('Không thể cập nhật giỏ hàng. Vui lòng thử lại.');return response;}
  async function quote(items){return (await post('quote',items)).json();}
  async function add(item){const items=read(), existing=items.find(i=>i.productVariantId===item.productVariantId);const quantity=(existing?.quantity||0)+item.quantity;
    if(quantity>999||(!existing&&items.length>=100))throw new Error('Giỏ hàng đã đạt giới hạn.');
    const [product]=await quote([{productVariantId:item.productVariantId,quantity}]);if(!product)throw new Error('Sản phẩm không còn kinh doanh.');if(quantity>product.maxStock)throw new Error('Số lượng tồn kho không đủ.');
    if(existing)existing.quantity=quantity;else items.push({...item,quantity});write(items);post('track',item).catch(()=>{});return new Response('Đã thêm vào giỏ hàng.');
  }
  let syncing;
  async function sync(){if(isGuest()||!read().length)return {changed:false,adjusted:[]};if(syncing)return syncing;
    syncing=(async()=>{const items=read();let batchId=localStorage.getItem(BATCH);if(!batchId){batchId=globalThis.crypto?.randomUUID?.()||Date.now()+'-'+Math.random().toString(36).slice(2);localStorage.setItem(BATCH,batchId);}
      const result=await (await post('import',{batchId,items})).json();if(JSON.stringify(read())===JSON.stringify(items)){localStorage.removeItem(KEY);localStorage.removeItem(BATCH);}
      return {changed:true,adjusted:result.adjusted||[]};})();try{return await syncing;}finally{syncing=null;}}
  const el=(tag,text,cls)=>{const node=document.createElement(tag);if(text!==undefined)node.textContent=text;if(cls)node.className=cls;return node;};
  async function render(){const host=document.getElementById('rn-guest-cart');if(!host)return;const items=read();host.replaceChildren();if(!items.length){const p=el('p','Giỏ hàng trống. ');const a=el('a','Tiếp tục mua sắm','empty-cart-link');a.href='/';p.append(a);host.append(p);return;}
    host.append(el('p','Giỏ hàng của bạn được lưu trên trình duyệt.','rn-guest-hint'));
    let products;try{products=await quote(items);}catch(e){host.append(el('p',e.message));const retry=el('button','Thử lại','rn-guest-button');retry.onclick=render;host.append(retry);return;}
    const list=el('div',undefined,'rn-guest-list');let total=0,blocked=false;
    for(const item of items){const product=products.find(p=>p.variantId===item.productVariantId);const row=el('article',undefined,'rn-guest-row');
      const img=el('img');img.src=product?.imageUrl||'/images/default.jpg';img.alt=product?.productName||'';row.append(img);
      const info=el('div',undefined,'rn-guest-info');const name=el(product?'a':'strong',product?.productName||'Sản phẩm không còn kinh doanh');if(product)name.href='/product/'+product.productId;info.append(name);
      if(product){info.append(el('p',product.colorName+' · '+product.sizeName),el('strong',money(product.price)));if(product.maxStock<item.quantity){blocked=true;info.append(el('p','Chỉ còn '+product.maxStock+' sản phẩm. Vui lòng điều chỉnh số lượng.','rn-guest-warning'));}total+=Number(product.price)*item.quantity;}else{blocked=true;info.append(el('p','Vui lòng xóa khỏi giỏ hàng.','rn-guest-warning'));}row.append(info);
      if(product){const qty=el('div',undefined,'rn-guest-qty');const minus=el('button','−');minus.disabled=item.quantity<=1;const plus=el('button','+');plus.disabled=item.quantity>=Math.min(999,product.maxStock);const change=delta=>{try{write(read().map(i=>i.productVariantId===item.productVariantId?{...i,quantity:Math.max(1,i.quantity+delta)}:i));window.updateCartBadge?.();render();}catch{RNFeedback.toast('Không thể lưu giỏ hàng trên trình duyệt.','error');}};minus.onclick=()=>change(-1);plus.onclick=()=>change(1);qty.append(minus,el('span',String(item.quantity)),plus);row.append(qty);}
      const remove=el('button','Xóa','rn-guest-remove');remove.onclick=async()=>{if(!await RNFeedback.confirm('Xóa sản phẩm này khỏi giỏ hàng?'))return;try{write(read().filter(i=>i.productVariantId!==item.productVariantId));window.updateCartBadge?.();RNFeedback.toast('Đã xóa sản phẩm khỏi giỏ hàng.');render();}catch{RNFeedback.toast('Không thể lưu giỏ hàng.','error');}};row.append(remove);list.append(row);}
    host.append(list);const summary=el('div',undefined,'cart-summary');const line=el('div',undefined,'summary-line');line.append(el('span','Tạm tính'),el('strong',money(total)));summary.append(line,el('p','Đăng nhập ở bước thanh toán để sử dụng voucher và theo dõi đơn hàng.','summary-note'));
    const checkout=el('a','ĐẾN TRANG THANH TOÁN','luxury-btn');checkout.href='/checkout';if(blocked){checkout.removeAttribute('href');checkout.setAttribute('aria-disabled','true');checkout.classList.add('rn-disabled');}summary.append(checkout);host.append(summary);
  }
  window.RNGuestCart={isGuest,read,add,sync,render};
})();
