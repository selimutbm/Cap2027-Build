/* Only the handle owns vertical sheet drags. Horizontally scrollable charts
   retain their native scrolling, including WebView momentum and tap cancellation. */
const CapGestures=(()=>{
function install({stage,dialog,ui,section,go,prepare,commit,position,rest,reduced}){
 const topics=['weight','habits','screen','month'];
 const track=stage.querySelector('#pager-track'),sections=document.querySelector('#sections');
 const panels=new Map();
 const primary={home:['','goals'],goals:['home','weight'],settings:['home','']};
 let page=null,frame=0,warm=0,animation=null,indicatorAnimation=null,blockClick=false;
 const transform=x=>'translate3d('+x+'px,0,0)';
 function panelFor(topic){
   if(!panels.has(topic))panels.set(topic,prepare(topic));
   return panels.get(topic);
 }
 function cancelWarm(){
   if(warm){if(window.cancelIdleCallback)cancelIdleCallback(warm);else clearTimeout(warm);warm=0;}
 }
 function reset(){
   cancelAnimationFrame(frame);frame=0;
   if(animation){animation.onfinish=null;animation.cancel();animation=null;}
   if(indicatorAnimation){indicatorAnimation.cancel();indicatorAnimation=null;}
   if(page?.cursor&&!page.primary)page.cursor.style.transform='translateX('+page.index*100+'%)';
   for(const panel of panels.values())if(panel.el.classList.contains('neighbor'))panel.el.remove();
   if(page)queueMicrotask(rest);
   page=null;track.style.opacity='';track.style.transform='';stage.style.minHeight='';stage.classList.remove('paging');sections.classList.remove('paging');
 }
 function invalidate(){
   reset();cancelWarm();panels.clear();
   const index=topics.indexOf(ui.page);
   stage.toggleAttribute('data-tracking',index>=0);
   stage.toggleAttribute('data-primary',!!primary[ui.page]);
   if(index<0)return;
   const warmPages=()=>{warm=0;
     for(const neighbor of [topics[index-1],topics[index+1]])if(neighbor)panelFor(neighbor);
   };
   warm=window.requestIdleCallback?requestIdleCallback(warmPages,{timeout:160}):setTimeout(warmPages,0);
 }
 function paint(){
   frame=0;if(!page)return;
   if(page.inDetail||page.primary){
      track.style.transform=transform(page.offset);
      track.style.opacity=String(1-Math.abs(page.offset/page.width)*.8);
      return;
   }
   track.style.transform=transform(page.offset);
   page.cursor.style.transform='translateX('+((page.index-page.offset/page.width)*100)+'%)';
 }
 stage.addEventListener('pointerdown',e=>{
   if(!e.isPrimary||e.button!==0)return;
   blockClick=false;
   const index=topics.indexOf(ui.page);
   if(page||(index<0&&!primary[ui.page])||dialog.open||e.clientX<25||e.clientX>innerWidth-25||
     e.target.closest('.date-pager,.week-chart,#weight-plot,input,textarea,select,[contenteditable],.segments'))return;
   page={primary:primary[ui.page],inDetail:ui.page==='screen'&&ui.smTab&&ui.smTab!=='overview',id:e.pointerId,x:e.clientX,y:e.clientY,index,width:track.clientWidth,offset:0,
         lastX:e.clientX,lastTime:e.timeStamp,velocity:0,cursor:sections.querySelector('.tab-cursor')};
 });
 function mount(index){
   if(page.primary)return;
   const visible=stage.closest('#scroll').getBoundingClientRect().bottom-stage.getBoundingClientRect().top;
   stage.style.minHeight=Math.max(0,visible)+'px';
   // Only horizontal drags need neighbors. At the bottom, minHeight plus
   // the wrap padding otherwise creates transient extra vertical scroll.
   for(const step of [-1,1]){
     if(page.inDetail)continue;
     const dest=topics[index+step];if(!dest)continue;
     const p=panelFor(dest);p.el.style.left=(100*step)+'%';p.el.style.top=position(dest)+'px';
     track.append(p.el);
   }
   stage.classList.add('paging');sections.classList.add('paging');
 }
 stage.addEventListener('pointermove',e=>{
   if(page?.id!==e.pointerId)return;
   const dx=e.clientX-page.x,dy=e.clientY-page.y;
   if(!page.active){
     if(Math.abs(dy)>7&&Math.abs(dy)>Math.abs(dx)){reset();return;}
     if(Math.abs(dx)<6||Math.abs(dx)<Math.abs(dy)*1.25)return;
     page.active=true;mount(page.index);stage.setPointerCapture(e.pointerId);
   }
   if(e.timeStamp>page.lastTime){
     const velocity=(e.clientX-page.lastX)/(e.timeStamp-page.lastTime);
     page.velocity=.35*page.velocity+.65*velocity;page.lastX=e.clientX;page.lastTime=e.timeStamp;
   }
   const bounded=Math.max(-page.width,Math.min(page.width,dx));
   page.offset=page.primary?bounded*(page.primary[dx>0?0:1] ? .60 : .10):page.inDetail?(bounded>0?bounded*.72:bounded*.10):topics[page.index-Math.sign(dx)]?bounded:bounded*.14;
   if(!frame)frame=requestAnimationFrame(paint);
 });
 function settle(e){
   if(page?.id!==e.pointerId)return;
   if(!page.active){reset();return;}
   cancelAnimationFrame(frame);paint();
   const {width,index,offset,cursor}=page,dir=Math.sign(offset),dest=topics[index-dir];
   const speed=e.timeStamp-page.lastTime>100?0:page.velocity*dir;
   const advance=e.type==='pointerup'&&dest&&(Math.abs(offset)>width*.30||Math.abs(offset)>25&&speed>.48);
   if(page.inDetail||page.primary){
     const next=page.primary?page.primary[dir>0?0:1]:dir>0?'overview':'';
     const leave=next&&e.type==='pointerup'&&(Math.abs(offset)>width*.19||Math.abs(offset)>18&&speed>.48);
     page.id=null;blockClick=true;
     animation=track.animate([{transform:transform(offset),opacity:track.style.opacity},{transform:transform(leave?dir*width:0),opacity:leave?0:1}],
       {duration:reduced()?0:leave?160:210,easing:'cubic-bezier(.2,.76,.22,1)'});
     animation.onfinish=()=>{reset();if(leave){if(next==='overview')section(next);else go(next);}};
     return;
   }
   const end=advance?dir*width:0;
   blockClick=true;page.id=null;
   const duration=reduced()?0:Math.max(95,Math.min(230,Math.abs(end-offset)/Math.max(1.5,speed)));
   const options={duration,easing:'cubic-bezier(.19,.75,.24,1)',fill:'forwards'};
   animation=track.animate([{transform:track.style.transform},{transform:transform(end)}],options);
   indicatorAnimation=cursor.animate([{transform:cursor.style.transform},{transform:'translateX('+((advance?index-dir:index)*100)+'%)'}],options);
   animation.onfinish=()=>{
     const selected=advance?panels.get(dest):null;
     if(selected)panels.delete(dest);
     reset();
     if(selected)commit(dest,selected);
   };
 }
 stage.addEventListener('pointerup',settle);stage.addEventListener('pointercancel',settle);
 stage.addEventListener('click',e=>{if(blockClick&&e.detail){blockClick=false;e.stopImmediatePropagation();e.preventDefault();}},true);
 return {invalidate,busy:()=>!!page};
}
function sheetMotion(dialog,shade,back,reduced){
 const handle=dialog.querySelector('.handle');
 let slide=null,fade=null,drag=null,closing=false,suppressTap=false;
 const transform=y=>'translate3d(0,'+y+'px,0)';
 function stop(){
   if(slide){slide.onfinish=null;slide.cancel();slide=null;}
   if(fade){fade.cancel();fade=null;}
 }
 function sample(){
   const t=getComputedStyle(dialog).transform;
   return {y:t==='none'?0:new DOMMatrixReadOnly(t).m42,opacity:Number(getComputedStyle(shade).opacity)};
 }
 function place(y,opacity){
   dialog.style.transform=transform(y);shade.style.opacity=opacity;
 }
 function move(from,to,opacity,duration,done){
   stop();place(to,opacity);
   if(reduced()||duration===0){done?.();return;}
   const timing={duration,easing:to===0?'cubic-bezier(.19,.85,.23,1.035)':'cubic-bezier(.4,0,.7,.5)'};
   slide=dialog.animate([{transform:transform(from.y)},{transform:transform(to)}],timing);
   fade=shade.animate([{opacity:from.opacity},{opacity}],timing);
   slide.onfinish=()=>{stop();done?.();};
 }
 function show(fresh){
   const from=fresh?{y:dialog.offsetHeight+12,opacity:0}:sample();
   closing=false;drag=null;shade.hidden=false;
   if(fresh||from.y>0||slide)move(from,0,1,fresh?305:235);
   else place(0,1);
 }
 function close(immediate,finish){
   if(closing&&!immediate)return;
   const from=sample();drag=null;closing=true;
   const end=Math.max(from.y,innerHeight-dialog.getBoundingClientRect().top+from.y+2);
   function hide(){finish();shade.hidden=true;dialog.style.removeProperty('transform');closing=false;}
   move(from,end,0,immediate?0:Math.max(95,Math.min(220,(end-from.y)*.65)),hide);
 }
 handle.addEventListener('pointerdown',e=>{
   if(closing||!e.isPrimary||e.button!==0)return;
   const from=sample();stop();place(from.y,from.opacity);suppressTap=false;
   drag={id:e.pointerId,start:e.clientY,from,dy:0,height:dialog.offsetHeight,time:e.timeStamp};
   handle.setPointerCapture(e.pointerId);
 });
 handle.addEventListener('pointermove',e=>{
   if(drag?.id!==e.pointerId)return;
   const dy=e.clientY-drag.start;drag.dy=dy;
   if(Math.abs(dy)>6)suppressTap=true;
   const y=drag.from.y+dy<0?0:drag.from.y+dy;
   place(y,Math.min(1,Math.max(0,drag.from.opacity-(y-drag.from.y)/drag.height)));
 });
 function release(e){
   if(drag?.id!==e.pointerId)return;
   const {dy,height,time}=drag;drag=null;
   if(e.type==='pointerup'&&(dy>Math.min(145,height*.35)||dy>44&&dy/Math.max(1,e.timeStamp-time)>.55)){
     suppressTap=true;back();
   }else if(suppressTap||sample().y!==0){move(sample(),0,1,170);}
 }
 handle.addEventListener('pointerup',release);handle.addEventListener('pointercancel',release);
 handle.addEventListener('click',e=>{
   if(closing||(suppressTap&&e.detail)){e.preventDefault();e.stopImmediatePropagation();}
   suppressTap=false;
 });
 return {show,close};
}
// The dock tracks a horizontal drag without navigating while the finger is down.
function scrub(nav,reduced){
 let drag=null,cancelClick=false;
 function reset(){
    for(const el of nav.querySelectorAll('.peek'))el.classList.remove('peek');
    nav.classList.remove('scrubbing');
    nav.style.removeProperty('--dx');drag=null;
 }
 nav.addEventListener('pointerdown',e=>{
    if(!e.isPrimary||e.button!==0)return;
    reset();cancelClick=false;
    const start=e.target.closest('button');
    if(!start)return;
    drag={id:e.pointerId,x:e.clientX,y:e.clientY,items:[...nav.querySelectorAll('button')].map(btn=>({btn,box:btn.getBoundingClientRect()}))};
 });
 nav.addEventListener('pointermove',e=>{
    if(drag?.id!==e.pointerId)return;
    const dx=e.clientX-drag.x,dy=e.clientY-drag.y;
    if(!drag.active&&Math.abs(dx)<9)return;
    if(Math.abs(dy)>58){cancelClick=true;reset();return;}
    if(!drag.active){nav.setPointerCapture(e.pointerId);drag.active=true;nav.classList.add('scrubbing');}
    const hit=drag.items.find(({box})=>e.clientX>=box.left&&e.clientX<box.right);
    if(hit!==drag.hit){
       drag.hit?.btn.classList.remove('peek');drag.hit=hit;
       hit?.btn.classList.add('peek');
    }
    const selected=drag.items.find(item=>item.btn.hasAttribute('aria-current'));
    if(selected&&hit&&!reduced())nav.style.setProperty('--dx',(hit.box.left-selected.box.left)+'px');
 });
 function finish(e){
    if(drag?.id!==e.pointerId)return;
    const button=drag.active&&Math.abs(e.clientY-drag.y)<58&&drag.items.find(({box})=>e.clientX>=box.left&&e.clientX<box.right)?.btn;
    cancelClick=!!drag.active;reset();
    if(button&&e.type==='pointerup'&&button.isConnected){
       nav.dataset.dragged='yes';
       try{button.click();}finally{delete nav.dataset.dragged;}
    }
 }
 nav.addEventListener('pointerup',finish);
 nav.addEventListener('pointercancel',finish);
 nav.addEventListener('lostpointercapture',e=>{if(e.target===nav)finish(e);});
 nav.addEventListener('click',e=>{if(cancelClick&&e.detail){cancelClick=false;e.stopImmediatePropagation();e.preventDefault();}},true);
}
return {install,sheetMotion,scrub};
})();
