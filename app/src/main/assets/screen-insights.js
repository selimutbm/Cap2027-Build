const ScreenInsights=(()=>{
'use strict';
const M=CapModel,V=CapViews;
const categories=()=>[I18n.t('msg_games'),I18n.t('msg_audio'),I18n.t('msg_video'),I18n.t('msg_images'),I18n.t('msg_social'),I18n.t('msg_news'),I18n.t('msg_maps'),I18n.t('msg_productivity')];
function analyze(s,now=M.today()){
 const end=M.plusDays(now,-1),start=M.plusDays(end,-14);
 const days=Object.values(s.usageDays).filter(d=>d.date>=start&&d.date<=end&&!d.partialStart);
 const totals=new Map(),groups=new Map();
 for(const d of days)for(const b of d.buckets){
   const inBucket=new Set();
   for(const pkg of b.packages){
     if(M.isExcluded(s,pkg))continue;
     totals.set(pkg,(totals.get(pkg)||0)+b.millis);
     const cat=categories()[s.usageCategories?.[pkg]];
     if(cat)inBucket.add(cat);
   }
   for(const cat of inBucket)groups.set(cat,(groups.get(cat)||0)+b.millis);
 }
 const ranked=map=>[...map].sort((a,b)=>b[1]-a[1]);
 return {days:days.length,apps:ranked(totals).slice(0,3),groups:ranked(groups),start,end};
}
const cache=new WeakMap();
function series(s){
 if(!cache.has(s)){
    const rows=new Map(M.screenRows(s).map(r=>[r.date,r]));
    const target=V.goal(s,'screen')?.target||4;
    let peak=target;for(const r of rows.values())peak=Math.max(peak,r.value);
    cache.set(s,{rows,target,max:Math.max(2,Math.ceil(peak/2)*2)});
 }
 return cache.get(s);
}
function range(s,u,now=M.today()){
 const monday=u.screenWeek,end=M.plusDays(monday,6);
 const {rows,target}=series(s);
 const day=u.weekDay>=monday&&u.weekDay<=end&&u.weekDay<=now?u.weekDay:null;
 const complete=new Set();
 // Compare only like weekdays with measured, finished days on both sides.
 let under=0,pairs=0,current=0,previous=0;
 for(let i=0;i<7;i++){
    const date=M.plusDays(monday,i),row=rows.get(date);
    if(!M.completeScreenDay(s,row,now))continue;
    complete.add(date);
    if(row.value<target)under++;
    const prior=rows.get(M.plusDays(date,-7));
    if(!M.completeScreenDay(s,prior,now))continue;
    pairs++;current+=Number(row.value);previous+=Number(prior.value);
 }
 const change=pairs>=2&&previous>0?100*(current-previous)/previous:null;
 const value=day?(rows.get(day)?.value??null):M.mean([...complete].map(d=>rows.get(d)));
 const apps=M.appTotals(s,day||monday,day||end,day?null:complete)
    // Filter after aggregation. Allow only floating point noise at exactly 60 s.
    .filter(app=>app.hours*3600 >= 60-1e-12);
 const period=monday.slice(0,7)===end.slice(0,7)?(I18n.en?M.dateLabel(monday)+' – '+Number(end.slice(-2)):Number(monday.slice(-2))+' – '+M.dateLabel(end)):M.dateLabel(monday)+' – '+M.dateLabel(end);
 return {day,apps,value,period,count:complete.size,under,change,pairs,partial:day&&day<now&&rows.get(day)?.source==='android'&&!complete.has(day)};
}
function weekPage(s,start,selected){
 const {rows,target,max}=series(s),today=M.today(),names=[I18n.t('msg_mon_lun'),I18n.t('msg_tue_mar'),I18n.t('msg_wed_mer'),I18n.t('msg_thu_jeu'),I18n.t('msg_fri_ven'),I18n.t('msg_sat_sam'),I18n.t('msg_sun_dim')];
 return '<div class="week-bars">'+names.map((name,i)=>{
    const date=M.plusDays(start,i),future=date>today,value=rows.get(date)?.value;
    const bar=future?'':value==null?'<span class="week-empty">–</span>':
      (value>target?`<i class="week-over" style="height:${100*(value-target)/max}%"></i>`:'')+
      `<i class="week-base" style="height:max(2px,${100*Math.min(value,target)/max}%)"></i>`;
    return `<button ${V.attr('week-day',date)} ${future?'disabled':''} aria-pressed="${selected===date}" aria-label="${V.weekday(date)}, ${future?I18n.t('msg_upcoming_a_venir_alt'):value==null?I18n.t('msg_no_measurements'):M.fmtH(value)}"><span class="week-stick">${bar}</span><span>${name}</span><span class="week-num">${Number(date.slice(-2))}</span></button>`;
 }).join('')+'</div>';
}
function chart(s,u){
 const {max,target}=series(s);
 const grid=[max,max/2,0].map(v=>`<i class="week-line" style="top:${100*(1-v/max)}%"><small>${M.fmt(v)} h</small></i>`).join('');
 const pages=`<div class="date-pager week-pager" aria-label="${I18n.t('msg_monday_to_sunday')}"><div class="date-page" data-date="${u.screenWeek}">${weekPage(s,u.screenWeek,u.weekDay)}</div></div>`;
 return `<div class="week-chart"><div class="week-frame"><div class="week-lines">${grid}<i class="week-line week-target" style="top:${100*(1-target/max)}%"></i></div>${pages}</div></div>`;
}
return {analyze,chart,weekPage,range};
})();
