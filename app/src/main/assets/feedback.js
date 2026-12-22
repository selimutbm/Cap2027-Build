// Only user interaction handlers call pulse. Rendering the current state is silent.
const CapFeedback=(()=>{
    function pulse(type='tap'){
        try{window.AndroidBridge?.haptic?.(type);}catch{/* Non-Android preview. */}
    }
    function annual(reduced){
        let target=null,start=0,from=0,duration=0,frame=0,binding=null;
        let launch=window.AndroidBridge?.consumeLaunchAnimation?.()??true;
        const value=t=>{
            const k=duration?Math.min(1,Math.max(0,(t-start)/duration)):1;
            return from+(target-from)*(1-(1-k)**3);
        };
        function paint(t){
            if(!binding)return;
            const n=value(t);
            binding.number.textContent=String(Math.round(n));
            binding.arc.setAttribute('stroke-dasharray',n+' 100');
            binding.arc.style.opacity=n>0?'1':'0';
            binding.hand.style.transform='rotate('+(145+2.5*n)+'deg)';
            if(t<start+duration)frame=requestAnimationFrame(paint);
        }
        return function bind(view){
            cancelAnimationFrame(frame);
            const el=view.querySelector('[data-annual]');
            if(!el){binding=null;duration=0;return;}
            const now=performance.now(),next=Number(el.dataset.annual);
            if(next!==target){
                const first=target===null;
                from=first?0:value(now);
                duration=reduced()||from===next?0:first?(launch?2500:0):340;
                start=now;target=next;launch=false;
            }
            binding={number:el.querySelector('[data-number]'),arc:el.querySelector('[data-arc]'),hand:el.querySelector('.gauge-hand')};
            paint(now);
        };
    }
    return {pulse,annual};
})();
