// Display strings never become storage keys. Existing installations start in French.
const I18n=(()=>{
    'use strict';
    const catalogs={fr:MessagesFR,en:MessagesEN}, pref='cap2027.language';
    const bridge=globalThis.AndroidBridge;
    let mode='fr',language='fr';
    try{mode=bridge?.languageMode?.()??globalThis.localStorage?.getItem(pref)??'fr';}catch{}
    const allowed=value=>['fr','en','system'].includes(value);
    if(!allowed(mode))mode='fr';
    function sync(){
        const previous=language;
        const device=bridge?.systemLanguage?.()||globalThis.navigator?.language||'fr';
        language=mode==='system'?(/^en\b/i.test(device)?'en':'fr'):mode;
        return previous!==language;
    }
    function choose(value){
        if(!allowed(value))return;
        if(bridge?.setLanguage)bridge.setLanguage(value);
        else try{globalThis.localStorage?.setItem(pref,value);}catch{}
        mode=value;sync();
    }
    sync();
    const base=key=>MessagesFR[key]??key;
    const t=(key,...args)=>(catalogs[language][key]??base(key)).replace(/\{(\d+)\}/g,(_,n)=>args[n]??'');
    const count=(key,n,...args)=>t(key+(n===1?'_one':'_other'),n,...args);
    const lookup=new Map(Object.entries(MessagesFR).map(([k,v])=>[v,k]));
    const label=v=>lookup.has(v)?t(lookup.get(v)):v;
    const labels=obj=>Object.fromEntries(Object.entries(obj).map(([k,v])=>[k,label(v)]));
    function canonical(value){
        const id=Object.keys(catalogs[language]).find(key=>t(key)===value);
        return id?base(id):value;
    }
    function apply(){
        document.documentElement.lang=language;
        document.querySelectorAll('[data-label]').forEach(node=>node.setAttribute('aria-label',t(node.dataset.label)));
    }
    // Require both an original ID and an unchanged value, even after reordering.
    function goal(g){
        const original=CapModel.defaults.find(x=>x.id===g.id);
        if(!original||language==='fr')return g;
        return {...g,title:g.title===original.title?label(g.title):g.title,
            sub:g.sub===original.sub?label(g.sub):g.sub};
    }
    function step(m,g){
        for(const def of CapModel.defaults){
            if(g&&g.id!==def.id)continue;
            if(def.milestones?.some((v,i)=>(v.id??def.id+'_step_'+i)===m.id&&(v.text??v)===m.text))return label(m.text);
        }
        return m.text;
    }
    function reminder(s,r){
        const [type,id]=r.target.split('/');
        const g=s.goals.find(x=>x.id===id);
        if(type==='goal'&&g&&r.title===g.title)return goal(g).title;
        const h=CapModel.habitDefs.find(x=>x.id===id);
        return type==='habit'&&h&&canonical(h.title)===r.title?h.title:r.title;
    }
    function food(item){
        const id=item.foodId??item.id;
        const src=Nutrition.catalog.find(x=>x.id===id);
        if(src?.name===item.name)return label(item.name);
        if(['oats','rice','porridge'].includes(id)&&Nutrition.suggestions(Nutrition.blank()).some(x=>x.id===id&&x.name===item.name))return label(item.name);
        // Old snapshots have no source ID. Only recognize an exact built-in nutrition signature.
        if(!item.foodId&&item.date&&Nutrition.catalog.some(x=>x.name===item.name&&x.values.every((v,i)=>item.values[i]===v)))return label(item.name);
        return item.name;
    }
    return {get mode(){return mode},get en(){return language==='en'},get locale(){return language==='en'?'en-US':'fr-FR'},
        t,base,choose,apply,sync,count,label,labels,canonical,goal,step,food,reminder};
})();
