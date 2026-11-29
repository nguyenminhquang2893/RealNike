document.addEventListener('DOMContentLoaded', function() {
    const modal = document.getElementById('productModal');
    const form = document.getElementById('productForm');
    const closeBtns = document.querySelectorAll('.close-modal, .close-modal-btn');
    const modalTitle = document.getElementById('modalTitle');

    // Mở modal Thêm
    document.getElementById('btnAddProduct').addEventListener('click', () => {
        form.reset();
        document.getElementById('prodId').value = '';
        $('#productCategory').val(null).trigger('change');

        document.getElementById('prodStatus').value = 'ACTIVE';

        modalTitle.textContent = 'Thêm Sản Phẩm Mới';
        modal.style.display = 'flex';
    });

    // Mở modal Sửa
    document.querySelectorAll('.edit-btn').forEach(btn => {
        btn.addEventListener('click', function() {
            document.getElementById('prodId').value = this.dataset.id || '';
            document.getElementById('prodName').value = this.dataset.name || '';
            document.getElementById('prodBrand').value = this.dataset.brand || '';
            document.getElementById('prodMaterial').value = this.dataset.material || '';
            document.getElementById('prodDesc').value = this.dataset.description || '';

            if(this.dataset.gender) {
                document.getElementById('prodGender').value = this.dataset.gender;
            }

            document.getElementById('prodStatus').value = this.dataset.status || 'ACTIVE';

            // ĐỔ DỮ LIỆU VÀ UPDATE UI CHO SELECT2 (Sửa lại ID cho đúng)
            const categoryId = this.getAttribute('data-category');

            if (categoryId && $('#productCategory option[value="' + categoryId + '"]').length > 0) {
                $('#productCategory').val(categoryId).trigger('change');
            } else {
                $('#productCategory').val('').trigger('change');
            }

            modalTitle.textContent = 'Cập Nhật Sản Phẩm';
            modal.style.display = 'flex';
        });
    });

    // Đóng Modal
    closeBtns.forEach(btn => {
        btn.addEventListener('click', () => modal.style.display = 'none');
    });

    window.addEventListener('click', (e) => {
        if (e.target === modal) modal.style.display = 'none';
    });

    // Xác nhận xóa
    document.querySelectorAll('.form-delete').forEach(form => {
        form.addEventListener('submit', function(e) {
            if (!confirm('Bạn có chắc chắn muốn xóa sản phẩm này? Các biến thể liên quan cũng sẽ bị xóa!')) {
                e.preventDefault();
            }
        });
    });
});


let searchTimeout;


