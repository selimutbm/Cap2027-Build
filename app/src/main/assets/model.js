/* Store and calendar calculations shared by the WebView and regression tests. */
const CapModel = (() => {
'use strict';
const KEY='cap2027_v2', COLORS=['#6ef0bd','#85bcff','#ffce86','#c5b5ff','#ffb3bc','#a9d9ff','#f0b98a'];
const defaults=[
{id:'weight',kind:'weight',icon:'💪',title:I18n.base('msg_sample_0'),sub:I18n.base('msg_sample_1'),target:65,start:55,deadline:'2027-10-31',color:COLORS[0]},
{id:'screen',kind:'screen',icon:'📵',title:I18n.base('msg_sample_2'),sub:I18n.base('msg_sample_3'),target:4,color:COLORS[1]},
{id:'projecta',kind:'steps',icon:'📌',title:I18n.base('msg_sample_4'),sub:'Lab',color:COLORS[2],milestones:[I18n.base('msg_sample_5'),I18n.base('msg_sample_6'),I18n.base('msg_sample_7'),I18n.base('msg_sample_8')]},
{id:'projectb',kind:'steps',icon:'🚀',title:I18n.base('msg_sample_9'),sub:I18n.base('msg_sample_10'),color:COLORS[3],milestones:[
    I18n.base('msg_sample_11'),
    I18n.base('msg_sample_12'),
    I18n.base('msg_sample_13'),
    I18n.base('msg_sample_14'),
    I18n.base('msg_sample_15'),
    I18n.base('msg_sample_16'),
    I18n.base('msg_sample_17')
].map((text,i)=>({text,id:'projectb_2027_'+i}))},
{id:'projectc',kind:'steps',icon:'🧩',title:I18n.base('msg_sample_18'),sub:I18n.base('msg_sample_19'),color:COLORS[4],milestones:[I18n.base('msg_sample_20'),I18n.base('msg_sample_21'),I18n.base('msg_sample_22'),I18n.base('msg_sample_23'),I18n.base('msg_sample_24'),I18n.base('msg_sample_25')]},
{id:'books',kind:'count',icon:'📚',title:I18n.base('msg_sample_26'),sub:I18n.base('msg_sample_27'),target:12,color:COLORS[5]},
{id:'trips',kind:'count',icon:'✈️',title:I18n.base('msg_sample_28'),sub:I18n.base('msg_sample_27'),target:2,color:COLORS[6]},
{id:'savings',kind:'savings',title:I18n.base('msg_sample_29'),unit:'€',start:0,target:1200,startDate:'2027-01-01',deadline:'2027-12-31',color:COLORS[0]}
];
const habitDefs=[{id:'gym',icon:'🏋️',title:I18n.base('msg_workout'),target:2,unit:I18n.base('msg_workouts')},{id:'practice',icon:'🗣️',title:I18n.base('msg_sample_30'),target:6,unit:I18n.base('msg_days')},{id:'reading',icon:'📖',title:I18n.base('msg_reading'),target:2,unit:I18n.base('msg_days')}];
const exclusionGroups=[
    {id:'@sampleplayer',label:'Sample Media',labels:['sample media','sample player']},
    {id:'@maps',label:'Maps',packages:['com.google.android.apps.maps']},
    {id:'@phone',label:'Téléphone',packages:['com.samsung.android.dialer','com.google.android.dialer','com.android.dialer'],labels:['téléphone','phone']},
    {id:'@switch',label:'Smart Switch',packages:['com.sec.android.easyMover','com.sec.android.easyMover.Agent'],labels:['smart switch']},
    {id:'@voice',label:'Voice',packages:['com.google.android.apps.googlevoice'],labels:['voice']}
];
const hourMs=3600000;
const initial=()=>({version:2,savings:[],theme:'system',nutrition:{profile:null,entries:[],foods:[],recipes:[],favorites:[]},reminders:[],screenReduction:10,usageCategories:{},weight:[],screen:[],goals:JSON.parse(JSON.stringify(defaults)),checks:{},milestoneDone:{},counts:{},books:[],trips:[],habits:{},habitTargets:{},habitDaily:{},appUsage:[],notes:{},screenAlgoVersion:3,usageDays:{},usageLabels:{},screenOverrides:{},screenExclusions:exclusionGroups.map(group=>group.id),updatedAt:''});
const clone=x=>JSON.parse(JSON.stringify(x));
const esc=x=>String(x==null?'':x).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const today=()=>{const d=new Date();return d.getFullYear()+'-'+String(d.getMonth()+1).padStart(2,'0')+'-'+String(d.getDate()).padStart(2,'0')};
const fmt=n=>Number(n).toLocaleString(I18n.locale,{maximumFractionDigits:1});
const dateLabel=s=>{const d=new Date(s+'T12:00:00');return Number.isNaN(d.getTime())?s:d.toLocaleDateString(I18n.locale,{day:'numeric',month:'short'})};
const clamp=(x,a,b)=>Math.min(b,Math.max(a,x));
const sorted=a=>(a||[]).slice().sort((x,y)=>x.date.localeCompare(y.date));
const latest=a=>{let last=null;for(const p of a||[])if(!last||p.date>=last.date)last=p;return last?last.value:null;};
const dayPattern = /^\d{4}-\d{2}-\d{2}$/;
const isMap = v => v !== null && typeof v === 'object' && !Array.isArray(v);
const own = (o,k) => Object.prototype.hasOwnProperty.call(o,k);
function isoAt(d) {
    return d.getFullYear()+'-'+String(d.getMonth()+1).padStart(2,'0')+'-'+String(d.getDate()).padStart(2,'0');
}
function validDay(s) {
    return typeof s==='string' && dayPattern.test(s) && isoAt(new Date(s+'T12:00:00'))===s;
}
function plusDays(s,n) {
    const d=new Date(s+'T12:00:00'); d.setDate(d.getDate()+n); return isoAt(d);
}
function weekFor(s) {
    const d=new Date(s+'T12:00:00'); return plusDays(s,-((d.getDay()+6)%7));
}
function shiftMonth(s,delta) {
    const d=new Date(s+'-15T12:00:00'); d.setMonth(d.getMonth()+delta); return isoAt(d).slice(0,7);
}
function monthName(s) { return new Date(s+'-15T12:00:00').toLocaleDateString(I18n.locale,{month:'long',year:'numeric'}); }
function check(condition) { if(!condition) throw Error(I18n.t('msg_invalid_backup_format')); }
function stableID(id) {return typeof id==='string' && id.length>0 && !['__proto__','prototype','constructor'].includes(id);}
const categories={savings:I18n.base('msg_savings'),pea:'PEA',investment:I18n.base('msg_other_investment')};
const currency=()=>new Intl.NumberFormat(I18n.locale,{style:'currency',currency:'EUR',minimumFractionDigits:0,maximumFractionDigits:2});
const euros=value=>currency().format(value);
function validMovement(row){
    return isMap(row)&&stableID(row.id)&&validDay(row.date)&&row.date.startsWith('2027-')&&
        Number.isSafeInteger(row.cents)&&row.cents!==0&&Math.abs(row.cents)<=99999999999&&
        own(categories,row.category)&&typeof row.note==='string';
}
function savingsNet(s,until=today()){
    return s.savings.reduce((n,r)=>r.date<=until?n+r.cents:n,0)/100;
}
function savingsPercent(s,g){
    const value=savingsNet(s)*100/g.target;
    return value<100?Math.min(99.9,value):value;
}
function migratePlan(s){
    const archive={goals:[],reminders:[],habits:{},habitDaily:{}};
    const active=new Set(defaults.map(g=>g.id));
    const previous=new Map(s.goals.map(g=>[g.id,g]));
    const oldNames={};
    function archiveStep(id,m){
        const record={...m,checked:s.checks[id]?.[m.id],date:s.milestoneDone[id]?.[m.id]};
        delete s.checks[id]?.[m.id];
        delete s.milestoneDone[id]?.[m.id];
        return record;
    }
    for(const g of s.goals){
        if(active.has(g.id))continue;
        archive.goals.push({...g,milestones:g.milestones?.map(m=>archiveStep(g.id,m))});
    }
    s.goals=defaults.map(def=>{
        const old=previous.get(def.id);
        if(!old||def.id==='savings')return clone(def);
        if(old.title===oldNames[def.id])old.title=def.title;
        if(def.id!=='projectb')return old;
        // Match the old wording independently of step order. Keep stable ids, dates and checks.
        const matches=[/First/,/Second/,/Third/,/Fourth/,/Fifth/,/Sixth/,/Seventh/];
        const remaining=new Set(old.milestones||[]);
        const milestones=def.milestones.map((m,i)=>{
            const saved=[...remaining].find(x=>matches[i].test(x.text));
            remaining.delete(saved);
            return {...(saved||m),text:m.text,due:saved?.due||''};
        });
        archive.projectb=[...remaining].map(m=>archiveStep(old.id,m));
        return {...old,kind:'steps',title:def.title,sub:def.sub,milestones};
    });
    for(const key of ['habits','habitDaily']){
        for(const [date,row] of Object.entries(s[key])){
            if(!own(row,'legacyItem'))continue;
            archive[key][date]=row.legacyItem;
            delete row.legacyItem;
        }
    }
    for(const key of ['habitTargets','habitTargetHistory','reminderActivityDates']){
        if(own(s[key]||{},'legacyItem')){
            archive[key]=s[key].legacyItem;
            delete s[key].legacyItem;
        }
    }
    s.reminders=s.reminders.filter(r=>{
        if(r.target==='habit/legacyItem'||(r.target.startsWith('goal/')&&!active.has(r.target.slice(5)))){
            archive.reminders.push(r);return false;
        }
        const g=s.goals.find(x=>'goal/'+x.id===r.target);
        if(g&&['projectb','screen','projecta','trips'].includes(g.id))r.title=g.title;
        return true;
    });
    s.planArchive=archive;
    s.plan2027=1;
}
function upgrade(data) {
    check(isMap(data) && [1,2].includes(data.version));
    // Keep extension fields from earlier exports and later compatible v2 producers.
    const s=Object.assign(initial(),clone(data));
    s.version=2;
    if(!data.goals&&!data.plan2027){
        // Original v1 checkboxes used the six legacy positions even in exports without definitions.
        s.goals.find(g=>g.id==='projectb').milestones=['First','Legacy','Fifth','Sixth','Old','Seventh'];
    }
    check(['light','dark','system'].includes(s.theme) && isMap(s.usageCategories) && Number.isFinite(s.screenReduction) && s.screenReduction>=1 && s.screenReduction<=50);
    if(isMap(s.nutrition)&&!own(s.nutrition,'favorites'))s.nutrition.favorites=[];
    if(typeof Nutrition!=='undefined')check(Nutrition.valid(s.nutrition,validDay));
    if(typeof Reminders!=='undefined')check(Reminders.valid(s.reminders));
    check(['weight','goals','screen','books','trips','habits','checks','notes'].some(k=>own(data,k)));
    if(data.version===2) check(Array.isArray(s.goals) && Array.isArray(s.screen));
    for(const key of ['goals','weight','screen','books','trips','appUsage']) check(Array.isArray(s[key]));
    for(const key of ['checks','milestoneDone','counts','habitTargets','habits','habitDaily','notes']) check(isMap(s[key]));
    for(const p of [...s.weight,...s.screen]) check(isMap(p) && validDay(p.date) && p.value!==null && Number.isFinite(Number(p.value)));
    for(const p of s.appUsage) check(isMap(p) && validDay(p.date) && typeof p.packageName==='string' && Number.isFinite(Number(p.hours)));
    for(const key of ['usageDays','usageLabels','screenOverrides']) check(isMap(s[key]));
    check(Array.isArray(s.screenExclusions));
    check(s.screenExclusions.every(id=>typeof id==='string'));
    for(const [date,day] of Object.entries(s.usageDays)) check(validUsageDay(day) && date===day.date);
    for(const label of Object.values(s.usageLabels)) check(typeof label==='string');
    for(const [date,hours] of Object.entries(s.screenOverrides)) check(validDay(date) && Number.isFinite(hours) && hours>=0 && hours<=25);
    for(const key of ['habits','habitDaily','milestoneDone']) for(const row of Object.values(s[key])) check(isMap(row));
    if(data.version===2 && data.screenAlgoVersion!==3) {
        const stale=s.screen.filter(x=>x.source==='android');
        if(stale.length) s.archivedScreen=[...(Array.isArray(s.archivedScreen)?s.archivedScreen:[]),...stale];
        s.screen=s.screen.filter(x=>x.source!=='android');
    }
    if(s.habitTargetHistory!=null){
        check(isMap(s.habitTargetHistory));
        for(const rows of Object.values(s.habitTargetHistory))check(Array.isArray(rows)&&rows.every(r=>isMap(r)&&validDay(r.week)&&Number.isInteger(r.target)&&r.target>0&&Number.isInteger(r.previous)&&r.previous>0));
    }
    s.screenAlgoVersion=3;
    const goalIDs=new Set();
    for(const goal of s.goals) {
        check(isMap(goal) && stableID(goal.id) && !goalIDs.has(goal.id)); goalIDs.add(goal.id);
        check(['weight','screen','count','steps','savings'].includes(goal.kind) && typeof goal.title==='string');
        if(goal.kind==='savings'||goal.id==='savings')check(goal.kind==='savings'&&goal.id==='savings'&&goal.target===1200&&goal.startDate==='2027-01-01'&&goal.deadline==='2027-12-31');
        if(goal.id==='weight' && !own(goal,'deadline')) goal.deadline='2027-10-31';
        if(goal.startDate)check(validDay(goal.startDate));
        if(goal.countDates!=null)check(Array.isArray(goal.countDates)&&goal.countDates.every(validDay));
        if(goal.kind!=='steps') continue;
        check(Array.isArray(goal.milestones));
        const old=s.checks[goal.id]||{}, mapped={...old}, ids=new Set();
        goal.milestones=goal.milestones.map((entry,i)=>{
            const m=typeof entry==='string'?{text:entry}:entry;
            check(isMap(m)); const id=m.id||goal.id+'_step_'+i;
            check(stableID(id) && !ids.has(id)); ids.add(id);
            if(!own(mapped,id) && own(old,String(i))) mapped[id]=old[String(i)];
            return {...m,id,text:String(m.text??''),due:m.due||''};
        });
        // Numeric v1 checks were positions. Leave only stable references after conversion.
        for(const key of Object.keys(old)) if(/^\d+$/.test(key) && !ids.has(key)) delete mapped[key];
        if(own(s.checks,goal.id)||Object.keys(mapped).length) s.checks[goal.id]=mapped;
    }
    check(Array.isArray(s.savings)&&s.savings.every(validMovement)&&new Set(s.savings.map(r=>r.id)).size===s.savings.length);
    if(!data.plan2027)migratePlan(s);
    return s;
}
function fresh() {return upgrade({...initial(),plan2027:1});}
let strengthDays={},strengthSignature='',strengthHabitCache=new WeakMap();
function strengthGym(raw){
    if(raw===strengthSignature)return false;
    try {strengthDays=JSON.parse(raw)||{};} catch {strengthDays={};}
    strengthSignature=raw;strengthHabitCache=new WeakMap();
    return true;
}
function habitDays(s){
    if(!Object.keys(strengthDays).length)return s.habitDaily;
    const cached=strengthHabitCache.get(s);
    if(cached)return cached;
    const rows={...s.habitDaily},undated={};
    for(const day of Object.keys(strengthDays).sort()){
        if(!validDay(day))continue;
        const manual=manualDaily(s,'gym',day);
        const extra=Math.max(0,Number(strengthDays[day])||0)-manual;
        if(extra<=0)continue;
        const week=weekFor(day);
        const overlap=Math.min(extra,undated[week]??Number(s.habits[week]?.gym||0));
        undated[week]=(undated[week]??Number(s.habits[week]?.gym||0))-overlap;
        if(extra>overlap)rows[day]={...rows[day],gym:manual+extra-overlap};
    }
    strengthHabitCache.set(s,rows);
    return rows;
}
function manualDaily(s,id,d){return Number(s.habitDaily[d]?.[id]||0);}
function daily(s,id,d) {return id==='gym'?Number(habitDays(s)[d]?.gym||0):manualDaily(s,id,d);}
function weekly(s,id,d) {
    const start=weekFor(d); let n=Number(s.habits[start]?.[id]||0);
    for(let i=0;i<7;i++) n+=daily(s,id,plusDays(start,i)); return n;
}
function completeScreenDay(s,row,now=today()){
    if(!row||row.date>=now||row.value==null||row.value===''||!Number.isFinite(Number(row.value))||row.value<0||row.value>25)return false;
    const native=s.usageDays[row.date];
    return row.source!=='android'||native?.partialStart===false&&native?.partialEnd===false;
}
function screenDays(s,now=today()) {return sorted(screenRows(s)).filter(p=>completeScreenDay(s,p,now)).slice(-7);}
function mean(rows) {return rows.length?rows.reduce((n,r)=>n+Number(r.value),0)/rows.length:null;}
function weightAvg(s,d) {const start=plusDays(d,-6);return mean(s.weight.filter(p=>p.date>=start&&p.date<=d));}
function trend(s,now=today()) {
    const a=weightAvg(s,now),b=weightAvg(s,plusDays(now,-7));return a==null||b==null?null:Math.round((a-b)*100)/100;
}
function amount(s,g) {return g.id==='books'?s.books.length:g.id==='trips'?s.trips.length:Math.max(0,Number(s.counts[g.id]||0));}
function doneSteps(s,g) {return (g.milestones||[]).filter(m=>s.checks[g.id]?.[m.id]).length;}
function progress(s,g) {
    if(g.kind==='savings')return clamp(savingsNet(s)*100/g.target,0,100);
    let ratio=0;
    if(g.kind==='weight'){const v=latest(s.weight),start=Number(g.start||55),end=Number(g.target||65);ratio=v==null||end===start?0:(v-start)/(end-start);}
    else if(g.kind==='screen'){const v=mean(screenDays(s));ratio=v===null?0:Number(g.target)/Math.max(.1,v);}
    else if(g.kind==='count') ratio=amount(s,g)/Math.max(1,Number(g.target||1));
    else ratio=doneSteps(s,g)/Math.max(1,g.milestones.length);
    return clamp(Math.round(100*ratio),0,100);
}
function reached(s,g){
    if(g.kind==='savings')return savingsNet(s)>=g.target;
    if(g.kind==='steps')return g.milestones.length>0&&doneSteps(s,g)===g.milestones.length;
    if(g.kind==='count')return amount(s,g)>=Number(g.target);
    if(g.kind==='screen'){const avg=mean(screenDays(s));return avg!=null&&avg<=Number(g.target);}
    const v=latest(s.weight);
    return v!=null&&(Number(g.target)>=Number(g.start)?v>=Number(g.target):v<=Number(g.target));
}
function status(s,g,now=today()) {
    if(g.kind==='savings'&&now<g.startDate)return 'À venir';
    if(reached(s,g))return 'Atteints';
    if(g.kind==='steps'&&!doneSteps(s,g)&&g.milestones[0]?.due>now)return 'À venir';
    return 'En cours';
}
function fmtH(hours) {
    if(hours==null||!Number.isFinite(Number(hours))) return '—';
    const m=Math.round(Number(hours)*60);return I18n.en?Math.floor(m/60)+'h '+String(m%60).padStart(2,'0')+'m':Math.floor(m/60)+' h '+String(m%60).padStart(2,'0');
}
function monthHabits(s,month) {
    const habits={};for(const h of habitDefs) habits[h.id]=0;
    for(const source of [habitDays(s),s.habits]) {
        for(const [key,entries] of Object.entries(source)) {
            if(key.startsWith(month)) for(const h of habitDefs) habits[h.id]+=Number(entries[h.id]||0);
        }
    }
    return habits;
}
function monthStats(s,month) {
    const weights=sorted(s.weight.filter(x=>x.date.startsWith(month)));
    const screen=screenRows(s).filter(x=>x.date.startsWith(month)&&completeScreenDay(s,x));
    const habits=monthHabits(s,month);
    const milestones=Object.values(s.milestoneDone).flatMap(Object.values).filter(d=>String(d).startsWith(month)).length;
    const savings=s.savings.filter(r=>r.date.startsWith(month)&&r.date<=today()).reduce((v,r)=>v+r.cents,0)/100;
    return {savings,weights,screenAvg:mean(screen),screenDays:screen.length,habits,milestones};
}
function upsert(arr,date,value,source) {
    const row=arr.find(p=>p.date===date);
    if(row){row.value=value;if(source)row.source=source;}
    else arr.push(source?{date,value,source}:{date,value});
}
function validUsageDay(day) {
    return isMap(day) && validDay(day.date) && Number.isSafeInteger(day.legacyMillis) &&
        day.legacyMillis>=0 && day.legacyMillis<=26*hourMs && Array.isArray(day.buckets) &&
        day.buckets.every(bucket=>isMap(bucket) && Number.isSafeInteger(bucket.millis) && bucket.millis>0 &&
            Array.isArray(bucket.packages) && bucket.packages.length>0 &&
            bucket.packages.every(pkg=>typeof pkg==='string' && pkg.length>0) &&
            new Set(bucket.packages).size===bucket.packages.length) &&
        day.buckets.reduce((total,bucket)=>total+bucket.millis,0)<=day.legacyMillis;
}
function exclusionID(s,pkg) {
    const label=(own(s.usageLabels,pkg)?s.usageLabels[pkg]:'').trim().toLowerCase().replace(/\s+/g,' ');
    return exclusionGroups.find(group=>group.packages?.includes(pkg)||group.labels?.includes(label))?.id||pkg;
}
function isExcluded(s,pkg) {return s.screenExclusions.includes(exclusionID(s,pkg));}
function exclusionOptions(s) {
    const options=new Map(exclusionGroups.map(({id,label})=>[id,I18n.label(label)]));
    const seen=new Set([...Object.keys(s.usageLabels),...s.appUsage.map(row=>row.packageName)]);
    for(const day of Object.values(s.usageDays)) for(const bucket of day.buckets) for(const pkg of bucket.packages) seen.add(pkg);
    for(const pkg of seen) {
        const id=exclusionID(s,pkg);
        if(!options.has(id)) options.set(id,appLabel(pkg,s));
    }
    for(const id of s.screenExclusions) if(!options.has(id)) options.set(id,appLabel(id,s));
    return [...options].sort((a,b)=>a[1].localeCompare(b[1],'fr'));
}
function filteredHours(s,day) {
    return day.buckets.reduce((total,bucket)=>total+(bucket.packages.some(pkg=>!isExcluded(s,pkg))?bucket.millis:0),0)/hourMs;
}
function screenRows(s) {
    const rows=new Map(s.screen.filter(row=>row.source!=='android').map(row=>[row.date,row]));
    for(const day of Object.values(s.usageDays)) {
        if(rows.has(day.date)&&rows.get(day.date).source!=='android') continue;
        rows.set(day.date,{date:day.date,value:filteredHours(s,day),source:'android'});
    }
    for(const [date,value] of Object.entries(s.screenOverrides)) rows.set(date,{date,value,source:'manual'});
    return [...rows.values()];
}
function appTotals(s,start,end,dates=null) {
    const totals=new Map();
    const add=(pkg,hours)=>totals.set(pkg,(totals.get(pkg)||0)+hours);
    for(const row of s.appUsage) {
        if(row.date>=start && row.date<=end && (!dates||dates.has(row.date)) && !s.usageDays[row.date]) add(row.packageName,Number(row.hours));
    }
    for(const day of Object.values(s.usageDays)) {
        if(day.date<start || day.date>end || dates&&!dates.has(day.date)) continue;
        for(const bucket of day.buckets) for(const pkg of bucket.packages) add(pkg,bucket.millis/hourMs);
    }
    return [...totals].map(([pkg,hours])=>({pkg,hours})).sort((a,b)=>b.hours-a.hours);
}
function mergeNative(s,payload) {
    let changed=false;
    for(const [pkg,category] of Object.entries(payload.categories||{})){
        if(Number.isInteger(category)&&category>=0&&s.usageCategories[pkg]!==category){
            Object.defineProperty(s.usageCategories,pkg,{value:category,writable:true,enumerable:true,configurable:true});changed=true;
        }
    }
    for(const [pkg,label] of Object.entries(payload.labels)) {
        if(typeof label==='string' && label && s.usageLabels[pkg]!==label) {
            Object.defineProperty(s.usageLabels,pkg,{value:label,writable:true,enumerable:true,configurable:true});
            changed=true;
        }
    }
    for(const day of payload.days) {
        if(!validUsageDay(day) || day.partialStart && s.usageDays[day.date] && day.date!==today() || JSON.stringify(s.usageDays[day.date])===JSON.stringify(day)) continue;
        s.usageDays[day.date]=day;
        changed=true;
    }
    return changed;
}
function appLabel(pkg,s){
 const known={
 'com.instagram.android':'Instagram',
 'com.google.android.youtube':'YouTube',
 'org.example.video':'Sample Video',
 'com.twitter.android':'X / Twitter',
 'com.zhiliaoapp.musically':'TikTok',
 'com.snapchat.android':'Snapchat',
 'com.whatsapp':'WhatsApp',
 'com.android.chrome':'Chrome',
 'com.sec.android.app.sbrowser':'Samsung Internet',
 'org.mozilla.firefox':'Firefox',
 'com.google.android.apps.maps':'Google Maps',
 'com.spotify.music':'Spotify',
 'com.facebook.katana':'Facebook',
 'com.reddit.frontpage':'Reddit',
 'com.discord':'Discord'
 };
 return (s&&own(s.usageLabels,pkg)&&s.usageLabels[pkg])||(own(known,pkg)&&known[pkg])||I18n.t('msg_unnamed_app');
}
return {savingsPercent,get categories(){return I18n.labels(categories)},savingsNet,validMovement,euros,KEY,COLORS,defaults,get habitDefs(){return habitDefs.map(h=>({...h,title:I18n.label(h.title),unit:I18n.label(h.unit)}))},fresh,upgrade,clone,esc,today,isoAt,validDay,plusDays,weekFor,shiftMonth,monthName,
    fmt,dateLabel,clamp,sorted,latest,daily,manualDaily,habitDays,strengthGym,weekly,screenDays,mean,weightAvg,trend,amount,doneSteps,progress,reached,status,fmtH,monthHabits,monthStats,upsert,mergeNative,appLabel,screenRows,completeScreenDay,appTotals,filteredHours,isExcluded,exclusionOptions,exclusionID};
})();
