// Only user interaction handlers call pulse. Rendering the current state is silent.
const CapFeedback=(()=>{
    function pulse(type='tap'){
        try{window.AndroidBridge?.haptic?.(type);}catch{/* Non-Android preview. */}
    }
    function annual(reduced){
        let target=null,start=0,from=0,duration=0,frame=0,binding=null;
        let waiting=false;
        let launch=window.AndroidBridge?.consumeLaunchAnimation?.()??true;
        const value=t=>{
            const k=duration?Math.min(1,Math.max(0,(t-start)/duration)):1;
            return from+(target-from)*(1-(1-k)**3);
        };
        function paint(t){
            if(!binding)return;
            if(waiting){
                if(document.visibilityState==='hidden'){frame=requestAnimationFrame(paint);return;}
                waiting=false;
                start=t+100;
            }
            const n=value(t);
            binding.number.textContent=String(Math.round(n));
            binding.arc.style.transform='scaleX('+n/100+')';
            if(t<start+duration)frame=requestAnimationFrame(paint);
        }
        return function bind(view,reopen=false){
            cancelAnimationFrame(frame);
            const el=view.querySelector('[data-annual]');
            if(!el){binding=null;duration=0;waiting=false;return;}
            const now=performance.now(),next=Number(el.dataset.annual);
            if(reopen||next!==target){
                const first=reopen||target===null;
                from=first?0:value(now);
                duration=reduced()||from===next?0:first?(launch||reopen?2500:0):340;
                waiting=first&&duration>0;
                start=now;target=next;launch=false;
            }
            binding={number:el.querySelector('[data-number]'),arc:el.querySelector('[data-arc]')};
            // Start the historical curve on a visible frame, never during WebView setup.
            if(waiting)frame=requestAnimationFrame(paint);
            else paint(now);
        };
    }
    return {pulse,annual};
})();
