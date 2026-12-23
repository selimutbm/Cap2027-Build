(() => {
'use strict';
const M=CapModel,C=CapCharts,V=CapViews,F=CapForms;
const bridge=window.AndroidBridge,$=s=>document.querySelector(s);
let view=$('#view');
const stage=$('#stage'), scroll=$('#scroll'), dialog=$('#sheet'), body=$('#sheet-body');
const now=M.today();
const ui={page:'home',foodDay:now,filter:I18n.base('msg_all'),period:'30',habit:'gym',habitMonth:now.slice(0,7),habitDay:now,
    report:M.shiftMonth(now.slice(0,7),-1),screenWeek:M.weekFor(now),weekDay:null,access:false,syncing:false};
let state=null,raw='',lockMessage='',protectNext=false,sheet=null,restoreFocus=null,noticeTimer=0;
let graph=null,pointIndex=0,pointDate='',seriesRows=null,series=[],pendingNative=null,syncExplicit=false,chartSeen=false;
const recoveryPrefix=M.KEY+'_recovery_';
const backupList=()=>{
    try{
        if(bridge?.listRecoveries)return JSON.parse(bridge.listRecoveries());
        if(bridge)return [];
        return Object.keys(localStorage).filter(k=>k.startsWith(recoveryPrefix)).map(k=>({id:k,time:k.slice(recoveryPrefix.length).split('_')[0]})).sort((a,b)=>b.time-a.time);
    }catch{return [];}
};
function readState(){
    lockMessage='';protectNext=false;state=null;raw='';
    try{raw=bridge?bridge.loadData():(localStorage.getItem(M.KEY)||'');M.strengthGym(bridge?.strengthGymDaily?.()||'{}');}
    catch{lockMessage=I18n.t('msg_storage_is_temporarily_unavailable_try_again');return;}
    if(!raw){state=M.fresh();return;}
    try{
        const parsed=JSON.parse(raw);state=M.upgrade(parsed);
        protectNext=!parsed.plan2027||parsed.version===1||(parsed.version===2&&parsed.screenAlgoVersion!==3);
    }catch{lockMessage=I18n.t('msg_can_t_read_local_data_export_the_original_fi');}
}
function notice(message){
    clearTimeout(noticeTimer);
    const local=dialog.open?(body.querySelector('[data-sheet-status]')||body.appendChild(document.createElement('p'))):null;
    const node=local||$('#notice');
    if(local){node.className='inside-status';node.setAttribute('data-sheet-status','');node.setAttribute('role','status');}
    node.textContent=message;noticeTimer=setTimeout(()=>{node.textContent='';},2600);
}
function error(message){const err=body.querySelector('[data-error]');if(err){err.textContent=message;}else notice(message);}
function unique(prefix){return prefix+'_'+(globalThis.crypto?.randomUUID?.()||Date.now().toString(36)+'_'+Math.random().toString(36).slice(2,10));}
function persist(next,{protect=false,restore=false,strength=undefined}={}){
    if(!state&&!restore)return false;
    next.reminderGoalStatus=Object.fromEntries(next.goals.map(g=>[g.id,M.reached(next,g)]));
    next.updatedAt=new Date().toISOString();const json=JSON.stringify(next);
    try{
        if(bridge?.commitState){
            const result=strength===undefined?bridge.commitState(raw,json,!!(protect||protectNext)):
                bridge.commitStrengthRestore(raw,json,strength);
            if(result==='conflict'){closeSheet(true,false);readState();draw();notice(I18n.t('msg_data_changed_try_again_with_the_latest_versi'));return false;}
            if(result==='invalid'){notice(I18n.t('msg_invalid_workout_data_your_local_data_is_safe'));return false;}
            if(result==='retry'){notice(I18n.t('msg_reopen_the_backup_file_to_continue'));return false;}
            if(result==='pending'){closeSheet(true,false);readState();draw();notice(I18n.t('msg_reopen_cap2027_to_finish_restoring_your_data'));return false;}
            if(result!=='ok') throw Error('write');
        }else if(bridge){
            // Compatibility with the v2 Java bridge in development fixtures.
            if((protect||protectNext)&&raw)localStorage.setItem(recoveryPrefix+Date.now(),raw);
            if(bridge.saveData(json)===false)throw Error('write');
        }else{
            if((localStorage.getItem(M.KEY)||'')!==raw){closeSheet(true,false);readState();draw();notice(I18n.t('msg_data_changed_try_again'));return false;}
            if((protect||protectNext)&&raw)localStorage.setItem(recoveryPrefix+Date.now()+'_'+Math.random().toString(36).slice(2,6),raw);
            localStorage.setItem(M.KEY,json);
        }
        if(bridge){try{localStorage.setItem(M.KEY,json);}catch{/* The Android store is authoritative. */}}
        raw=json;state=next;protectNext=false;lockMessage='';return true;
    }catch{error(I18n.t('msg_couldn_t_save_your_previous_data_is_safe'));return false;}
}
function mutate(change){
    if(!state)return false;
    const next=M.clone(state);if(change(next)===false)return false;
    return persist(next);
}
const pulse=CapFeedback.pulse,annual=CapFeedback.annual(reduced);
function changeProgress(change,check,selector){
    const before=check(state);
    if(!mutate(change))return false;
    const after=check(state);
    queueMicrotask(()=>{
        if(before!==after&&!reduced())for(const row of document.querySelectorAll(selector)){
            row.animate([{backgroundColor:after?'transparent':'var(--tint)'},{backgroundColor:getComputedStyle(row).backgroundColor}],{duration:220});
        }
        pulse(after&&!before?'success':'tap');
    });
    return true;
}
function goalChange(id,change){
    const goal=s=>s.goals.find(g=>g.id===id);
    return changeProgress(change,s=>!!goal(s)&&M.reached(s,goal(s)),'.sheet-progress,.goal-line[data-id="'+CSS.escape(id)+'"]');
}
function habitChange(id,date,change){
    const h=M.habitDefs.find(x=>x.id===id);
    return changeProgress(change,s=>M.weekly(s,id,date)>=(s.habitTargets[id]||h.target),'.cal-summary>div:first-child');
}
function foodChange(change){
    const previous=state.nutrition.entries.length;
    if(!mutate(change))return false;
    if(previous!==state.nutrition.entries.length)pulse();
    return true;
}
const food=NutritionUI.install({go,getState:()=>state,getSheet:()=>sheet,ui,openSheet,closeSheet,mutate:foodChange,draw,notice,error,confirmAction,unique});
const scrollPositions=new Map();
function applyTheme(){
    const mode=state?.theme||'system';
    const light=mode==='light'||mode==='system'&&(bridge?.systemLight?.()??matchMedia('(prefers-color-scheme: light)').matches);
    document.documentElement.dataset.theme=light?'light':'dark';
    bridge?.applyTheme?.(mode);
}
window.capThemeChanged=applyTheme;
matchMedia('(prefers-color-scheme: light)').addEventListener('change',applyTheme);
function chrome(){
    const sub=['weight','habits','screen','month'].includes(ui.page);
    const brand=$('#brandbar'),home=ui.page==='home';
    brand.hidden=!home;
    if(home){
        if(brand.dataset.key!==M.today()){
            brand.innerHTML=`<span class="brand">${V.icon('brand')}<span>${V.cap(V.weekday(M.today()))}</span></span>${V.round('gear',I18n.t('msg_settings'),'go','settings')}`;
            brand.dataset.key=M.today();
        }
        sessionIndicator();
    }else if(brand.childElementCount){brand.replaceChildren();brand.dataset.key='';}
    const sec=$('#sections');sec.hidden=!sub;
    if(sub&&sec.dataset.active!==ui.page){if(!sec.firstElementChild)sec.innerHTML=V.sections(ui.page)+'<i class="tab-cursor" aria-hidden="true"></i>';
        const tabs=[...sec.querySelectorAll('button')];tabs.forEach(tab=>{if(tab.dataset.id===ui.page)tab.setAttribute('aria-current','page');else tab.removeAttribute('aria-current');});
        sec.querySelector('.tab-cursor').style.transform='translateX('+tabs.findIndex(tab=>tab.dataset.id===ui.page)*100+'%)';sec.dataset.active=ui.page;}
    const active=sub?'weight':ui.page,nv=$('#navigation');if(nv.dataset.active!==active){const marker=nv.querySelector('[aria-current] .nav-mark')?.getBoundingClientRect();
        nv.innerHTML=V.nav(active);nv.dataset.active=active;
        const next=nv.querySelector('[aria-current] .nav-mark');
        if(marker&&next&&!reduced()){
            const dx=nv.dataset.dragged?0:marker.left-next.getBoundingClientRect().left;
            next.animate([{transform:'translateX('+dx+'px) scaleX(1.09)'},{transform:'translateX(0)'}],{duration:285,easing:spring,pseudoElement:'::before'});
            next.firstElementChild.animate([{transform:'scale(.82)'},{transform:'scale(1.12)',offset:.66},{transform:'scale(1)'}],{duration:265});
        }}
}
const progressValues=new Map();
function animateProgress(){
    const canAnimate=!reduced();
    for(const el of view.querySelectorAll('[data-progress-key]')){
        const key=ui.page+'/'+el.dataset.progressKey;
        const previous=progressValues.get(key)??0, value=Number(el.dataset.progress);
        progressValues.set(key,value);
        if(canAnimate && previous!==value && el.animate){
            const transform=n=>el.dataset.progressKey==='needle'
                ? 'rotate('+(145+2.5*n)+'deg)' : 'scaleX('+n/100+')';
            el.animate([{transform:transform(previous)},{transform:transform(value)}],
                {duration:245,easing:'cubic-bezier(.2,.78,.24,1)'});
        }
    }
}
let datePager=null,calendarAnimation=null;
let requestId=0,pendingKey='',smartAt=0;
function refreshSmart(force=false){
    if(!state||!['screen','month'].includes(ui.page))return;
    const {key,start,n}=Smart.windowFor(ui);
    if(!force&&(pendingKey===key||ui.smartKey===key&&Date.now()-smartAt<30000))return;
    const seq=++requestId;
    pendingKey=key;
    try{bridge.requestScreenReport(start,n,seq);}catch{pendingKey='';}
}
window.capReport=(seq,raw)=>{
    if(seq!==requestId)return;
    const key=pendingKey;pendingKey='';
    if(!['screen','month'].includes(ui.page)||Smart.windowFor(ui).key!==key)return;
    try{ui.smart=JSON.parse(raw);}catch{ui.smart=null;}
    ui.smartError=!ui.smart;ui.smartKey=key;smartAt=Date.now();
    const node=view.querySelector('[data-smart]');
    if(node){const initial=!node.querySelector('.sm-panel');node.innerHTML=Smart.content(state,ui);if(initial)enter(node,0,9);}
    if(sheet?.type?.startsWith('sm-'))sheetHTML();
};
function connectChart(){
    refreshSmart();
    datePager?.destroy();datePager=null;
    if(ui.page==='nutrition'){
        datePager=DatePager.mount(view.querySelector('.nutrition-pager'),{date:ui.foodDay,step:M.plusDays,max:M.today,
            render:d=>NutritionUI.dayPage(state,d),commit:d=>{ui.foodDay=d;pulse();},reduced,rest:flushNative});
    }
    if(ui.page==='screen'&&view.querySelector('.week-pager')){
        weekControls();
        datePager=DatePager.mount(view.querySelector('.week-pager'),{date:ui.screenWeek,step:(d,n)=>M.plusDays(d,7*n),
            max:()=>M.weekFor(M.today()),render:d=>ScreenInsights.weekPage(state,d,ui.weekDay),
            commit:d=>{ui.screenWeek=d;ui.weekDay=null;updateScreen();pulse('tick');},reduced,rest:flushNative});
    }
}
function draw(animate=false){
    if(!state){
        $('#brandbar').innerHTML=`<span class="brand">${V.icon('brand')}2027</span>`;$('#brandbar').dataset.key='';
        $('#sections').hidden=true;$('#navigation').innerHTML='';$('#navigation').dataset.active='';
        view.innerHTML=V.empty(I18n.t('msg_recover_my_data'),lockMessage,`<div class="stack">${raw?V.button(I18n.t('msg_export_original_json'),'export-original'):''}${V.button(I18n.t('msg_import_backup'),'import')}${V.link(I18n.t('msg_try_again'),'retry')}</div>`);return;
    }
    const previous=scroll.scrollTop;
    applyTheme();chrome();graph=null;view.dataset.page=ui.page;
    switch(ui.page){
        case 'home':view.innerHTML=V.home(state);break;
        case 'goals':view.innerHTML=V.goals(state,ui.filter);break;
        case 'weight':{
            graph=weightGraph();
            view.innerHTML=V.weight(state,ui,graph,!chartSeen);
            if(graph.points.length){chartSeen=true;const match=graph.points.findIndex(p=>p.date===pointDate);selectPoint(match<0?graph.points.length-1:match);}
            break;
        }
        case 'habits':view.innerHTML=V.habits(state,ui);break;
        case 'screen':view.innerHTML=V.screen(state,ui);break;
        case 'month':view.innerHTML=V.month(state,ui);break;
        case 'nutrition':view.innerHTML=NutritionUI.page(state,ui);break;
        case 'settings':view.innerHTML=V.settings(state,backupList());break;
    }
    connectChart();pager.invalidate();
    annual(view);animateProgress();
    if(!animate)view.classList.remove('arrive');
    if(animate){view.classList.remove('arrive');void view.offsetWidth;view.classList.add('arrive');}
    scroll.scrollTop=previous;
}
function markPeriod(action,id){
    for(const button of view.querySelectorAll('.segments [data-act="'+action+'"]')){
        button.setAttribute('aria-pressed',String(button.dataset.id===id));
    }
}
function changeWeightPeriod(id){
    if(ui.period===id)return;
    pulse();
    ui.period=id;markPeriod('period',id);graph=weightGraph();
    view.querySelector('[data-weight-chart]').innerHTML=V.weightPanel(graph);
    if(graph.points.length){
        const index=graph.points.findIndex(p=>p.date===pointDate);
        selectPoint(index<0?graph.points.length-1:index);
    }
}
function weekControls(){
    for(const btn of view.querySelectorAll('[data-act=week-step]')){
        btn.disabled=btn.dataset.id==='1'&&ui.screenWeek>=M.weekFor(M.today());
    }
}
function updateScreen(){
    const before=view.querySelector('[data-screen-value]')?.textContent;
    const node=view.querySelector('[data-smart]');
    if(node)node.innerHTML=Smart.content(state,ui);
    refreshSmart();
    if(!view.querySelector('[data-screen-value]'))return;
    weekControls();
    for(const bar of view.querySelectorAll('[data-act=week-day]'))bar.setAttribute('aria-pressed',String(bar.dataset.id===ui.weekDay));
    const period=V.screenPeriod(state,ui);
    for(const [attr,key] of [['value','value'],['context','legend'],['label','date']]){
        view.querySelector('[data-screen-'+attr+']').textContent=period[key];
    }
    if(before!==period.value)enter(view.querySelector('[data-screen-value]'),0,8);
    view.querySelector('[data-screen-tools]').innerHTML=period.tools;
    view.querySelector('[data-screen-ranking]').innerHTML=period.ranking;
    const stats=view.querySelector('[data-screen-stats]');
    if(stats.dataset.week!==ui.screenWeek){stats.dataset.week=ui.screenWeek;stats.innerHTML=period.stats;}
}
const spring='cubic-bezier(.2,.82,.22,1.08)';
const order=['home','goals','weight','habits','screen','month','nutrition','settings'];
let overviewY=0;
function enter(el,dx,dy=0){
    if(reduced()||!el?.animate)return;
    for(const a of el.getAnimations())if(a.id==='cap-entry')a.cancel();
    el.animate([{opacity:.32,transform:'translate3d('+dx+'px,'+dy+'px,0)'},{opacity:1,transform:'translate3d(0,0,0)'}],
        {duration:255,easing:spring,id:'cap-entry'});
}
function section(id){
    if(!['limits','web','overview'].includes(id))return;
    if(id!=='overview')overviewY=scroll.scrollTop;
    ui.smTab=id;draw();scroll.scrollTop=id==='overview'?overviewY:0;
    enter(view,id==='overview'?-32:40);
}
function go(page){
    if(!state)return;
    if(!['home','goals','weight','habits','screen','month','nutrition','settings'].includes(page))return;
    scrollPositions.set(ui.page,scroll.scrollTop);
    const direction=Math.sign(order.indexOf(page)-order.indexOf(ui.page));
    if(page==='screen'&&ui.page!=='screen')ui.smTab='overview';
    closeSheet(true,false);ui.page=page;draw();
    enter(view,direction*34);
    scroll.scrollTop=scrollPositions.get(page)||0;view.focus({preventScroll:true});flushNative();
}
function sheetHTML(focusKey){
    const y=dialog.scrollTop;body.innerHTML=F.content(state,ui,sheet, sheet.type==='recoveries'?backupList():[]);dialog.scrollTop=y;
    if(sheet.values){const form=body.querySelector('form');for(const [key,value] of Object.entries(sheet.values)){const el=form?.elements.namedItem(key);if(el)el.value=value;}}
    if(focusKey){const hit=[...body.querySelectorAll('[data-act]')].find(n=>n.dataset.act===focusKey.act&&n.dataset.id===focusKey.id);hit?.focus({preventScroll:true});}
}
function openSheet(next){
    const newModal=!dialog.open,returning=sheet?.parent===next||sheet?.prev===next,oldTop=dialog.getBoundingClientRect().top;if(newModal)restoreFocus=document.activeElement;
    sheet=next;
    if(next.draftNodes){body.replaceChildren(...next.draftNodes);delete next.draftNodes;}else sheetHTML();
    food.refresh(body.querySelector('form'));dialog.scrollTop=0;
    if(newModal){dialog.showModal();}else {const h=$('#sheet-title');h?.setAttribute('tabindex','-1');h?.focus({preventScroll:true});}
    dialog.dataset.kind=next.type;
    if(!newModal&&!reduced()){
        // Keep the title anchored as sheets of different heights replace one another.
        const dy=Math.max(-90,Math.min(90,oldTop-dialog.getBoundingClientRect().top));
        enter(body,returning?-28:28,dy);
    }
    motion.show(newModal);
}
function closeSheet(immediate=false,flush=true){
    if(!sheet&&!dialog.open)return;
    function finish(){sheet=null;if(dialog.open)dialog.close();
        if(restoreFocus?.isConnected)restoreFocus.focus({preventScroll:true});restoreFocus=null;if(flush)flushNative();}
    motion.close(immediate,finish);
}
function confirmAction(title,copy,accept,onConfirm,cancel=I18n.t('msg_cancel')){
    const prev=sheet;if(prev&&body.querySelector("form"))prev.draftNodes=[...body.childNodes];openSheet({type:'confirm',title,copy,accept,onConfirm,cancel,prev});
}
function back(){
    if(sheet){
        if(sheet.parent){const prev=sheet.parent;openSheet(prev);dialog.scrollTop=prev.scrollY||0;return true;}
        if(sheet.type==='confirm'){if(sheet.prev)openSheet(sheet.prev);else closeSheet();return true;}
        if(sheet.type==='edit'||sheet.type==='movement'){
            const origin=sheet;
            const leave=()=>{if(origin.type==='movement')openSheet({type:'detail',id:'savings'});else if(origin.existing)openSheet({type:'detail',id:origin.id});else closeSheet();};
            if(origin.dirty)confirmAction(I18n.t('msg_discard_edits'),I18n.t('msg_your_changes_will_be_lost'),I18n.t('msg_discard'),leave,I18n.t('msg_keep_editing'));
            else leave();
            return true;
        }
        if(sheet.type==='note'&&sheet.dirty){confirmAction(I18n.t('msg_discard_note'),I18n.t('msg_your_draft_will_be_lost'),I18n.t('msg_discard'),()=>closeSheet(),I18n.t('msg_keep_writing'));return true;}
        if(sheet.dirty){confirmAction(I18n.t('msg_leave_without_saving'),I18n.t('msg_your_changes_will_be_lost'),I18n.t('msg_discard'),()=>closeSheet(),I18n.t('msg_keep_editing'));return true;}
        closeSheet();return true;
    }
    if(ui.page==='screen'&&ui.smTab&&ui.smTab!=='overview'){section('overview');return true;}
    if(ui.page!=='home'){go('home');return true;}return false;
}
function reduced(){return !!(document.documentElement.classList.contains('reduced')||window.matchMedia?.('(prefers-reduced-motion: reduce)').matches);}
function refreshMotion(){try{document.documentElement.classList.toggle('reduced',!!bridge?.isMotionReduced?.());}catch{/* CSS still tracks the system preference. */}}
function selectPoint(i){
    if(!graph?.points.length)return;
    pointIndex=M.clamp(i,0,graph.points.length-1);const p=graph.points[pointIndex];pointDate=p.date;
    paintPoint(graph,view,pointIndex);
}
function paintPoint(graph,root,pointIndex){
    const p=graph.points[pointIndex];
    const plot=root.querySelector('#weight-plot');if(!plot)return;
    const px=graph.x(p.day),py=graph.y(p.value),line=root.querySelector('#cursor path'),dot=root.querySelector('#cursor circle');
    line.setAttribute('d',`M${px} ${py}V${graph.y1}`);dot.setAttribute('cx',px);dot.setAttribute('cy',py);
    plot.setAttribute('aria-valuenow',String(pointIndex+1));plot.setAttribute('aria-valuetext',V.dateLong(p.date)+', '+V.weightText(p.value)+' kg');
    root.querySelector('#point-date').textContent=V.dateLong(p.date);root.querySelector('#point-value').textContent=V.weightText(p.value)+' kg';
    root.querySelector('#point-avg').textContent=`${I18n.t('msg_avg')} `+V.weightText(p.avg)+' kg · '+p.count+` ${I18n.t('msg_weigh_in')}`+(p.count>1?'s':'');
    const arrows=root.querySelectorAll('[data-act="point"]');if(arrows.length){arrows[0].disabled=pointIndex===0;arrows[1].disabled=pointIndex===graph.points.length-1;}
}
function fromFinger(e){
    const plot=$('#weight-plot');if(!plot||!graph?.points.length)return;
    const rect=plot.getBoundingClientRect();if(!rect.width)return;
    const x=(e.clientX-rect.left)*350/rect.width;
    const next=C.nearest(graph.points,graph.start+(x-38)/295*Math.max(1,graph.end-graph.start));
    if(next!==pointIndex){selectPoint(next);pulse('tick');}
}
let finger=null;
stage.addEventListener('pointerdown',e=>{if(e.target.closest('#weight-plot')){finger={id:e.pointerId,x:e.clientX,y:e.clientY};fromFinger(e);}});
stage.addEventListener('pointermove',e=>{if(finger?.id!==e.pointerId)return;const dx=Math.abs(e.clientX-finger.x),dy=Math.abs(e.clientY-finger.y);if(dy>9&&dy>dx){finger=null;return;}fromFinger(e);});
for(const name of ['pointerup','pointercancel','pointerleave'])stage.addEventListener(name,()=>finger=null);
function exportRaw(text){
    if(!text){notice(I18n.t('msg_no_data_to_export'));return;}
    try{if(bridge?.exportData){bridge.exportData(text);return;}
        const url=URL.createObjectURL(new Blob([text],{type:'application/json'})),a=document.createElement('a');a.href=url;a.download='cap-2027-sauvegarde.json';a.click();setTimeout(()=>URL.revokeObjectURL(url),1500);
    }catch{error(I18n.t('msg_export_failed'));}
}
function importBackup(text,strength){
    let next;
    try{
        const input=JSON.parse(text);
        if(bridge?.commitStrengthRestore&&Object.hasOwn(input,'strength')){
            notice(I18n.t('msg_open_this_backup_with_the_cap2027_file_picke'));
            return;
        }
        next=M.upgrade(input);
    }catch{notice(I18n.t('msg_invalid_backup_your_local_data_is_safe'));return;}
    const workout=strength===undefined?'':` ${I18n.t('msg_this_replaces_your_workout_log_and_any_draft')}`;
    confirmAction(I18n.t('msg_restore_backup'),next.goals.length+` ${I18n.t('msg_goals_and')} `+next.weight.length+` ${I18n.t('msg_weigh_ins_a_copy_of_your_current_data_will_b')}`+workout,I18n.t('msg_restore'),()=>{
        if(persist(next,{protect:true,restore:true,strength})){pendingNative=null;closeSheet(true,false);ui.page='home';draw(true);notice(I18n.t('msg_backup_restored'));}
    });
}
window.importBackupFromAndroid=importBackup;
window.capFileResult=(ok,message)=>notice(message||(ok?I18n.t('msg_file_saved'):I18n.t('msg_action_failed')));
function access(){try{return !!bridge?.hasUsageAccess?.();}catch{return false;}}
function flushNative(){
    if(sheet||pager.busy()||datePager?.busy()||!pendingNative||!state)return;
    const payload=pendingNative;pendingNative=null;
    const next=M.clone(state);if(M.mergeNative(next,payload)){if(persist(next)&&['home','goals','screen','month'].includes(ui.page))draw();}
}
function acceptNative(payload){
    ui.syncing=false;ui.access=access();refreshSmart(true);
    if(state&&ui.access&&payload&&Array.isArray(payload.days)&&payload.labels&&typeof payload.labels==='object'){
        pendingNative=payload;flushNative();if(syncExplicit)notice(I18n.t('msg_stats_updated'));
    }else if(syncExplicit)notice(I18n.t('msg_android_stats_unavailable'));
    syncExplicit=false;
    if(sheet?.type==='source'){const s=body.querySelector('[data-act="sync"]');if(s)s.textContent=I18n.t('msg_refresh_now');}
}
function sync(explicit=false){
    const before=ui.access;ui.access=access();refreshMotion();
    if(before!==ui.access){
        if(sheet?.type==='source')sheetHTML();else if(!sheet&&ui.page==='screen')draw();
    }
    if(!state||!ui.access||ui.syncing)return;
    ui.syncing=true;syncExplicit=explicit;
    try{
        bridge.requestUsageSync();
    }catch{acceptNative(null);}
}
window.capUsageResult=acceptNative;
window.syncScreenFromAndroid=()=>{sync();refreshSmart(true);};
function sessionIndicator(){
    if(ui.page!=='home'||!$('#brandbar').lastElementChild)return;
    const brand=$('#brandbar'),current=brand.querySelector('[data-act=resume-lift]');
    if(!bridge?.activeLift?.()){current?.remove();return;}
    if(!current)brand.lastElementChild.insertAdjacentHTML('beforebegin',V.link(I18n.t('msg_resume'),'resume-lift','','dumb'));
}
window.capExternalState=()=>{
    sessionIndicator();
    if(!state||!bridge)return;
    const changed=M.strengthGym(bridge.strengthGymDaily?.()||'{}');
    if(bridge.loadData()===raw&&!changed)return;
    readState();draw();
};
window.capBack=back;
function setHabit(hid,d,count){
    if(count===M.manualDaily(state,hid,d))return true;
    return habitChange(hid,d,s=>{s.habitDaily[d]||={};s.habitDaily[d][hid]=count;});
}
function countToday(hid,delta){
    const d=M.today(),w=M.weekFor(d);
    const changed=habitChange(hid,d,s=>{
        const old=M.manualDaily(s,hid,d);
        if(delta<0&&!old){
            if(Number(s.habits[w]?.[hid])>0)s.habits[w][hid]--;
            else return false;
        }else{ s.habitDaily[d]||={};s.habitDaily[d][hid]=Math.max(0,old+delta); }
    });
    if(changed){const h=M.habitDefs.find(x=>x.id===hid),c=[...view.querySelectorAll('[data-count-for]')].find(n=>n.dataset.countFor===hid);
        if(c){c.closest('.activity-row').classList.toggle('is-complete',M.weekly(state,hid,d)>=(state.habitTargets[hid]||h.target));c.textContent=M.weekly(state,hid,d)+' / '+(state.habitTargets[hid]||h.target);c.classList.remove('changed-value');void c.offsetWidth;c.classList.add('changed-value');}
    }
    else if(delta<0)notice(I18n.t('msg_nothing_to_remove_today'));
}
function showEdit(g){
    const d=g?M.clone(g):{id:unique('goal'),kind:'count',title:'',icon:'',sub:'',target:1,startDate:M.today(),deadline:'',milestones:[],color:M.COLORS[state.goals.length%M.COLORS.length]};
    if(g){const dates=GoalAnalysis.schedule(g);d.startDate=dates.start;d.deadline=dates.end;}
    openSheet({type:'edit',id:d.id,draft:d,existing:!!g,dirty:false});
}
function updateDraft(el){
    if(sheet?.type!=='edit'||!el.name)return;
    const d=sheet.draft,k=el.name;sheet.dirty=true;
    if(k==='step-text'||k==='step-due'){const line=el.closest('[data-step-index]');if(line)d.milestones[Number(line.dataset.stepIndex)][k==='step-text'?'text':'due']=el.value;}
    else if(['title','sub','icon','startDate','deadline','kind','start','target'].includes(k))d[k]=el.value;
}
function editStep(act,id){
    const list=sheet.draft.milestones||(sheet.draft.milestones=[]),i=list.findIndex(m=>m.id===id);
    if(act==='append-step')list.push({id:unique('step'),text:'',due:''});
    else if(i<0)return;
    else if(act==='remove-step'){const editor=sheet;confirmAction(I18n.t('msg_remove_milestone'),I18n.t('msg_this_takes_effect_when_you_save_the_goal'),I18n.t('msg_remove'),()=>{editor.draft.milestones.splice(i,1);editor.dirty=true;openSheet(editor);});return;}
    else{const to=i+(act==='move-up'?-1:1);if(to<0||to>=list.length)return;list.splice(to,0,list.splice(i,1)[0]);}
    sheet.dirty=true;sheetHTML({act,id});
}
function jumpWeek(date){
    const target=M.weekFor(date);
    if(ui.screenWeek===target&&ui.weekDay){ui.weekDay=null;updateScreen();pulse('tick');}
    datePager?.move(target);
}
function refreshCalendar(direction){
    const grid=view.querySelector('.calendar'),cal=V.calendar(state,ui);
    grid.previousElementSibling.querySelector('h2').textContent=cal.month;
    grid.innerHTML=cal.cells;view.querySelector('[data-cal-detail]').innerHTML=cal.info;
    calendarAnimation?.cancel();
    if(direction&&!reduced())calendarAnimation=grid.animate([{transform:'translateX('+Math.sign(direction)*7+'px)',opacity:.82},{transform:'none',opacity:1}],{duration:160,easing:'ease-out'});
}
function shiftCal(delta){
    const month=M.shiftMonth(ui.habitMonth,delta),last=new Date(Number(month.slice(0,4)),Number(month.slice(5,7)),0).getDate();
    ui.habitMonth=month;ui.habitDay=month+'-'+String(Math.min(last,Number(ui.habitDay.slice(-2)))).padStart(2,'0');refreshCalendar(delta);
}
function saveMovement(row,id){
    if(goalChange('savings',s=>{
        const i=s.savings.findIndex(x=>x.id===id);
        if(id&&i<0)return false;
        if(!id)s.savings.push(row);
        else if(row)s.savings[i]=row;
        else s.savings.splice(i,1);
        s.reminderActivityDates||={};
        s.reminderActivityDates.savings=M.sorted(s.savings).at(-1)?.date||'';
    })){
        draw();openSheet({type:'detail',id:'savings'});
        notice(row?I18n.t('msg_transaction_saved'):I18n.t('msg_transaction_deleted'));
    }
}
function handle(act,id='',node=null){
    if(act==='close'){back();return;}
    if(act==='confirm'){sheet.onConfirm();return;}
    if(act==='cancel-confirm'){back();return;}
    if(act==='import'){try{if(bridge?.importData)bridge.importData();else $('#backup-file').click();}catch{notice(I18n.t('msg_couldn_t_open_the_file_picker'));}return;}
    if(act==='export-original'){exportRaw(raw);return;}
    if(act==='retry'){readState();draw();return;}
    if(!state)return;
    if(act==='sm-tab'){section(id);return;}
    if(['sm-app','sm-group','sm-log','sm-info'].includes(act)){
        const parent=sheet&&{...sheet,scrollY:dialog.scrollTop};
        openSheet({type:act,id,parent:parent?.parent?.parent?null:parent});return;
    }
    if(act==='sm-hide'){Smart.hide(id);if(sheet)sheetHTML();draw();return;}
    if(act==='sm-native'){
        const [route,key='']=id.split(':');
        if(!bridge?.protectionPage)notice(I18n.t('msg_available_in_the_android_app'));
        else bridge.protectionPage(route,key,document.documentElement.dataset.theme==='dark');
        return;
    }
    if(act==='food-day'){datePager?.advance(Number(id));return;}
    if(act.startsWith('food-')){food.handle(act,id,node);return;}
    switch(act){
        case 'language':I18n.choose(id);refreshLanguage();break;
        case 'theme':if(mutate(s=>{s.theme=id;}))draw();break;
        case 'reminders':case 'reminder-edit':case 'reduction':openSheet({type:act,id});break;
        case 'reminder-diagnostic':openSheet({type:'reminders',diagnostic:true});break;
        case 'reminder-settings':bridge?.reminderSettings?.(id);break;
        case 'reminder-test':{const message=bridge?.testReminder?.(id==='later');sheetHTML();if(message)notice(message);break;}
        case 'reminder-permission':bridge?.requestNotifications?.();break;
        case 'reminder-toggle':if(mutate(s=>{const r=s.reminders.find(r=>r.id===id);r.enabled=!r.enabled;})){sheetHTML();if(state.reminders.find(r=>r.id===id)?.enabled&&!bridge?.notificationsEnabled?.())bridge?.requestNotifications?.();}break;
        case 'reminder-delete':confirmAction(I18n.t('msg_delete_reminder'),'',I18n.t('msg_delete'),()=>{if(mutate(s=>{s.reminders=s.reminders.filter(r=>r.id!==id);}))openSheet({type:'reminders'});});break;
        case 'week-step':datePager?.advance(Number(id));break;
        case 'week-day':if(id<=M.today()&&M.weekFor(id)===ui.screenWeek){ui.weekDay=ui.weekDay===id?null:id;updateScreen();pulse('tick');}break;
        case 'screen-today':jumpWeek(M.today());break;
        case 'go':if(id!==ui.page){go(id);pulse();}break;
        case 'filter':ui.filter=id;draw();break;
        case 'movement':
            if(M.today()<'2027-01-01'){notice(I18n.t('msg_transactions_start_on_january_1_2027'));break;}
            openSheet({type:'movement',id});break;
        case 'delete-movement':
            confirmAction(I18n.t('msg_delete_this_transaction'),I18n.t('msg_your_balance_will_be_recalculated'),I18n.t('msg_delete'),()=>saveMovement(null,id));break;
        case 'goal':openSheet({type:'detail',id});break;
        case 'new-goal':showEdit(null);break;
        case 'edit-goal':showEdit(V.goal(state,id));break;
        case 'delete-goal':confirmAction(I18n.t('msg_delete_this_goal'),I18n.goal(V.goal(state,id)).title+` ${I18n.t('msg_will_be_removed_its_history_will_be_kept')}`,I18n.t('msg_delete'),()=>{
            if(mutate(s=>{s.goals=s.goals.filter(g=>g.id!==id);s.reminders=s.reminders.filter(r=>r.target!=='goal/'+id);})){closeSheet(true);draw();notice(I18n.t('msg_goal_deleted'));}
        });break;
        case 'step':{
            const gid=sheet.id;
            if(goalChange(gid,s=>{s.checks[gid]||={};s.milestoneDone[gid]||={};const done=!(s.checks[gid][id]);s.checks[gid][id]=done;if(done){s.reminderActivityDates||={};s.reminderActivityDates[gid]=M.today();}if(done)s.milestoneDone[gid][id]=M.today();else delete s.milestoneDone[gid][id];})){
                draw();sheetHTML({act,id});const target=[...body.querySelectorAll('.step-row')].find(r=>r.dataset.id===id);target?.classList.add('checked-now');
                if(!reduced())for(const circle of document.querySelectorAll('.milestone-ring [data-step-id="'+CSS.escape(id)+'"]')){
                    circle.animate([{stroke:state.checks[gid][id]?'var(--line)':'var(--accent)'},{stroke:getComputedStyle(circle).stroke}],{duration:240});}
                notice(state.checks[gid][id]?I18n.t('msg_milestone_completed'):I18n.t('msg_completion_undone'));
            }break;
        }
        case 'append-step':case 'move-up':case 'move-down':case 'remove-step':editStep(act,id);break;
        case 'goal-count':{
            const gid=sheet.id,delta=Number(id);
            if(goalChange(gid,s=>{if(delta>0){s.reminderActivityDates||={};s.reminderActivityDates[gid]=M.today();}if(gid==='books'||gid==='trips'){if(delta>0)s[gid].push({title:(gid==='books'?`${I18n.t('msg_book')} `:`${I18n.t('msg_trip')} `)+(s[gid].length+1),date:M.today()});else if(s[gid].length)s[gid].pop();}else{
                const g=V.goal(s,gid);g.countDates||=[];
                if(delta>0)g.countDates.push(M.today());else if(s.counts[gid]>0)g.countDates.pop();else return false;
                s.counts[gid]=Math.max(0,Number(s.counts[gid]||0)+delta);
            }})){draw();sheetHTML({act,id});notice(I18n.t('msg_counter_updated'));}break;
        }
        case 'habit-minus':case 'habit-plus':countToday(id,act==='habit-plus'?1:-1);break;
        case 'resume-lift':bridge?.resumeLift?.();break;
        case 'open-strength':bridge?.openStrength?.();break;
        case 'habit-view':ui.habit=id;ui.habitDay=M.today();ui.habitMonth=ui.habitDay.slice(0,7);go('habits');break;
        case 'pick-habit':openSheet({type:'pick-habit'});break;
        case 'choose-habit':if(id!==ui.habit)pulse();ui.habit=id;closeSheet(true);draw();break;
        case 'cal-month':shiftCal(Number(id));break;
        case 'cal-day':ui.habitDay=id;refreshCalendar(0);break;
        case 'cal-delta':{
            const old=M.manualDaily(state,ui.habit,ui.habitDay),n=M.clamp(old+Number(id),0,Math.max(99,old));
            if(old!==n&&setHabit(ui.habit,ui.habitDay,n)){draw();view.querySelector('.day[aria-pressed=true] span')?.classList.add('changed-value');notice(n?I18n.t('msg_activity_updated'):I18n.t('msg_activity_removed'));}break;
        }
        case 'edit-activity':openSheet({type:'activity'});break;
        case 'habit-target':openSheet({type:'habit-target',id});break;
        case 'period':changeWeightPeriod(id);break;
        case 'point':selectPoint(pointIndex+Number(id));pulse('tick');break;
        case 'weigh':openSheet({type:'weigh',id});break;
        case 'delete-weight':confirmAction(I18n.t('msg_delete_this_weigh_in'),V.dateLong(id)+' · '+V.weightText(state.weight.find(r=>r.date===id)?.value)+' kg',I18n.t('msg_delete'),()=>{
            if(mutate(s=>{s.weight=s.weight.filter(r=>r.date!==id);})){closeSheet(true);draw();notice(I18n.t('msg_weigh_in_deleted'));}
        });break;
        case 'manual':openSheet({type:act,id:id||M.today()});break;
        case 'manual-remove':if(mutate(s=>{delete s.screenOverrides[id];s.screen=s.screen.filter(r=>r.date!==id||r.source==='android');})){closeSheet(true);draw();notice(I18n.t('msg_correction_removed'));}break;
        case 'screen-date':case 'report-date':case 'cal-date':case 'source':case 'exclusions':case 'all-apps':case 'recoveries':case 'archive-screen':openSheet({type:act});break;
        case 'report-month':ui.report=M.shiftMonth(ui.report,Number(id));draw(true);break;
        case 'note':openSheet({type:'note',week:M.weekFor(M.today()),dirty:false});break;
        case 'goal-analysis':case 'review-info':case 'nutrition-info':case 'weight-log':case 'reminder-log':case 'reminder-info':{
            const parent=sheet;
            if(parent){parent.scrollY=dialog.scrollTop;parent.draftNodes=[...body.childNodes];}
            openSheet({type:act,id,parent});break;
        }
        case 'more-history':sheet.limit=Number(id);sheetHTML();break;
        case 'export':
            if(bridge?.exportFull)bridge.exportFull(JSON.stringify(state,null,2));
            else exportRaw(JSON.stringify(state,null,2));
            break;
        case 'export-recovery':try{exportRaw(bridge?.loadRecovery?bridge.loadRecovery(id):localStorage.getItem(id));}catch{error(I18n.t('msg_recovery_copy_unavailable'));}break;
        case 'open-protection':if(bridge?.openProtection)bridge.openProtection();else notice(I18n.t('msg_available_in_the_android_app'));break;
        case 'usage-settings':if(bridge?.openUsageAccessSettings)bridge.openUsageAccessSettings();else notice(I18n.t('msg_available_in_the_android_app'));break;
        case 'sync':if(!ui.syncing){sync(true);if(ui.syncing)sheetHTML();}break;
        case 'reset':confirmAction(I18n.t('msg_reset_data'), I18n.t('msg_a_recovery_copy_will_be_kept_defaults_will_r'),I18n.t('msg_reset'),()=>{
            if(persist(M.fresh(),{protect:true})){pendingNative=null;closeSheet(true,false);go('home');notice(I18n.t('msg_data_reset'));}
        });break;
    }
}
function submitted(form){
    const get=k=>form.elements.namedItem(k)?.value??'',num=k=>get(k).trim()===''?NaN:Number(get(k));
    const finish=message=>{closeSheet(true);draw();notice(message);};
    const saveWeight=(date,value,origin)=>{
        if(goalChange('weight',s=>{if(origin&&origin!==date)s.weight=s.weight.filter(r=>r.date!==origin);s.reminderActivityDates||={};s.reminderActivityDates.weight=date;M.upsert(s.weight,date,Math.round(value*10)/10);})){pointDate=date;finish(I18n.t('msg_weigh_in_saved'));}
    };
    if(form.dataset.form.startsWith('food-')){food.submit(form);return;}
    switch(form.dataset.form){
        case 'movement':{
            const id=sheet.id,date=get('date'),amount=get('amount').trim().replace(',','.');
            if(!M.validDay(date)||!date.startsWith('2027-')||date>M.today()){error(I18n.t('msg_choose_today_or_an_earlier_date_in_2027'));break;}
            if(!/^\d{1,9}(?:\.\d{1,2})?$/.test(amount)||Number(amount)<=0){error(I18n.t('msg_enter_a_positive_amount_with_up_to_two_decim'));break;}
            const cents=Math.round(Number(amount)*100)*(get('direction')==='out'?-1:1);
            const row={id:id||unique('saving'),date,cents,category:get('category'),note:get('note').trim()};
            if(!M.validMovement(row)){error(I18n.t('msg_check_the_fields'));break;}
            if(state.savings.some(r=>r.id!==id&&r.cents===cents&&r.date===date&&r.category===row.category)){
                confirmAction(I18n.t('msg_similar_transaction'), I18n.t('msg_same_date_category_and_amount_save_another_t'), I18n.t('msg_save'),()=>saveMovement(row,id));
            }else saveMovement(row,id);
            break;
        }
        case 'reduction':{const p=num('percent');if(!Number.isInteger(p)||p<1||p>50){error(I18n.t('msg_choose_a_percentage_from_1_to_50'));break;}if(mutate(s=>{s.screenReduction=p;}))finish(I18n.t('msg_goal_saved'));break;}
        case 'reminder-edit':{
            const target=get('target'),title=Reminders.activities(state,true).find(x=>x[0]===target)?.[1];
            const old=state.reminders.find(r=>r.id===sheet.id);
            const row={id:old?.id||unique('rem'),target,title,days:new FormData(form).getAll('weekday').map(Number),time:get('time'),weeks:num('weeks'),anchor:old?.anchor||M.today(),enabled:old?.enabled??true};
            if(!Reminders.valid([row])){error(I18n.t('msg_choose_an_activity_time_and_at_least_one_day'));break;}
            if(mutate(s=>{const i=s.reminders.findIndex(r=>r.id===row.id);if(i<0)s.reminders.push(row);else s.reminders[i]=row;})){
                openSheet({type:'reminders'});if(row.enabled&&!bridge?.notificationsEnabled?.())bridge?.requestNotifications?.();
            }break;
        }
        case 'goal':{
            const g=M.clone(sheet.draft);g.title=String(g.title||'').trim();g.sub=String(g.sub||'').trim();g.icon=String(g.icon||'').trim()||'🎯';
            if(!g.title||g.title.length>100){error(I18n.t('msg_enter_a_name_between_1_and_100_characters'));return;}
            if(g.startDate&&(!M.validDay(g.startDate)||g.deadline&&g.startDate>g.deadline)){error(I18n.t('msg_check_the_start_and_end_dates'));return;}
            if(g.deadline&&!M.validDay(g.deadline)){error(I18n.t('msg_invalid_deadline'));return;}
            if(g.kind==='steps'){if(!g.milestones?.length||g.milestones.some(m=>!m.text?.trim()||m.due&&!M.validDay(m.due))){error(I18n.t('msg_complete_each_milestone_and_check_the_dates'));return;}g.milestones.forEach(m=>m.text=m.text.trim());}
            else{g.target=Number(g.target);if(!Number.isFinite(g.target)||g.target<=0||g.target>100000){error(I18n.t('msg_enter_a_target_greater_than_zero_and_up_to_1'));return;}
                if(g.kind==='weight'){g.start=Number(g.start);if(!Number.isFinite(g.start)||g.start<=0){error(I18n.t('msg_enter_a_valid_starting_weight'));return;}}}
            if(goalChange(g.id,s=>{const i=s.goals.findIndex(x=>x.id===g.id);if(i<0)s.goals.push(g);else s.goals[i]=g;})){draw();openSheet({type:'detail',id:g.id});notice(I18n.t('msg_goal_saved'));}break;
        }
        case 'weigh':{
            const d=get('date'),v=num('value'),origin=sheet.id;
            if(!M.validDay(d)||!Number.isFinite(v)||v<30||v>250){error(I18n.t('msg_enter_a_date_and_a_weight_between_30_and_250'));return;}
            if(origin!==d&&state.weight.some(x=>x.date===d))confirmAction(`${I18n.t('msg_replace_weigh_in_for')} `+V.dateLong(d)+' ?', `${I18n.t('msg_new_weight')} `+V.weightText(v)+' kg.',I18n.t('msg_replace'),()=>saveWeight(d,v,origin));
            else saveWeight(d,v,origin);break;
        }
        case 'activity':case 'habit-target':{
            const n=num('count'),target=sheet.type==='habit-target';
            if(!Number.isInteger(n)||n<(target?1:0)||n>99){error(target?I18n.t('msg_enter_a_target_from_1_to_99'):I18n.t('msg_enter_a_number_from_0_to_99'));return;}
            const ok=target?mutate(s=>{
                const id=sheet.id,previous=s.habitTargets[id]||M.habitDefs.find(h=>h.id===id).target;
                if(n!==previous){
                    s.habitTargetHistory||={};const history=s.habitTargetHistory[id]||=[];
                    const week=M.weekFor(M.today()),entry=history.find(x=>x.week===week);
                    if(entry)entry.target=n;else history.push({week,target:n,previous});
                }
                s.habitTargets[id]=n;
            }):setHabit(ui.habit,ui.habitDay,n);
            if(ok)finish(I18n.t('msg_saved'));break;
        }
        case 'exclusions':{
            const settings=new FormData(form),allowed=new Set(M.exclusionOptions(state).map(([id])=>id));
            if(mutate(s=>{
                s.screenExclusions=settings.getAll('excluded').filter(id=>allowed.has(id));
            }))finish(I18n.t('msg_screen_time_settings_saved'));break;
        }
        case 'manual':{
            const d=get('date'),h=Number(get('hours')),m=Number(get('minutes'));
            if(!M.validDay(d)||d>M.today()){error(I18n.t('msg_choose_today_or_an_earlier_date'));return;}
            if((!get('hours')&&!get('minutes'))||!Number.isInteger(h)||!Number.isInteger(m)||h<0||h>25||m<0||m>59||h+m/60>25){error(I18n.t('msg_enter_a_duration_between_0_and_25_hours'));return;}
            if(goalChange('screen',s=>{s.screenOverrides[d]=h+m/60;})){
                if(ui.page==='screen'){ui.screenWeek=M.weekFor(d);ui.weekDay=d;}
                finish(I18n.t('msg_duration_saved'));
            }break;
        }
        case 'screen-date':{
            const d=get('date');if(!M.validDay(d)||d>M.today()){error(I18n.t('msg_choose_today_or_an_earlier_date'));return;}
            closeSheet(true);
            jumpWeek(d);
            break;
        }
        case 'cal-date':{
            const month=get('month');if(!M.validDay(month+'-01')){error(I18n.t('msg_invalid_month'));return;}
            const direction=month.localeCompare(ui.habitMonth);ui.habitMonth=month;ui.habitDay=month===M.today().slice(0,7)?M.today():month+'-01';
            closeSheet(true);refreshCalendar(direction);break;
        }
        case 'report-date':{
            const m=get('month');if(!M.validDay(m+'-01')){error(I18n.t('msg_invalid_month'));return;}ui.report=m;closeSheet(true);draw(true);break;
        }
        case 'note':{
            const week=sheet.week,value=get('note');if(mutate(s=>{s.notes[week]=value;}))finish(I18n.t('msg_weekly_note_saved'));break;
        }
    }
}
document.addEventListener('click',e=>{
    if(e.target===dialog){const r=dialog.getBoundingClientRect();if(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom)back();return;}
    const n=e.target.closest('[data-act]');if(!n||n.disabled)return;
    const set=n.closest('.segments'),origin=set?.querySelector('[aria-pressed=true]')?.getBoundingClientRect();
    const act=n.dataset.act;
    handle(act,n.dataset.id,n);
    if(origin&&!reduced()){
        const next=view.querySelector('.segments [data-act="'+CSS.escape(act)+'"][aria-pressed=true]');
        if(next){
            const dx=origin.left-next.getBoundingClientRect().left;
            if(dx)next.animate([{transform:'translateX('+dx+'px)'},{transform:'none'}],{duration:255,easing:spring,pseudoElement:'::before'});
        }
    }
    if(act==='filter'||act==='choose-habit')enter(view.querySelector('.grouped,.calendar'),0,10);
});
document.addEventListener('submit',e=>{if(e.target.matches('form[data-form]')){e.preventDefault();submitted(e.target);}});
body.addEventListener('input',e=>{
    const el=e.target;if(sheet&&el.closest('form'))sheet.dirty=true;if(el.name==='quantity')food.refresh(el.form);if(el.type==='checkbox')return;updateDraft(el);
    if(sheet?.type==='note'&&el.name==='note'){sheet.dirty=true;sheet.noteDraft=el.value;}
    else if(sheet&&sheet.type!=='edit'&&el.name&&el.name!=='week-date'){sheet.values||={};sheet.values[el.name]=el.value;}
});
body.addEventListener('change',e=>{
    if(sheet&&e.target.closest('form'))sheet.dirty=true;
    if(e.target.name==='item')food.refresh(e.target.form,true);
    updateDraft(e.target);
    if(sheet?.type==='manual'&&e.target.name==='date'&&M.validDay(e.target.value)&&e.target.value<=M.today())
        openSheet({type:'manual',id:e.target.value});
    if(sheet?.type==='edit'&&e.target.name==='kind')sheetHTML();
    if(sheet?.type==='note'&&e.target.name==='week-date'&&M.validDay(e.target.value)){
        const week=M.weekFor(e.target.value),old=sheet;if(week===old.week)return;
        if(old.dirty){old.noteDraft=body.querySelector('textarea')?.value;confirmAction(I18n.t('msg_switch_weeks'), I18n.t('msg_your_draft_for_this_week_will_be_lost'),I18n.t('msg_switch'),()=>openSheet({type:'note',week,dirty:false}));}
        else openSheet({type:'note',week,dirty:false});
    }
});
document.addEventListener('keydown',e=>{
    if(e.target.id==='weight-plot'&&['ArrowLeft','ArrowRight','Home','End'].includes(e.key)){e.preventDefault();selectPoint(e.key==='Home'?0:e.key==='End'?graph.points.length-1:pointIndex+(e.key==='ArrowRight'?1:-1));}
    else if(e.target.matches('g[data-act]')&&[' ','Enter'].includes(e.key)){e.preventDefault();handle(e.target.dataset.act,e.target.dataset.id);}
});
dialog.addEventListener('cancel',e=>{e.preventDefault();back();});
$('#backup-file').addEventListener('change',async e=>{const file=e.target.files?.[0];if(file){try{importBackup(await file.text());}catch{notice(I18n.t('msg_couldn_t_read_the_file'));}}e.target.value='';});
document.addEventListener('change',e=>{if(e.target.matches('[data-food-date]')&&M.validDay(e.target.value)&&e.target.value<=M.today()){datePager?.move(e.target.value);}});
function weightGraph(){
    if(seriesRows!==state.weight){seriesRows=state.weight;series=C.weightSeries(state.weight);}
    const goal=V.goal(state,'weight');
    return C.weightWindow(series,ui.period,M.today(),Number(goal?.target||65),goal?goal.deadline:'2027-10-31');
}
function prepare(page){
    const el=document.createElement('main');el.dataset.page=page;el.className='neighbor';el.tabIndex=-1;el.inert=true;
    const preparedGraph=page==='weight'?weightGraph():null;
    el.innerHTML=preparedGraph?V.weight(state,ui,preparedGraph,false):V[page](state,ui);
    if(preparedGraph?.points.length){
        const i=preparedGraph.points.findIndex(p=>p.date===pointDate);
        paintPoint(preparedGraph,el,i<0?preparedGraph.points.length-1:i);
    }
    return {el,graph:preparedGraph};
}
function commitSwipe(page,panel){
    pulse();
    scrollPositions.set(ui.page,scroll.scrollTop);
    view.remove();view=panel.el;view.classList.remove('neighbor');view.style.removeProperty('left');view.style.removeProperty('top');
    view.id='view';view.inert=false;ui.page=page;graph=panel.graph;
    if(graph?.points.length){const i=graph.points.findIndex(p=>p.date===pointDate);selectPoint(i<0?graph.points.length-1:i);}
    chrome();connectChart();
    scroll.scrollTop=scrollPositions.get(page)||0;pager.invalidate();flushNative();
}
CapGestures.scrub($('#navigation'),reduced);
const motion=CapGestures.sheetMotion(dialog,$('#sheet-shade'),back,reduced);
const pager=CapGestures.install({stage,dialog,ui,section,go,prepare,commit:commitSwipe,rest:flushNative,position:page=>scroll.scrollTop-(scrollPositions.get(page)||0),reduced});
function navigateReminder(key){
    if(!state)return;
    const id=key.slice(key.indexOf('/')+1);
    if(key.startsWith('widget/')){
        if(id==='weigh'){go('weight');handle('weigh');}
        else if(id==='nutrition'||id==='food-entry'){
            ui.foodDay=M.today();go('nutrition');
            if(id==='food-entry')handle('food-entry');
        }else if(id==='screen'){ui.screenWeek=M.weekFor(M.today());ui.weekDay=null;go('screen');}
        else if(id==='habits')handle('habit-view','gym');
        else if(['home','weight','goals'].includes(id))go(id);
        return;
    }
    if(key.startsWith('habit/')&&M.habitDefs.some(h=>h.id===id))handle('habit-view',id);
    else if(key.startsWith('goal/')&&V.goal(state,id)){go('goals');handle('goal',id);}
};
window.capReminderOpen=key=>{
    if(sheet?.dirty){confirmAction(I18n.t('msg_open_reminder'),I18n.t('msg_your_draft_will_be_lost_la_saisie_en_cou'),I18n.t('msg_open'),()=>navigateReminder(key));return;}
    navigateReminder(key);
};
window.capPermissionChanged=()=>{if(sheet?.type==='reminders')sheetHTML();};
setInterval(()=>{if(!document.hidden&&ui.page==='screen'&&!sheet)sync();},60000);
function refreshLanguage(){
    I18n.apply();
    $('#brandbar').dataset.key='';
    $('#sections').replaceChildren();$('#sections').dataset.active='';
    $('#navigation').dataset.active='';
    const y=scroll.scrollTop;
    draw();
    scroll.scrollTop=y;
    if(sheet&&!sheet.dirty)sheetHTML();
}
window.capLanguageChanged=()=>{if(I18n.sync())refreshLanguage();};
window.addEventListener('languagechange',window.capLanguageChanged);
I18n.apply();

readState();if(state&&(!raw||protectNext))persist(state);refreshMotion();ui.access=access();draw(true);if(ui.access)sync();
})();