document.querySelectorAll('input.search-input').forEach(input => {
    input.addEventListener('input', function(e) {

        clearTimeout(searchTimeout);


        searchTimeout = setTimeout(() => {

            if (this.value === '') {
                this.closest('form').submit();
            }
        }, 300);
    });
});
// Khởi tạo Select2
$(document).ready(function() {
    $('.select-search').select2({
        placeholder: "-- Tìm kiếm danh mục --",
        allowClear: true,
        width: '100%',
        dropdownParent: $('#productModal')
    });
});
 document.addEventListener('DOMContentLoaded', () => {
 const form = document.getElementById('productForm');
 const colors = document.getElementById('rnColors'), sizes = document.getElementById('rnSizes');
 const images = document.getElementById('rnColorImages'), rows = document.getElementById('rnVariantRows');
 const selected = el => [...el.querySelectorAll('input:checked')];
 const make = (tag, text) => { const e = document.createElement(tag); if(text) e.textContent=text; return e; };
 function render() {
   const cs=selected(colors), zs=selected(sizes), ids=new Set(cs.map(c=>c.value));
   [...images.children].forEach(e=>{if(!ids.has(e.dataset.color)) e.remove();});
   cs.forEach(c=>{
     if([...images.children].some(e=>e.dataset.color===c.value)) return;
     const panel=make('div'); panel.dataset.color=c.value; panel.className='rn-image-panel';
     panel.append(make('strong','Ảnh màu '+c.dataset.label+' (ảnh đầu tiên dùng cho AI khi chưa có ảnh)'));
     const input=make('input'); input.type='file'; input.multiple=true; input.accept='image/jpeg,image/png'; input.name='images_'+c.value; input.required=!document.getElementById('prodId').value; input.className='rn-file-store';
     const picker=make('input'); picker.type='file'; picker.multiple=true; picker.accept=input.accept; picker.hidden=true;
     const add=make('button','+ Thêm hình ảnh'); add.type='button'; add.className='rn-add-images';
     const count=make('span','Chưa chọn ảnh'); count.className='rn-image-count';
     const preview=make('div'); preview.className='rn-previews';
     let files=[];
     function sync(){
       const dt=new DataTransfer(); files.forEach(f=>dt.items.add(f)); input.files=dt.files;
       count.textContent=files.length+' ảnh đã chọn'; preview.replaceChildren();
       files.forEach((f,i)=>{
         const tile=make('div'); tile.className='rn-image-tile';
         const img=make('img'); const url=URL.createObjectURL(f); img.onload=()=>URL.revokeObjectURL(url); img.onerror=()=>URL.revokeObjectURL(url); img.src=url; img.alt=f.name;
         const remove=make('button','×'); remove.type='button'; remove.className='rn-remove-image'; remove.setAttribute('aria-label','Xóa '+f.name); remove.addEventListener('click',()=>{files.splice(i,1);sync();});
         const primary=make('button',i===0?'Ảnh đầu tiên':'Đặt đầu tiên'); primary.type='button'; primary.className='rn-first-image'; primary.disabled=i===0; primary.addEventListener('click',()=>{files.unshift(files.splice(i,1)[0]);sync();});
         tile.append(img,remove,primary); preview.append(tile);
       });
     }
     add.addEventListener('click',()=>picker.click());
     picker.addEventListener('change',()=>{
       for(const f of picker.files){
         if(!['image/jpeg','image/png'].includes(f.type)||f.size>5*1024*1024){alert('Chỉ chọn ảnh JPEG/PNG tối đa 5 MB: '+f.name);continue;}
         if(!files.some(x=>x.name===f.name&&x.size===f.size&&x.lastModified===f.lastModified)) files.push(f);
       }
       picker.value='';sync();
     });
     input.addEventListener('invalid',()=>add.focus());
     panel.append(input,picker,add,count,preview); images.append(panel);
   });
   const old=new Map([...rows.querySelectorAll('input')].map(e=>[e.name,e.value])); rows.replaceChildren();
   cs.forEach(c=>zs.forEach(z=>{
     const row=make('div'); row.className='rn-variant-row'; row.append(make('strong',c.dataset.label+' / '+z.dataset.label));
     [['price','Giá bán (₫)',1],['stock','Tồn kho',0]].forEach(([key,label,min])=>{const l=make('label',label); const input=make('input'); input.type='number'; input.min=min; input.step='1'; input.required=true; input.name=key+'_'+c.value+'_'+z.value; input.value=old.get(input.name)??(key==='stock'?'0':''); l.append(input); row.append(l);}); rows.append(row);
   }));
 }
 colors.addEventListener('change',render); sizes.addEventListener('change',render);
 function reset(){[...colors.querySelectorAll('input'),...sizes.querySelectorAll('input')].forEach(e=>e.checked=false); images.replaceChildren(); rows.replaceChildren();}
 document.getElementById('btnAddProduct').addEventListener('click',()=>{reset();document.getElementById('rnVariantHint').textContent='Chọn màu, size và ảnh cho từng màu.';});
 document.querySelectorAll('.edit-btn').forEach(b=>b.addEventListener('click',()=>{reset();document.getElementById('rnVariantHint').textContent='Tùy chọn: thêm biến thể hoặc ảnh. Biến thể đã có giữ nguyên giá và tồn kho; chỉnh sửa tại trang quản lý biến thể.';}));
 form.addEventListener('submit',e=>{const c=selected(colors).length,z=selected(sizes).length; if((!document.getElementById('prodId').value||c||z)&&(!c||!z||c*z>100)){e.preventDefault();alert('Chọn màu và size (tối đa 100 biến thể).');}});
 });
