/* Progressive enhancement for public catalog GET navigation. Keep the shared shell/chat alive. */
(() => {
  const main=document.getElementById('rn-page-content'); if(!main || !window.fetch || !window.history.pushState) return;
  const allowed=u=>u.origin===location.origin && /^\/(?:category\/\d+|search|promotions(?:\/\d+)?|about)?\/?$/.test(u.pathname) && !u.searchParams.has('login') && !u.searchParams.has('logout');
  if(!allowed(new URL(location.href)))return;
  let current=location.href, active=null;
  const pageLinks=doc=>{const start=doc.querySelector('meta[name="rn-page-css-start"]'),end=doc.querySelector('meta[name="rn-page-css-end"]');if(!start||!end)throw Error('Layout');const links=[];for(let n=start.nextElementSibling;n&&n!==end;n=n.nextElementSibling){if(n.matches('link[rel="stylesheet"]'))links.push(n);else throw Error('Unsupported stylesheet');}return links;};
  function setBusy(b){main.setAttribute('aria-busy',String(b));document.documentElement.classList.toggle('rn-navigating',b);}
  async function navigate(url,pop=false){
    if(active)active.abort();const controller=new AbortController();active=controller;setBusy(true);const added=[];
    try{
      const response=await fetch(url.href,{credentials:'same-origin',cache:'no-store',signal:controller.signal,headers:{Accept:'text/html'}});
      const final=new URL(response.url);if(!response.ok||!allowed(final)||!response.headers.get('content-type')?.includes('text/html'))throw Error('Unsupported response');
      const next=new DOMParser().parseFromString(await response.text(),'text/html');const content=next.getElementById('rn-page-content');
      if(!content||content.querySelector('script')||next.getElementById('rn-chat')?.dataset.chatOwner!==document.getElementById('rn-chat')?.dataset.chatOwner)throw Error('Session or layout changed');
      const old=pageLinks(document), incoming=pageLinks(next), end=document.querySelector('meta[name="rn-page-css-end"]');
      // Load new styles before replacing content. Existing styles remain until commit.
      const wanted=[];const jobs=[];
      for(const link of incoming){const href=new URL(link.getAttribute('href'),final.href).href;const existing=old.find(x=>x.href===href);if(existing){wanted.push(existing);continue;}
        const node=document.createElement('link');node.rel='stylesheet';node.href=href;node.media='not all';added.push(node);wanted.push(node);controller.signal.addEventListener('abort',()=>node.remove(),{once:true});
        jobs.push(new Promise((resolve,reject)=>{node.onload=resolve;node.onerror=reject;controller.signal.addEventListener('abort',reject,{once:true});}));end.before(node);
      }
      await Promise.all(jobs);if(controller.signal.aborted)return;
      document.dispatchEvent(new Event('rn:before-navigation'));
      old.filter(x=>!wanted.includes(x)).forEach(x=>x.remove());wanted.forEach(x=>{x.media='all';end.before(x);});
      main.replaceChildren(...Array.from(content.childNodes).map(n=>document.importNode(n,true)));
      document.title=next.title;
      const search=document.querySelector('.luxury-search input[name="kw"]');if(search)search.value=next.querySelector('.luxury-search input[name="kw"]')?.value||'';
      if(document.activeElement instanceof HTMLElement)document.activeElement.blur();document.querySelector('.has-mega')?.classList.remove('rn-open');document.querySelector('.rn-category-toggle')?.setAttribute('aria-expanded','false');
      document.querySelector('.account-dropdown .dropdown-menu')?.classList.remove('show');
      if(!pop){history.replaceState({...history.state,rnScroll:window.scrollY},'',current);history.pushState({rnScroll:0},'',final.href);}else if(final.href!==location.href)history.replaceState(history.state,'',final.href);
      current=final.href;window.RNInitNotice?.();document.dispatchEvent(new Event('rn:page-ready'));window.updateCartBadge?.();
      main.setAttribute('tabindex','-1');main.focus({preventScroll:true});window.scrollTo(0,pop?(history.state?.rnScroll||0):0);
    }catch(e){if(!controller.signal.aborted)location.assign(url.href);}
    finally{if(controller.signal.aborted)added.forEach(n=>n.remove());if(active===controller){active=null;setBusy(false);}}
  }
  document.addEventListener('click',e=>{if(e.defaultPrevented||e.button!==0||e.ctrlKey||e.metaKey||e.shiftKey||e.altKey)return;const a=e.target.closest('a[href]');if(!a||a.hasAttribute('download')||(a.target&&a.target!=='_self')||a.classList.contains('rn-category-toggle')||a.rel.split(/\s+/).includes('external'))return;const url=new URL(a.href);if(!allowed(url)||url.hash||url.href===location.href)return;e.preventDefault();navigate(url);});
  document.addEventListener('submit',e=>{const f=e.target;if(e.defaultPrevented||!(f instanceof HTMLFormElement)||f.method.toLowerCase()!=='get'||!f.matches('.luxury-search, .sidebar-filter form'))return;const url=new URL(f.action);if(!allowed(url)||f.target&&f.target!=='_self')return;url.search=new URLSearchParams(new FormData(f)).toString();e.preventDefault();navigate(url);});
  window.addEventListener('popstate',()=>{const url=new URL(location.href);if(!allowed(url)){location.reload();return;}navigate(url,true);});
  history.scrollRestoration='manual';
  history.replaceState({...history.state,rnScroll:window.scrollY},'',location.href);
})();
