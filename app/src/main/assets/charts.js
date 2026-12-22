const CapCharts = (() => {
'use strict';
const {sorted,plusDays,dateLabel,fmt,clamp}=CapModel;
const dayNumber=s=>Math.round(Date.parse(s+'T00:00:00Z')/86400000);
const iso=n=>new Date(n*86400000).toISOString().slice(0,10);
const f=n=>Number(n.toFixed(2));
function pathFor(cx,cy,r,start,end) {
    const point=d=>[cx+r*Math.cos(d*Math.PI/180),cy+r*Math.sin(d*Math.PI/180)].map(f).join(' ');
    return 'M'+point(start)+' A'+r+' '+r+' 0 '+(end-start>180?1:0)+' 1 '+point(end);
}
function gauge() {
    let ticks='';
    for(let i=0;i<=30;i++){
        const a=(145+i*250/30)*Math.PI/180,inner=i%5?45.5:41.5;
        ticks+='<line x1="'+f(70+49*Math.cos(a))+'" y1="'+f(66+49*Math.sin(a))+'" x2="'+f(70+inner*Math.cos(a))+'" y2="'+f(66+inner*Math.sin(a))+'" stroke="'+(i%5?'var(--line)':'var(--sage)')+'"/>';
    }
    return '<svg class="gauge" aria-hidden="true" viewBox="0 0 140 115"><g fill="none" stroke-width="6" stroke-linecap="round"><path stroke="var(--line)" d="'+pathFor(70,66,56,145,395)+'"/><path data-arc="" pathLength="100" stroke-dasharray="0 100" opacity="0" stroke="var(--accent)" d="'+pathFor(70,66,56,145,395)+'"/></g>'+ticks+'<g class="gauge-hand" style="transform:rotate(145deg)"><path d="M64 66h42" stroke="var(--accent)" stroke-width="2.6" stroke-linecap="round"/></g><circle cx="70" cy="66" r="3.8" fill="var(--accent)"/><circle cx="70" cy="66" r="1.6" fill="var(--dark)"/><g fill="var(--sub)" font-size="9" text-anchor="middle"><text x="25" y="108">0</text><text x="115" y="108">100</text></g></svg>';
}
function weightSeries(rows) {
    const source=sorted(rows);let left=0,sum=0;
    return source.map((p,i)=>{
        const day=dayNumber(p.date),v=Number(p.value);sum+=v;
        while(left<i&&day-dayNumber(source[left].date)>6) sum-=Number(source[left++].value);
        return {date:p.date,day,value:v,avg:sum/(i-left+1),count:i-left+1};
    });
}
function weightWindow(series,mode,now,target,deadline) {
    const td=dayNumber(now),project=mode==='goal';
    const last=series.at(-1)?.day??td, end=project?Math.max(td,last,deadline?dayNumber(deadline):td):td;
    const start=project?Math.min(series[0]?.day??td,td):td-Number(mode)+1;
    const points=series.filter(p=>p.day>=start && p.day<=end);
    if(!points.length)return {points,start,end,project,target};
    let lo=Infinity,hi=-Infinity;
    for(const p of points){lo=Math.min(lo,p.value,p.avg);hi=Math.max(hi,p.value,p.avg);}
    const far=points.length>1&&!project&&(target>hi+Math.max(.85,(hi-lo)*1.6)||target<lo-Math.max(.85,(hi-lo)*1.6));
    const below=far&&target<lo;
    if(!far){lo=Math.min(lo,target);hi=Math.max(hi,target);}
    const span=Math.max(.4,hi-lo),pad=far?Math.max(.1,span*.09):.1;
    const unit=10**Math.floor(Math.log10(span/4));
    const step=([1,2,2.5,5,10].find(v=>v*unit>=span/4)||10)*unit;
    const min=Math.floor((lo-pad)/step)*step,max=Math.ceil((hi+(far?pad:0))/step)*step;
    const y0=far&&!below?30:19,y1=below?146:159;
    const x=d=>38+(d-start)/Math.max(1,end-start)*295;
    const y=v=>y1-(v-min)/(max-min)*(y1-y0);
    return {points,start,end,project,target,deadline,far,below,min,max,step,x,y,y0,y1};
}
function lineCommands(run) {
    let d='M'+f(run[0].x)+' '+f(run[0].y);
    for(let i=1;i<run.length;i++){
        const a=run[i-1],b=run[i],middle=f((a.x+b.x)/2);
        d+=' C'+middle+' '+f(a.y)+' '+middle+' '+f(b.y)+' '+f(b.x)+' '+f(b.y);
    }
    return d;
}
function weightSVG(g,reveal) {
    if(!g.points.length)return '';
    const {points,x,y,y0,y1,min,max,step,far,below,target}=g;
    let grid='',raw='',lines='',run=[];
    for(let v=min,i=0;v<=max+step*.01 && i<10;v+=step,i++){
        const py=f(y(v));grid+='<path class="grid" d="M38 '+py+'H333"/><text x="30" y="'+(py+3)+'" text-anchor="end">'+fmt(v)+'</text>';
    }
    function flush(){
        if(!run.length)return;
        const d=lineCommands(run);
        if(run.length>1) lines+='<path fill="var(--panel)" d="'+d+' L'+f(run.at(-1).x)+' '+y1+' H'+f(run[0].x)+' Z"/><path class="'+(reveal?'draw-line':'')+'" pathLength="1" d="'+d+'" fill="none" stroke="var(--accent)" stroke-width="2.5" stroke-linecap="round"/>';
        else lines+='<circle cx="'+f(run[0].x)+'" cy="'+f(run[0].y)+'" r="2" fill="var(--accent)"/>';
        run=[];
    }
    let previous=null,lastX=-Infinity;
    for(const [i,p] of points.entries()){
        const px=x(p.day);
        if(previous!==null && p.day-previous>1){flush();lastX=-Infinity;}
        const boundary=i===points.length-1||points[i+1]?.day!==p.day+1;
        if(px-lastX>=.8 || boundary){
            run.push({x:px,y:y(p.avg)});lastX=px;
            raw+='<circle cx="'+f(px)+'" cy="'+f(y(p.value))+'" r="'+(points.length>150?1.7:2.5)+'" fill="var(--blue)"/>';
        }
        previous=p.day;
    }
    flush();
    const ty=far?(below?165:11):y(target),label=(far?(below?'↓ ':'↑ '):'')+`${I18n.t('msg_target')} `+fmt(target)+' kg'+(far?` ${I18n.t('msg_off_scale')}`:'');
    const threshold='<path d="M38 '+f(ty)+'H333" fill="none" stroke="var(--coral)" stroke-width="1.4" stroke-dasharray="6 5"/><text class="threshold" style="paint-order:stroke;stroke:var(--bg);stroke-width:5px" x="333" y="'+f(far?ty+3:Math.max(10,ty-5))+'" text-anchor="end">'+label+'</text>';
    let projection='';
    const last=points.at(-1);
    if(g.project&&g.deadline&&dayNumber(g.deadline)>last.day)projection='<path d="M'+f(x(last.day))+' '+f(y(last.value))+' L'+f(x(dayNumber(g.deadline)))+' '+f(y(target))+'" stroke="var(--sage)" stroke-width="1.8" fill="none" stroke-dasharray="2 5"/>';
    const ds=[g.start,Math.floor((g.start+g.end)/2),g.end], anchors=['start','middle','end'];
    const dates=g.start===g.end?'<text x="38" y="180">'+dateLabel(iso(g.start))+'</text>':ds.map((d,i)=>'<text x="'+f(x(d))+'" y="180" text-anchor="'+anchors[i]+'">'+dateLabel(iso(d))+'</text>').join('');
    return `<svg class="plot" id="weight-plot" viewBox="0 0 350 185" role="slider" tabindex="0" aria-label="${I18n.t('msg_explore_weigh_ins_for_this_period')}" aria-valuemin="1" aria-valuemax="`+points.length+'">'+grid+lines+threshold+projection+raw+dates+'<g id="cursor" aria-hidden="true"><path stroke="var(--sub)" stroke-dasharray="2 4" fill="none"/><circle r="4.7" fill="var(--bg)" stroke="var(--blue)" stroke-width="1.6"/></g></svg>';
}
function nearest(points,day){
    let lo=0,hi=points.length-1;while(lo<hi){const m=(lo+hi)>>1;if(points[m].day<day)lo=m+1;else hi=m;}
    return lo>0&&Math.abs(points[lo-1].day-day)<Math.abs(points[lo].day-day)?lo-1:lo;
}
return {dayNumber,gauge,weightSeries,weightWindow,weightSVG,nearest};
})();
