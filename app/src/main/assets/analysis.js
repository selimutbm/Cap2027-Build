// Calendar-day arithmetic is independent of DST. Every report is read-only.
const GoalAnalysis=(()=>{
'use strict';
const M=CapModel,D=CapCharts.dayNumber,plus=M.plusDays,week=M.weekFor;
const mean=a=>a.length?a.reduce((sum,n)=>sum+n,0)/a.length:null;
const sorted=a=>a.slice().sort((x,y)=>x-y);
const median=a=>{const v=sorted(a),i=Math.floor(v.length/2);return v.length?(v[i]+v[(v.length-1)>>1])/2:null;};
const unknown=I18n.base('msg_not_enough_data'),onTime=I18n.base('msg_on_track'),done=I18n.base('msg_goal_reached');
const gap=(a,b)=>D(a)-D(b);
const cache=new WeakMap();
function schedule(g){
    const annual=['books','trips'].includes(g.id);
    return {start:g.startDate??(annual?'2027-01-01':''),end:g.deadline??(annual||g.id==='projectc'?'2027-12-31':'')};
}
function paceStatus(eta,end,tolerance){
    if(eta==null||!end)return unknown;
    const days=gap(eta,end);
    if(days < -tolerance)return I18n.base('msg_ahead');
    if(days<=tolerance)return onTime;
    return days<=2*tolerance?I18n.base('msg_slightly_behind'):I18n.base('msg_behind');
}
function windowFit(rows,today){
    const points=CapCharts.weightSeries(rows.filter(r=>r.date>=plus(today,-35)&&r.date<=today)).filter(p=>p.date>=plus(today,-29));
    if(points.length<5||points.at(-1).day-points[0].day<14||D(today)-points.at(-1).day>7)return null;
    const slopes=[];
    for(let i=1;i<points.length;i++)for(let j=0;j<i;j++){
        const days=points[i].day-points[j].day;
        if(days>=7)slopes.push((points[i].avg-points[j].avg)/days);
    }
    if(!slopes.length)return null;
    const values=sorted(slopes),slope=median(values);
    const level=median(points.map(p=>p.avg+slope*(D(today)-p.day)));
    return {slope,level,reliable:values[Math.floor((values.length-1)*.2)]*values[Math.ceil((values.length-1)*.8)]>0 && Math.abs(slope)>1e-6};
}
function weight(s,g,today){
    const dates=schedule(g),rows=M.sorted(s.weight.filter(r=>r.date<=today&&(!dates.start||r.date>=dates.start)));
    const first=rows[0],last=rows.at(-1);
    const start=dates.start||first?.date,end=dates.end,base=Number(g.start??first?.value),target=Number(g.target);
    const fit=windowFit(rows,today),prior=windowFit(rows,plus(today,-7)),level=fit?.level??(last?Number(last.value):null);
    const remaining=end?gap(end,today):null,span=end&&start?gap(end,start):0;
    const expected=span>0?base+(target-base)*M.clamp(gap(today,start)/span,0,1):null;
    const days=fit?.reliable?(target-level)/fit.slope:null;
    const eta=days!=null&&days>0&&days<=730?plus(today,Math.ceil(days)):null;
    const reached=last&&(target>=base?last.value>=target:last.value<=target);
    let status=paceStatus(eta,end,7);
    if(reached)status=done;
    else if(remaining!=null&&remaining<0&&last)status=I18n.base('msg_behind');
    else if(fit?.reliable&&expected!=null&&Math.sign(target-base)*(level-expected)<0&&Math.sign(target-base)*fit.slope<0)status=I18n.base('msg_behind');
    return {kind:'weight',status,start,end,base,target,rows,last:last?.value,avg7:M.mean(rows.filter(r=>r.date>=plus(today,-6))),
        fit,weekRate:fit?7*fit.slope:null,rateChange:fit&&prior?7*(fit.slope-prior.slope):null,
        required:remaining>0&&level!=null?7*(target-level)/remaining:null,eta:reached?null:eta,expected,
        deviation:expected!=null&&level!=null?level-expected:null,remaining,today};
}
function count(s,g,today){
    const {start,end}=schedule(g),n=M.amount(s,g),target=Number(g.target),left=Math.max(0,target-n);
    const log=(['books','trips'].includes(g.id)?s[g.id].map(r=>r?.date):(g.countDates||[])).filter(d=>M.validDay(d)&&d<=today).sort();
    const ticks=log.filter(d=>!start||d>=start),elapsed=start?gap(today,start):null,remaining=end?gap(end,today):null;
    const span=start&&end?gap(end,start):null,expected=span>0?target*M.clamp(elapsed/span,0,1):null;
    const rate=elapsed>0&&ticks.length===n?n/elapsed:null;
    const eta=rate>0&&left&&ticks.length>=3&&gap(ticks.at(-1),ticks[0])>=7&&left/rate<=730?plus(today,Math.ceil(left/rate)):null;
    const deficit=expected==null?null:expected-n;
    let status=unknown;
    if(n>=target)status=done;
    else if(start&&today<start)status=unknown;
    else if(remaining!=null&&remaining<0)status=I18n.base('msg_behind');
    else if(elapsed>=0&&expected!=null)status=deficit<=-1?I18n.base('msg_ahead'):deficit<1?onTime:deficit<2?I18n.base('msg_slightly_behind'):I18n.base('msg_behind');
    const recent=ticks.filter(d=>gap(today,d)<30).length,prior=ticks.filter(d=>gap(today,d)>=30&&gap(today,d)<60).length;
    return {kind:'count',status,n,target,left,remaining,expected,delta:deficit==null?null:-deficit,rate,required:remaining>0&&left?remaining/left:null,eta,start,end,
        change:elapsed>=59&&ticks.length===n?recent-prior:null,today};
}
function milestones(s,g,today){
    const {start,end}=schedule(g),all=g.milestones,checked=m=>!!s.checks[g.id]?.[m.id];
    const dated=all.filter(m=>M.validDay(m.due)).sort((a,b)=>a.due.localeCompare(b.due));
    const pending=dated.filter(m=>!checked(m)),late=pending.filter(m=>m.due<today),soon=pending.filter(m=>m.due>=today&&gap(m.due,today)<=30);
    const n=all.filter(checked).length,required=dated.filter(m=>m.due<=today).length,early=dated.some(m=>checked(m)&&m.due>today);
    let status=unknown;
    if(all.length&&n===all.length)status=done;
    else if(start&&today<start)status=unknown;
    else if(end&&end<today)status=I18n.base('msg_behind');
    else if(late.length)status=late.length>1||gap(today,late[0].due)>7?I18n.base('msg_behind'):I18n.base('msg_slightly_behind');
    else if(dated.length)status=early?I18n.base('msg_ahead'):onTime;
    const logged=all.map(m=>checked(m)&&s.milestoneDone[g.id]?.[m.id]).filter(d=>M.validDay(d)&&d<=today&&gap(today,d)<30);
    return {kind:'steps',status,n,total:all.length,required,dated:dated.length,datedDone:dated.filter(checked).length,late,soon,next:pending[0]||all.find(m=>!checked(m)),
        recent:logged.length,remaining:end?gap(end,today):null,start,end,today};
}
function screen(s,g,today){
    const target=Number(g.target),rows=M.screenRows(s).filter(r=>r.date<today&&r.date>=plus(today,-60)&&r.value>=0&&r.value<=25&&
        (r.source!=='android'||s.usageDays[r.date]?.partialStart===false&&s.usageDays[r.date]?.partialEnd===false));
    function period(size,offset=0){
        const subset=rows.filter(r=>{const age=gap(today,r.date)-offset;return age>0&&age<=size;});
        const n=subset.length,ok=subset.filter(r=>r.value<target).length,over=subset.filter(r=>r.value>target);
        return {n,avg:M.mean(subset),ok,pct:n?100*ok/n:null,excess:over.length?mean(over.map(r=>r.value-target)):n?0:null};
    }
    const seven=period(7),prev=period(7,7),month=period(30),lastMonth=period(30,30);
    const change=seven.n===7&&prev.n===7?seven.avg-prev.avg:null;
    const change30=month.n===30&&lastMonth.n===30?month.avg-lastMonth.avg:null;
    const weekdays=Array.from({length:7},()=>[]),apps=new Map();
    for(const r of rows.filter(r=>gap(today,r.date)<=30)){
        weekdays[new Date(r.date+'T12:00:00').getDay()].push(Number(r.value));
        if(r.value<=target||r.source!=='android')continue;
        // Allocate simultaneous foreground time once. This is usage on over-budget days, not causality.
        for(const bucket of s.usageDays[r.date].buckets){
            const included=bucket.packages.filter(p=>!M.isExcluded(s,p));
            for(const pkg of included)apps.set(pkg,(apps.get(pkg)||0)+bucket.millis/included.length);
        }
    }
    const peaks=weekdays.map((v,i)=>({i,avg:mean(v),n:v.length})).filter(w=>w.n>=2).sort((a,b)=>b.avg-a.avg);
    const peak=peaks.length>=2?peaks[0]:null;
    const ranked=[...apps].sort((a,b)=>b[1]-a[1]).slice(0,3);
    return {kind:'screen',status:seven.n<7?unknown:seven.avg<target?done:seven.avg-target<=.25?I18n.base('msg_slightly_behind'):I18n.base('msg_behind'),
        seven,month,change,change30,peak,ranked,target,today};
}
function habit(s,id,today){
    const current=week(today),def=M.habitDefs.find(h=>h.id===id);
    const days=id==='gym'?M.habitDays(s):s.habitDaily;
    const dates=[...Object.entries(days),...Object.entries(s.habits)].filter(([d,v])=>M.validDay(d)&&d<=today&&Object.hasOwn(v,id)).map(([d])=>d).sort();
    const start=dates[0],first=start&&(week(start)===start?start:plus(week(start),7));
    const changes=(s.habitTargetHistory?.[id]||[]).slice().sort((a,b)=>a.week.localeCompare(b.week));
    const currentTarget=s.habitTargets[id]||def.target;
    const counts=new Map();
    for(const table of [days,s.habits])for(const [day,vals] of Object.entries(table)){
        if(day>today||!vals[id])continue;
        const key=week(day);counts.set(key,(counts.get(key)||0)+Number(vals[id]));
    }
    let streak=0,best=0;const recent=[];let ci=0,target=changes[0]?.previous||currentTarget;
    if(first)for(let d=first;d<current;d=plus(d,7)){
        while(ci<changes.length&&changes[ci].week<=d)target=changes[ci++].target;
        const n=counts.get(d)||0,ok=n>=target;streak=ok?streak+1:0;best=Math.max(best,streak);
        recent.push({n,ok});
    }
    function stats(a){return {n:a.length,rate:a.length?100*a.filter(x=>x.ok).length/a.length:null,avg:mean(a.map(x=>x.n))};}
    const four=stats(recent.slice(-4)),twelve=stats(recent.slice(-12)),prev=stats(recent.slice(-8,-4));
    return {kind:'habit',four,twelve,streak,best,current:counts.get(current)||0,target:currentTarget,
        change:four.n===4&&prev.n===4?four.rate-prev.rate:null};
}
function savings(s,g,today){
    const {start,end}=schedule(g),target=g.target;
    const rows=M.sorted(s.savings.filter(r=>r.date<=today));
    const total=M.savingsNet(s,today),remaining=Math.max(0,target-total);
    const monthStart=today.slice(0,7)+'-01';
    const monthIndex=Number(today.slice(5,7))-1;
    // Equal calendar-month budgets, interpolated by the actual length of this month.
    const elapsed=today<start?0:today>end?12:monthIndex+gap(today,monthStart)/gap(M.shiftMonth(today.slice(0,7),1)+'-01',monthStart);
    const expected=target*elapsed/12,deviation=total-expected;
    const required=remaining===0?0:elapsed<12?remaining/(12-elapsed):null;
    const average=elapsed>0?total/elapsed:null;
    const monthly=Array(12).fill(0);
    for(const row of rows)monthly[Number(row.date.slice(5,7))-1]+=row.cents/100;
    const completed=monthly.slice(0,Math.floor(elapsed)),recent=completed.slice(-3);
    const pace=mean(recent);
    let eta=null;
    // Require three consistent, positive closed months. A single windfall is not a trend.
    if(today<end&&remaining>0&&recent.length===3&&pace>0&&recent.every(n=>n>=pace*.5&&n<=pace*1.5)){
        const finish=elapsed+remaining/pace;
        if(finish<=12){
            const month=M.shiftMonth('2027-01',Math.floor(finish))+'-01';
            const days=gap(M.shiftMonth(month.slice(0,7),1)+'-01',month);
            eta=plus(month,Math.ceil((finish%1)*days));
            if(eta>end)eta=end;
        }
    }
    const margin=target/24;
    const status=remaining===0?done:today<start?null:today>end?I18n.base('msg_behind'):
        deviation>margin?I18n.base('msg_ahead'):deviation>=-margin?onTime:deviation>=-2*margin?I18n.base('msg_slightly_behind'):I18n.base('msg_behind');
    return {kind:'savings',start,end,today,rows,target,total,remaining,average,required,expected,deviation,eta,status};
}
const engines={weight,screen,steps:milestones,count,savings};
const latestReport=new Map();
function inputs(s,g,id,isHabit){
    if(isHabit)return [id==='gym'?M.habitDays(s):s.habitDaily,s.habits,s.habitTargets[id],s.habitTargetHistory?.[id]];
    if(g.kind==='savings')return [g,s.savings];
    if(g.kind==='weight')return [g,s.weight];
    if(g.kind==='screen')return [g,s.screen,s.usageDays,s.screenOverrides,s.screenExclusions,s.usageLabels];
    if(g.kind==='steps')return [g,s.checks[id],s.milestoneDone[id]];
    return [g,s.counts[id],id==='books'?s.books:id==='trips'?s.trips:null];
}
function get(s,id,today=M.today(),isHabit=false){
    let reports=cache.get(s);if(!reports){reports=new Map();cache.set(s,reports);}
    const key=JSON.stringify([id,today,isHabit]);
    if(!reports.has(key)){
        const g=s.goals.find(g=>g.id===id);
        if(!g&&!isHabit)return null;
        const slot=JSON.stringify([isHabit,id]),signature=JSON.stringify([today,...inputs(s,g,id,isHabit)]);
        let previous=latestReport.get(slot);
        if(!previous||previous.signature!==signature){
            previous={signature,result:isHabit?habit(s,id,today):engines[g.kind](s,g,today)};
            if(latestReport.size>=64)latestReport.delete(latestReport.keys().next().value);
            latestReport.set(slot,previous);
        }
        reports.set(key,previous.result);
    }
    return reports.get(key);
}
return {get,schedule};
})();
