/* Local evidence only. Never used to grant or deny access. */
const Smart=(()=>{
'use strict';
const M=CapModel,V=CapViews,T=(en,fr)=>I18n.en?en:fr,E=M.esc,hr=3600000,min=60000;
const time=ms=>ms==null?'—':ms>0&&ms<min?Math.ceil(ms/1000)+' s':M.fmtH(ms/hr);
const sum=list=>list.reduce((a,b)=>a+b,0),avg=list=>list.length?sum(list)/list.length:null;
const label=(s,p)=>M.appLabel(p,s)===I18n.t('msg_unnamed_app')?p:M.appLabel(p,s);
const title=(s,r)=>r.global?T('Global daily limit','Plafond quotidien'):r.name||r.apps.slice(0,2).map(p=>label(s,p)).join(' + ')+(r.apps.length>2?'…':'');
const ratio=v=>v[1]+v[2]?Math.round(100*v[2]/(v[1]+v[2]))+' %':'—';
const pct=(x,y)=>Math.round(100*(x-y)/y);
const signed=x=>(x>0?'+':'')+x+' %';
const days=(start,n)=>Array.from({length:n},(_,i)=>M.plusDays(start,i));
function windowFor(u){
 const month=u.page==='month',start=month?u.report+'-01':u.screenWeek;
 const n=month?new Date(+u.report.slice(0,4),+u.report.slice(5),0).getDate():7;
 return {start,n,key:start+'/'+n,dates:days(start,n).filter(d=>d<=M.today())};
}
function union(row,pkgs){
 if(!row)return null;
 return sum(row.buckets.map(b=>b.packages.some(p=>pkgs.has(p))?b.millis:0));
}
function totals(report,dates,key=''){
 if(!report||report.truncated)return null;
 const set=new Set(dates),v=[0,0,0,0,0];
 for(const [d,k,,a] of report.attempts)if(k===key&&set.has(d))a.forEach((x,i)=>v[i]+=x);
 return v[0]?v:null;
}
function context(s,u){
 const w=windowFor(u),r=u.smartKey===w.key?u.smart:null;
 const by=new Map(M.screenRows(s).map(x=>[x.date,x]));
 const selected=u.page==='screen'&&u.weekDay&&w.dates.includes(u.weekDay)?[u.weekDay]:null;
 const full=w.dates.filter(d=>M.completeScreenDay(s,by.get(d)));
 const good=d=>!!r?.profiles[d]?.clean&&M.completeScreenDay(s,by.get(d))&&by.get(d)?.source==='android';
 const dates=selected||full,period=selected||w.dates;
 const ranked=M.appTotals(s,w.start,w.dates.at(-1)||w.start,new Set(dates));
 return {s,u,w,r,by,full,dates,period,ranked,good,target:(V.goal(s,'screen')?.target||4)*hr};
}
function profile(c,p,dates){
 const hours=Array(24).fill(0);
 let starts=0,longest=0,count=0;
 for(const d of dates){
    const row=c.r?.profiles[d];
    if(!row)continue;
    count++;
    const v=row.apps[p];
    if(!Array.isArray(v))continue;
    starts+=v[0];longest=Math.max(longest,v[1]);
    v[2].forEach((ms,i)=>hours[i]+=ms);
 }
 return {starts,longest,hours,count,total:sum(hours)};
}
function comparisons(c,r){
 const found=[];
 for(const [day,id,kind] of c.r.edits){
    if(id!==r.id||!kind||!c.w.dates.some(d=>d>day&&d<=M.plusDays(day,14)))continue;
    const before=days(M.plusDays(day,-7),7),after=days(M.plusDays(day,1),7);
    if(!before.concat(after).every(c.good))continue;
    if(c.r.edits.filter(([d])=>d>=before[0]&&d<=after[6]).length!==1)continue;
    if(c.r.edits.some(([d])=>d>after[6]))continue;
    const apps=new Set(r.apps.filter(p=>!M.isExcluded(c.s,p)));
    if(!apps.size)continue;
    const metric=dates=>kind==='wait'||kind==='opens'?sum([...apps].map(p=>profile(c,p,dates).starts)):
        sum(dates.map(d=>union(c.s.usageDays[d],apps)));
    const a=metric(before),b=metric(after);
    if(a<(kind==='wait'||kind==='opens'?14:hr)||Math.abs(b-a)<a*.2)continue;
    const names={wait:T('Wait','Attente'),opens:T('Openings','Ouvertures'),schedule:T('Schedule','Horaires'),access:T('Session','Session'),minutes:T('Daily quota','Quota')};
    const fmt=n=>kind==='wait'||kind==='opens'?String(n):time(n);
    found.push({kind,text:names[kind]+' · '+signed(pct(b,a))+' · '+fmt(a)+' → '+fmt(b),
        why:before[0]+' – '+before[6]+' / '+after[0]+' – '+after[6]+' · '+T('7 matched weekdays. Association only.','7 jours comparables. Association uniquement.')});
 }
 return found;
}
function insights(c,focus='',group=null){
 if(!c.r)return [];
 const {s,w,r,good}=c,items=[],dates=w.dates.filter(good),paired=dates.filter(d=>good(M.plusDays(d,-7)));
 const add=(score,key,head,detail,why,route='')=>items.push({score,key,head,detail,why,route});
 const pkgs=group?group.apps:focus?[focus]:c.ranked.slice(0,12).map(x=>x.pkg);
 const shifts=[];
 for(const p of pkgs.slice(0,32)){
    if(M.isExcluded(s,p))continue;
    const a=profile(c,p,dates),name=label(s,p);
    const rules=r.rules.filter(x=>x.apps.includes(p)&&x.on&&!x.onlySchedule);
    const route=group?'edit:'+group.id:rules.some(x=>!x.global)?'edit:'+rules.find(x=>!x.global).id:'new:'+p;
    const coverage=dates.length+T(' complete days',' jours complets')+' · '+w.start+' – '+w.dates.at(-1);
    if(paired.length>=3){
        const prev=profile(c,p,paired.map(d=>M.plusDays(d,-7))).total,cur=profile(c,p,paired).total;
        if(prev>=30*min&&Math.abs(cur-prev)>=Math.max(30*min,prev*.25)){
            shifts.push([p,cur-prev]);
            add(55,'trend'+p,name+' · '+signed(pct(cur,prev)),time(prev)+' → '+time(cur),
                paired.length+T(' days matched at 7 days apart. Minimum 25% and 30 min.',' jours comparés à J−7. Minimum 25 % et 30 min.'));
        }
    }
    if(dates.length<3||a.total<15*min)continue;
    const daily=dates.map(d=>profile(c,p,[d])),late=sum(a.hours.slice(0,5))+a.hours[23],night=v=>v.hours[23]+sum(v.hours.slice(0,5));
    const significant=(fn,n=3)=>daily.filter(fn).length>=n;
    if(a.starts>=24&&a.total/a.starts<=90*1000&&significant(v=>v.starts>=4))
        add(91,'short'+p,name+' · '+a.starts+T(' visits',' visites'),time(a.total/a.starts)+T(' on average. ',' en moyenne. ')+
            (rules.some(x=>x.wait)?T('Review the wait','Revoir le délai'):T('Try a 10 s wait','Essayer 10 s d’attente')),coverage+T(' · ≥24 visits, mean ≤90 s',' · ≥24 visites, moyenne ≤90 s'),route);
    if(significant(v=>v.longest>=30*min)&&!rules.some(x=>x.access&&x.access<=1800))
        add(84,'long'+p,name+' · '+time(a.longest),T('Long sessions. Try a 25 min cap.','Sessions longues. Essayer une limite de 25 min.'),coverage+T(' · ≥30 min on 3 days',' · ≥30 min sur 3 jours'),route);
    if(late>=30*min&&late>=a.total*.35&&significant(v=>night(v)>=5*min)&&!r.rules.some(x=>x.on&&x.apps.includes(p)&&x.scheduled))
        add(88,'late'+p,name+' · '+Math.round(100*late/a.total)+' % '+T('at night','la nuit'),T('Consider a night schedule','Envisager un blocage de nuit'),coverage+' · 23:00–05:00 · ≥35 % · ≥30 min',route);
    if(significant(v=>v.total>=hr)&&!rules.some(x=>x.minutes))
        add(72,'daily'+p,name+' · '+daily.filter(v=>v.total>=hr).length+T(' days ≥1h',' jours ≥1 h'),T('Try a daily limit','Essayer un quota quotidien'),coverage,route);
    const work=[],weekend=[];
    daily.forEach((v,i)=>([0,6].includes(new Date(dates[i]+'T12:00').getDay())?weekend:work).push(v.total));
    if(work.length>=3&&weekend.length>=2&&Math.abs(avg(work)-avg(weekend))>=30*min)
        add(50,'weekend'+p,name+' · '+T('weekend','week-end'),time(avg(work))+' → '+time(avg(weekend)),coverage+T(' · Weekday vs weekend means',' · Moyennes semaine et week-end'));
    const peak=Math.max(...a.hours),hour=a.hours.indexOf(peak);
    if(peak>=30*min&&peak>=.35*a.total&&significant(v=>v.hours[hour]>0))
        add(52,'peak'+p,name+' · '+hour+'–'+(hour+1)+' h',time(peak)+' · '+Math.round(100*peak/a.total)+' %',coverage+T(' · Same hour on ≥3 days',' · Même heure sur ≥3 jours'));
 }
 if(!focus&&!group){
    const up=shifts.find(x=>x[1]>0),down=shifts.find(x=>x[1]<0);
    if(up&&down)add(83,'shift'+down[0]+up[0],T('Possible shift','Report possible'),label(s,down[0])+' −'+time(-down[1])+' · '+label(s,up[0])+' +'+time(up[1]),paired.length+T(' matched days. No proven link.',' jours comparés. Lien non démontré.'));
    const over=dates.filter(d=>c.by.get(d).value*hr>c.target).length;
    if(over>=3&&over>=dates.length*.6)add(58,'goal',T('Above goal','Objectif dépassé'),over+' / '+dates.length+T(' days',' jours'),T('At least 3 days and 60% of measured days.','Au moins 3 jours et 60 % des jours mesurés.'));
 }
 const key=group?.id||(focus?'@'+focus:''),v=totals(r,dates,key);
 if(v&&v[1]+v[2]>=10&&v[2]/(v[1]+v[2])>=.4)
    add(69,'abandon'+key,ratio(v)+T(' left voluntarily',' d’abandons'),v[2]+' / '+(v[1]+v[2]),T('Voluntary exits ÷ (exits + grants).','Abandons volontaires ÷ (abandons + accès).'));
 for(const rule of group?[group]:r.rules.filter(x=>!focus||x.apps.includes(focus)).slice(0,32)){
    const name=title(s,rule);
    for(const obs of comparisons(c,rule))add(97,'change'+rule.id,name,obs.text,obs.why,'edit:'+rule.id);
    // Daily exhaustion is not attributed to a specific rule on overlapping attempts.
 }
 const hit=dates.filter(d=>totals(r,[d],key)?.[4]);
 if(hit.length>=3)add(76,'quota'+key,T('Daily limits reached','Quotas atteints'),hit.length+T(' days',' jours'),T('At least one time refusal on each of these days.','Au moins un refus de durée sur chacun de ces jours.'),group?'edit:'+group.id:'apps:');
 const seen=new Set();
 return items.sort((a,b)=>b.score-a.score).filter(x=>{
    if(seen.has(x.head.split(' · ')[0])||hidden(x.key))return false;
    seen.add(x.head.split(' · ')[0]);return true;
 }).slice(0,2);
}
const muted=new Set();
function hidden(key){try{return muted.has(key)||+localStorage.getItem('smart.hide.'+key)>Date.now();}catch{return muted.has(key);}}
function hide(key){muted.add(key);try{localStorage.setItem('smart.hide.'+key,String(Date.now()+14*86400000));}catch{}}
const stateText=b=>b?T('On','Actif'):T('Off','Inactif');
const tap=(act,id,body,cls='')=>'<button class="sm-tap '+cls+'" '+V.attr(act,id)+'>'+body+'</button>';
const native=(route,text)=>V.link(text,'sm-native',route);
const info=(name,value)=>'<div class="between sm-line"><span>'+E(name)+'</span><b>'+E(value)+'</b></div>';
const panel=html=>'<section class="sm-panel">'+html+'</section>';
const small=text=>'<div class="small">'+E(text)+'</div>';
function cards(c,p,g){
 const list=insights(c,p,g);
 return list.map(x=>'<article class="sm-hint"><div class="between"><b>'+E(x.head)+'</b>'+V.round('info',I18n.t('msg_data_sources'),'sm-info',x.why,true)+tap('sm-hide',x.key,'×','sm-x')+'</div>'+small(x.detail)+(x.route?native(x.route,T('Review','Examiner')):'')+'</article>').join('');
}
function attempts(c,key='',expanded=false){
 const a=totals(c.r,c.period,key);
 if(!a)return c.r?.truncated?small(T('Log too large','Journal trop volumineux')):'';
 const count=(n,en,fr)=>n+' '+T(en,fr)+(n===1?'':'s');
 const headline=E(count(a[0],'attempt','tentative')+' · '+a[1]+T(' granted',' accès')+' · '+count(a[2],'exit','abandon'));
 if(!expanded)return tap('sm-log',key,'<span class="flex1">'+headline+'</span>'+V.icon('right'),'sm-summary');
 return headline+info(T('Voluntary exits','Taux d’abandon'),ratio(a))+small(T('Exits ÷ (exits + grants). Interruptions and blocks excluded.','Abandons ÷ (abandons + accès). Interruptions et refus exclus.'))+
    info(T('Blocked','Refus'),a[3])+c.period.map(d=>{const x=totals(c.r,[d],key);return x?info(M.dateLabel(d),x[0]+' / '+x[1]+' / '+x[2]):'';}) .join('');
}
function budget(r){
 if(!r.minutes||r.onlySchedule)return '';
 return '<div class="sm-budget">'+info(T('Remaining today','Reste aujourd’hui'),time(Math.max(0,r.minutes*min-r.used))+' / '+time(r.minutes*min))+V.rail(100*r.used/(r.minutes*min))+'</div>';
}
const tabName=id=>({overview:T('Overview','Aperçu'),limits:T('App Limits','Limites'),web:T('Web Protection','Protection web')})[id];
function nav(u){
 return '<div class="sm-tabs title-row">'+V.round('back',tabName('overview'),'sm-tab','overview',true)+'<h1>'+tabName(u.smTab)+'</h1></div>';
}
function groupTime(c,r){
 const pkgs=new Set(r.apps.filter(p=>!M.isExcluded(c.s,p)));
 const values=c.dates.map(d=>union(c.s.usageDays[d],pkgs)).filter(x=>x!=null);
 return pkgs.size&&values.length?sum(values):null;
}
function row(c,r){
 const total=groupTime(c,r);
 return tap('sm-group',r.id,'<span class="flex1"><b>'+E(title(c.s,r))+'</b>'+small(stateText(r.on)+(total!=null?' · '+time(total):''))+budget(r)+'</span>'+V.icon('right'));
}
function overview(c,month=false){
 const r=c.r,today=c.by.get(M.today()),goal=c.target;
 const global=r?.rules.find(x=>x.global&&x.on);
 const groups=(r?.rules||[]).filter(x=>!x.global&&x.apps.length>1).map(x=>[x,groupTime(c,x)]).filter(x=>x[1]>0).sort((a,b)=>b[1]-a[1]);
 const goalProgress=today&&!month&&c.w.dates.includes(M.today())&&today.value!=null?'<div class="day-target">'+info(T('Today','Aujourd’hui'),time(today.value*hr)+' / '+time(goal))+V.rail(today.value*hr/goal*100)+'</div>':'';
 const status=month?'':'<div class="sm-status">'+['limits','web'].map((k,i)=>{
    const on=i?r?.web:r?.running;
    const hint=!r?'…':(i?r.webPending&&!on:r.enabled&&!on)?T('Check access','Vérifier'):stateText(on);
    return tap('sm-tab',k,'<i class="'+(on?'on':'')+'"></i><span>'+tabName(k)+'<small>'+E(hint)+'</small></span>'+V.icon('right'));
 }).join('')+'</div>';
 const left=!month&&global&&r.running?tap('sm-group',global.id,'<span class="flex1">'+E(title(c.s,global))+budget(global)+'</span>'):'';
 const stats=month?info(T('Within goal','Objectif tenu'),c.full.filter(d=>c.by.get(d).value*hr<=goal).length+' / '+c.full.length)+
    c.ranked.filter(x=>!M.isExcluded(c.s,x.pkg)&&x.hours*3600>=60).slice(0,3).map(x=>appRow(c,x.pkg,x.hours*hr)).join(''):'';
 const more=left+stats+attempts(c)+
    (groups.length?small(T('Top groups','Groupes principaux'))+groups.slice(0,3).map(([g])=>row(c,g)).join(''):'');
 return (month?V.sectionHead(I18n.t('msg_screen_time')):'')+goalProgress+status+(more?panel(more):'')+cards(c);
}
function content(s,u){
 const c=context(s,u),r=c.r;
 if(u.page==='month'||!u.smTab||u.smTab==='overview')return overview(c,u.page==='month');
 if(!r)return panel(small(u.smartError?T('Data unavailable','Données indisponibles'):'…')+native(u.smTab==='web'?'web:':'apps:',T('Settings','Réglages')));
 const opts=native('settings:',T('Access & diagnostics','Accès et diagnostic'));
 const open=(dest,label,value,caption='')=>tap('sm-native',dest,'<span class="flex1"><b>'+E(label)+'</b>'+ (caption?small(caption):'')+'</span><span class="sm-value">'+E(value)+'</span>'+V.icon('right'));
 if(u.smTab==='web'){
    const cats={ADULT:T('Adult content','Contenu adulte'),BET:T('Gambling','Jeux d’argent'),RISK:T('Malware & phishing','Malwares et hameçonnage'),SOCIAL:T('Social media','Réseaux sociaux'),ADS:T('Ads & trackers','Publicités et traqueurs'),CUSTOM:T('Custom domains','Domaines personnels')};
    const enabled=Object.entries(cats).filter(([k])=>r.cats.includes(k)).map(([,v])=>v).join(' · ');
    return panel(open('web:',T('VPN & filters','VPN et filtres'),r.web?stateText(true):r.webPending?T('Check VPN','Vérifier'):stateText(false),enabled||T('No filters','Aucun filtre'))+
        open('domains:',T('Domains & updates','Domaines et mises à jour'),'',T('Custom','Personnels')+' · '+(r.custom??'—')+'   /   Exceptions · '+(r.exceptions??'—')))+opts;
 }
 const g=r.rules.find(x=>x.global);
 const rows=r.rules.filter(x=>!x.global).map(x=>row(c,x)).join('');
 return panel(open('apps:',T('App protection','Protection'),r.running?stateText(true):r.enabled?T('Check access','Vérifier les accès'):stateText(false))+
    (g?row(c,g):open('global:',T('Global daily limit','Plafond quotidien'),stateText(false))))+
    V.sectionHead(T('Rules','Règles'),rows?V.round('plus',T('Add rule','Ajouter une règle'),'sm-native','new:'):'')+
    (rows?panel(rows):native('new:',T('Create your first rule','Créer une première règle')))+
    panel(open('strict:','Strict Mode',stateText(r.strict),T('PIN & advanced protection','PIN et protection avancée')))+opts;
}
function appRow(c,p,ms){
 return tap('sm-app',p,V.usageIcon(p)+'<span class="flex1">'+E(label(c.s,p))+'</span><b>'+time(ms)+'</b>',M.isExcluded(c.s,p)?'usage-excluded':'');
}
function ruleInfo(c,r){
 const kind=r.global?tabName('limits')+' · '+T('Global','Global'):r.apps.length>1?T('Shared','Partagé'):T('Individual','Individuel');
 const flags=[kind,!r.on?stateText(false):r.blocked&&c.r.running?T('Blocked now','Blocage horaire'):!r.active||!c.r.running?T('Inactive now','En pause'):stateText(true)];
 if(!r.onlySchedule){
    if(r.wait)flags.push(r.wait+' s '+T('wait','d’attente'));
    if(r.access)flags.push(time(r.access*1000)+' / session');
    if(r.opens)flags.push(r.grants+'/'+r.opens+T(' grants',' accès'));
 }
 if(r.scheduled)flags.push(T('Schedule','Horaires'));
 return panel(small(flags.join(' · '))+budget(r)+native('edit:'+r.id,T('Edit','Modifier')));
}
function detail(s,u,sh){
 const c=context(s,u),r=c.r,group=sh.type==='sm-group',id=sh.id,g=group?r?.rules.find(x=>x.id===id):null;
 if(group&&!g)return small('—');
 const key=group?id:'@'+id;
 const val=group?groupTime(c,g):c.ranked.find(a=>a.pkg===id)?.hours*hr;
 const mount=group?'':V.usageIcon(id);
 const header='<div class="sm-hero">'+mount+'<strong>'+time(Number.isFinite(val)?val:null)+'</strong></div>'+
    small(c.dates.length?M.dateLabel(c.dates[0])+(c.dates.length===1?'':' – '+M.dateLabel(c.dates.at(-1))):T('No complete day','Aucun jour complet'));
 const series=c.w.dates.map(d=>[d,union(s.usageDays[d],group?new Set(g.apps.filter(x=>!M.isExcluded(s,x))):new Set([id]))]);
 const peak=Math.max(1,...series.map(a=>a[1]||0));
 const history=series.some(([,x])=>x!=null)?V.sectionHead(T('Daily usage','Utilisation par jour'))+series.map(([d,x])=>info(M.dateLabel(d),time(x))+(x?V.rail(x/peak*100):'')) .join(''):'';
 const common=header+attempts(c,key);
 if(group)return common+ruleInfo(c,g)+cards(c,'',g)+V.sectionHead(T('Apps','Applications'))+
    g.apps.map(p=>appRow(c,p,c.ranked.find(x=>x.pkg===p)?.hours*hr||null)).join('')+history;
 const a=profile(c,id,c.dates),peakHour=a.hours.indexOf(Math.max(...a.hours));
 const visits=a.count&&a.starts?panel(info(T('Observed visits','Visites observées'),a.starts)+info(T('Average visit','Visite moyenne'),time(a.total/a.starts))+
    info(T('Peak hour','Heure de pointe'),peakHour+'–'+(peakHour+1)+' h')+small(a.count+' / '+c.dates.length+T(' days · foreground intervals',' jours · périodes au premier plan'))):'';
 const links=r?.rules.filter(x=>x.apps.includes(id))||[];
 const limits=links.map(x=>tap('sm-group',x.id,'<b class="flex1">'+E(title(s,x))+'</b>'+V.icon('right'))+ruleInfo(c,x)).join('');
 const why=Object.hasOwn(r?.effective||{},id)?r.effective[id]:null;
 const reasons={schedule:T('Scheduled block','Blocage horaire'),quota:T('Daily limit','Quota quotidien'),wait:T('Longest wait','Attente maximale'),access:T('Shortest access','Durée minimale'),balance:T('Smallest budget','Budget minimal')};
 const last=c.dates.map(d=>M.plusDays(d,-7)),prev=c.dates.length&&c.dates.concat(last).every(c.good)?profile(c,id,last).total:null;
 const weekly=prev!=null?info(T('Previous week','Semaine précédente'),time(prev)+(prev>0?' · '+signed(pct(a.total,prev)):'')):'';
 return common+weekly+visits+cards(c,id)+V.sectionHead(tabName('limits'))+
    (why?why.map(([kind,rid])=>small(reasons[kind]+' · '+title(s,links.find(l=>l.id===rid)))).join(''):'')+limits+native('new:'+id,T('Add a rule','Créer une règle'))+history;
}
return {attempts,context,windowFor,comparisons,profile,union,totals,ratio,insights,nav,content,detail,hide,title};
})();
