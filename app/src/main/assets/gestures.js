/* Only the handle owns vertical sheet drags. Horizontally scrollable charts
   retain their native scrolling, including WebView momentum and tap cancellation. */
const CapGestures=(()=>{
function install({stage,dialog,ui,prepare,commit,position,rest,reduced}){
 const topics=['weight','habits','screen','month'];
 const track=stage.querySelector('#pager-track'),sections=document.querySelector('#sections');
 const panels=new Map();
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
   if(page?.cursor)page.cursor.style.transform='translateX('+page.index*100+'%)';
   for(const panel of panels.values())if(panel.el.classList.contains('neighbor'))panel.el.remove();
   if(page)queueMicrotask(rest);
   page=null;track.style.transform='';stage.style.minHeight='';stage.classList.remove('paging');sections.classList.remove('paging');
 }
 function invalidate(){
   reset();cancelWarm();panels.clear();
   const index=topics.indexOf(ui.page);
   stage.toggleAttribute('data-tracking',index>=0);
   if(index<0)return;
   const warmPages=()=>{warm=0;
     for(const neighbor of [topics[index-1],topics[index+1]])if(neighbor)panelFor(neighbor);
   };
   warm=window.requestIdleCallback?requestIdleCallback(warmPages,{timeout:160}):setTimeout(warmPages,0);
 }
 function paint(){
   frame=0;if(!page)return;
   track.style.transform=transform(page.offset);
   page.cursor.style.transform='translateX('+((page.index-page.offset/page.width)*100)+'%)';
 }
 stage.addEventListener('pointerdown',e=>{
   if(!e.isPrimary||e.button!==0)return;
   blockClick=false;
   const index=topics.indexOf(ui.page);
   if(page||index<0||dialog.open||e.clientX<25||e.clientX>innerWidth-25||
     e.target.closest('.date-pager,.week-chart,#weight-plot,input,textarea,select,[contenteditable],.segments'))return;
   page={id:e.pointerId,x:e.clientX,y:e.clientY,index,width:track.clientWidth,offset:0,
         lastX:e.clientX,lastTime:e.timeStamp,velocity:0,cursor:sections.querySelector('.tab-cursor')};
 });
 function mount(index){
   const visible=stage.closest('#scroll').getBoundingClientRect().bottom-stage.getBoundingClientRect().top;
   stage.style.minHeight=Math.max(0,visible)+'px';
   // Only horizontal drags need neighbors. At the bottom, minHeight plus
   // the wrap padding otherwise creates transient extra vertical scroll.
   for(const step of [-1,1]){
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
   page.offset=topics[page.index-Math.sign(dx)]?bounded:bounded*.14;
   if(!frame)frame=requestAnimationFrame(paint);
 });
 function settle(e){
   if(page?.id!==e.pointerId)return;
   if(!page.active){reset();return;}
   cancelAnimationFrame(frame);paint();
   const {width,index,offset,cursor}=page,dir=Math.sign(offset),dest=topics[index-dir];
   const speed=e.timeStamp-page.lastTime>100?0:page.velocity*dir;
   const advance=e.type==='pointerup'&&dest&&(Math.abs(offset)>width*.30||Math.abs(offset)>25&&speed>.48);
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
   const timing={duration,easing:'cubic-bezier(.22,.67,.26,1)'};
   slide=dialog.animate([{transform:transform(from.y)},{transform:transform(to)}],timing);
   fade=shade.animate([{opacity:from.opacity},{opacity}],timing);
   slide.onfinish=()=>{stop();done?.();};
 }
 function show(fresh){
   const from=fresh?{y:20,opacity:0}:sample();
   closing=false;drag=null;shade.hidden=false;
   if(fresh||from.y>0||slide)move(from,0,1,190);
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
   const y=Math.max(0,drag.from.y+dy);
   place(y,Math.min(1,Math.max(0,drag.from.opacity-(y-drag.from.y)/drag.height)));
 });
 function release(e){
   if(drag?.id!==e.pointerId)return;
   const {dy,height,time}=drag;drag=null;
   if(e.type==='pointerup'&&(dy>Math.min(145,height*.35)||dy>44&&dy/Math.max(1,e.timeStamp-time)>.55)){
     suppressTap=true;back();
   }else if(suppressTap||sample().y>0){move(sample(),0,1,170);}
 }
 handle.addEventListener('pointerup',release);handle.addEventListener('pointercancel',release);
 handle.addEventListener('click',e=>{
   if(closing||(suppressTap&&e.detail)){e.preventDefault();e.stopImmediatePropagation();}
   suppressTap=false;
 });
 return {show,close};
}
return {install,sheetMotion};
})();
