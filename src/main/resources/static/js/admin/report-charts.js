(() => {
  'use strict';
  const ns='http://www.w3.org/2000/svg', colors=['#ec5738','#2767b1','#25966e'];
  const fmt=new Intl.NumberFormat('vi-VN',{maximumFractionDigits:0});
  const rows=(id,n)=>Array.from(document.querySelectorAll('#'+id+' tr')).filter(r=>r.cells.length>=n).map(r=>Array.from(r.cells).map(c=>c.dataset.value ?? c.textContent.trim()));
  const num=x=>Number.isFinite(Number(x))?Number(x):0;
  function node(tag,attrs={},text){const el=document.createElementNS(ns,tag);Object.entries(attrs).forEach(([k,v])=>el.setAttribute(k,String(v)));if(text!==undefined)el.textContent=text;return el;}
  function legend(el,series){const l=document.createElement('div');l.className='rn-chart-legend';series.forEach((s,i)=>{const item=document.createElement('span'),dot=document.createElement('i');dot.style.background=colors[i];item.append(dot,document.createTextNode(s.name));l.append(item);});el.append(l);}
  function draw(id,data,series,kind='bar',money=false){
    const el=document.getElementById(id);if(!el)return;el.replaceChildren();legend(el,series);
    if(!data.length){const p=document.createElement('p');p.className='rn-chart-empty';p.textContent='Chưa có dữ liệu trong khoảng thời gian này.';el.append(p);return;}
    const w=760,h=300,left=85,right=20,top=18,bottom=55,pw=w-left-right,ph=h-top-bottom;
    const svg=node('svg',{viewBox:`0 0 ${w} ${h}`,'aria-hidden':'true'});el.append(svg);
    const values=data.flatMap(d=>series.map(s=>num(d[s.index]))), hi=Math.max(0,...values),lo=Math.min(0,...values), raw=(hi-lo)||1, power=10**Math.floor(Math.log10(raw/4)), step=Math.max(money?1:1,Math.ceil(raw/4/power)*power),max=Math.max(step,Math.ceil(hi/step)*step),min=Math.floor(lo/step)*step;
    const y=v=>top+(max-v)/(max-min)*ph, x=i=>left+(i+.5)*pw/data.length, compact=v=>money&&Math.abs(v)>=1e6?fmt.format(v/1e6)+' tr':money&&Math.abs(v)>=1000?fmt.format(v/1000)+' k':fmt.format(v);
    for(let tick=min;tick<=max+step/100;tick+=step){svg.append(node('line',{x1:left,x2:w-right,y1:y(tick),y2:y(tick),stroke:'#e5e7eb'}),node('text',{x:left-9,y:y(tick)+4,'text-anchor':'end','font-size':12,fill:'#59616c'},compact(tick)));}
    const every=Math.max(1,Math.ceil(data.length/8));data.forEach((d,i)=>{if(i%every===0||i===data.length-1&&i%every>1)svg.append(node('text',{x:x(i),y:h-28,'text-anchor':'middle','font-size':11,fill:'#59616c'},d[0]));});
    series.forEach((s,k)=>{const color=colors[k], bw=Math.min(30,pw/data.length/(series.length+1));if(kind==='line'){const points=data.map((d,i)=>`${x(i)},${y(num(d[s.index]))}`).join(' ');svg.append(node('polyline',{points,fill:'none',stroke:color,'stroke-width':2.5,'stroke-linejoin':'round'}));}data.forEach((d,i)=>{const v=num(d[s.index]);const shape=kind==='line'?node('circle',{cx:x(i),cy:y(v),r:4,fill:color}):node('rect',{x:x(i)+(k-(series.length-1)/2)*bw-bw*.46,y:Math.min(y(v),y(0)),width:bw*.92,height:Math.max(1,Math.abs(y(v)-y(0))),rx:2,fill:color});shape.append(node('title',{},`${d[0]} · ${s.name}: ${fmt.format(v)}${money?' đ':''}`));svg.append(shape);});});
  }
  function horizontal(id,data,series){const el=document.getElementById(id);if(!el)return;el.replaceChildren();legend(el,series);if(!data.length){const p=document.createElement('p');p.className='rn-chart-empty';p.textContent='Chưa có dữ liệu.';el.append(p);return;}
    const w=850,left=250,right=65,top=10,rowH=series.length*24+25,h=top+data.length*rowH+12,pw=w-left-right,max=Math.max(1,...data.flatMap(d=>series.map(s=>num(d[s.index]))));const svg=node('svg',{viewBox:`0 0 ${w} ${h}`,'aria-hidden':'true'});el.append(svg);
    data.forEach((d,i)=>{const y=top+i*rowH;const label=node('text',{x:8,y:y+15,'font-size':13,fill:'#272b30'},d[0].length>31?d[0].slice(0,30)+'…':d[0]);label.append(node('title',{},d[0]));svg.append(label);series.forEach((s,k)=>{const v=num(d[s.index]),yy=y+k*24,ww=pw*v/max;const bar=node('rect',{x:left,y:yy,width:Math.max(0,ww),height:16,rx:3,fill:colors[k]});bar.append(node('title',{},`${d[0]} · ${s.name}: ${fmt.format(v)}`));svg.append(bar,node('text',{x:left+ww+6,y:yy+13,'font-size':12,fill:'#272b30'},fmt.format(v)));});});
  }
  const trends=rows('rn-trend-data',4);draw('rn-revenue-chart',trends,[{name:'Doanh thu (VNĐ)',index:1}],'line',true);draw('rn-actions-chart',trends,[{name:'Tài khoản mới',index:2},{name:'Lượt thêm giỏ',index:3}]);horizontal('rn-cart-chart',rows('rn-cart-data',6).slice(0,8),[{name:'SL thêm giỏ',index:2},{name:'SL đã giao',index:3}]);horizontal('rn-best-chart',rows('rn-best-data',2),[{name:'SL đã giao',index:1}]);
  const printButton = document.getElementById('rn-export-pdf');
  let detailsState = [];
  window.addEventListener('beforeprint', () => {
    detailsState = Array.from(document.querySelectorAll('.rn-report details')).map(el => [el, el.open]);
    detailsState.forEach(([el]) => { el.open = true; });
    document.body.classList.add('rn-print-report');
  });
  window.addEventListener('afterprint', () => {
    detailsState.forEach(([el, open]) => { el.open = open; });
    document.body.classList.remove('rn-print-report');
  });
  if (printButton) printButton.addEventListener('click', () => window.print());
})();
