// The WebView scroll compositor owns the drag, reversal, inertia and snap.
// Keep the visible page mounted when shifting the three-date window.
const DatePager=(()=>{
 function mount(host,{date,step,max,render,commit,reduced,rest}){
    let active=date,requested=null,touching=false,moving=false,timer=0;
    const pages=new Map(),width=()=>host.clientWidth;
    const journal=host.classList.contains('nutrition-pager');
    let resize=null;
    const keys=()=>Array.from(host.children,n=>n.dataset.date);
    for(const node of host.children)pages.set(node.dataset.date,node);
    function panel(key){
        let el=pages.get(key);
        if(!el){
            el=document.createElement('div');el.className='date-page';el.dataset.date=key;
            el.innerHTML=render(key);pages.set(key,el);
        }
        return el;
    }
    function layout(){
        const dates=[step(active,-1),active,step(active,1)].filter(k=>k<=max());
        for(const [key,el] of pages)if(!dates.includes(key)){el.remove();pages.delete(key);}
        dates.forEach((key,i)=>{
            const el=panel(key),at=host.children[i];
            if(el!==at)host.insertBefore(el,at||null);
            el.inert=key!==active;
        });
        if(journal){observer.disconnect();observer.observe(panel(active));host.style.height=panel(active).offsetHeight+'px';}
        host.scrollTo({left:width()*dates.indexOf(active),behavior:'instant'});
    }
    function settled(){
        clearTimeout(timer);
        if(touching||!host.isConnected||!width())return;
        const i=Math.round(host.scrollLeft/width());
        if(Math.abs(host.scrollLeft-i*width())>1)return;
        const next=keys()[i];if(!next)return;
        moving=false;requested=null;
        if(next!==active){
            const oldHeight=journal?host.getBoundingClientRect().height:0;
            resize?.cancel();
            active=next;layout();commit(next);
            if(journal&&!reduced()){
                const height=host.getBoundingClientRect().height;
                if(Math.abs(height-oldHeight)>1)resize=host.animate([{height:oldHeight+'px'},{height:height+'px'}],
                    {duration:185,easing:'ease-out'});
            }
        }
        rest();
    }
    function move(next){
        if(!next||next>max())return;
        if(next===active&&!moving)return;
        let el=pages.get(next);
        if(!el){
            // A date picker can jump years. Animate one viewport to the chosen date.
            const i=keys().indexOf(active)+(next>active?1:-1);
            const old=host.children[i];el=panel(next);
            if(old){pages.delete(old.dataset.date);old.replaceWith(el);}else host.append(el);
            el.inert=true;
        }
        requested=next;moving=true;
        host.scrollTo({left:keys().indexOf(next)*width(),behavior:reduced()?'instant':'smooth'});
        if(reduced())settled();
    }
    const finishTouch=()=>{touching=false;clearTimeout(timer);timer=setTimeout(settled,120);};
    host.addEventListener('touchstart',()=>{touching=true;requested=null;},{passive:true});
    host.addEventListener('touchend',finishTouch,{passive:true});
    host.addEventListener('touchcancel',finishTouch,{passive:true});
    host.addEventListener('scroll',()=>{moving=true;clearTimeout(timer);timer=setTimeout(settled,140);},{passive:true});
    host.addEventListener('scrollend',settled);
    const observer=journal?new ResizeObserver(()=>{
        if(host.isConnected&&host.style.height!==panel(active).offsetHeight+'px')host.style.height=panel(active).offsetHeight+'px';
    }):null;
    layout();
    return {move,destroy:()=>{observer?.disconnect();clearTimeout(timer);resize?.cancel();},advance:n=>move(step(requested||active,n)),busy:()=>host.isConnected&&(touching||moving)};
 }
 return {mount};
})();
