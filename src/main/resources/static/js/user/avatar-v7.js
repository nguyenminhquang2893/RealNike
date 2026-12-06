(() => {
  function fallback(img) { const src=img.dataset.avatarFallback; if(src && img.getAttribute('src')!==src) img.src=src; }
  document.querySelectorAll('img[data-avatar-fallback]').forEach(img=>{img.addEventListener('error',()=>fallback(img));if(img.complete&&!img.naturalWidth)fallback(img);});
  const form=document.getElementById('rn-avatar-form'), file=document.getElementById('avatarFile'), preview=document.getElementById('avatarPreview');
  if(!form||!file||!preview)return;
  const saved=preview.src;let objectUrl;
  file.addEventListener('change',()=>{
    if(objectUrl)URL.revokeObjectURL(objectUrl);objectUrl=null;
    const f=file.files[0];
    if(!f){preview.src=saved;return;}
    if(!['image/jpeg','image/png'].includes(f.type)||f.size>2*1024*1024){file.value='';preview.src=saved;window.RNFeedback?.toast('Chọn ảnh JPG hoặc PNG, tối đa 2 MB.','warning');return;}
    objectUrl=URL.createObjectURL(f);preview.src=objectUrl;
  });
  form.addEventListener('submit',()=>{document.getElementById('rn-avatar-save').disabled=true;});
})();
