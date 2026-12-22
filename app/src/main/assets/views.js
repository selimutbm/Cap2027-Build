const CapViews = (() => {
'use strict';
const M=CapModel, C=CapCharts, E=M.esc;
const icons={weight:'scale',screen:'phone',projecta:'grad',projectb:'work',projectc:'speech',books:'book',trips:'travel',gym:'dumb',practice:'speech',reading:'book',savings:'wallet'};
const topics=()=>[['weight',I18n.t('msg_weight')],['habits',I18n.t('msg_habits')],['screen',I18n.t('msg_screen')],['month',I18n.t('msg_monthly_review')]];
const icon=name=>`<svg class="icon" aria-hidden="true"><use href="#i-${name}"></use></svg>`;
const attr=(act,id='')=>`data-act="${E(act)}" data-id="${E(id)}"`;
const button=(text,act,id='',style='secondary',ico='')=>`<button type="button" class="btn ${style}" ${attr(act,id)}>${ico?icon(ico):''}${E(text)}</button>`;
const link=(text,act,id='',ico='right')=>`<button type="button" class="link" ${attr(act,id)}>${E(text)} ${ico?icon(ico):''}</button>`;
const round=(ico,label,act,id='',flat=false,disabled=false)=>`<button type="button" class="round${flat?' flat':''}" aria-label="${E(label)}" ${attr(act,id)} ${disabled?'disabled':''}>${icon(ico)}</button>`;
const rail=(percent,color='var(--accent)',key='')=>`<span class="rail" aria-hidden="true"><i ${key?'data-progress-key="'+E(key)+'" data-progress="'+M.clamp(percent,0,100)+'"':''} style="transform:scaleX(${M.clamp(percent,0,100)/100});background:${color}"></i></span>`;
function stepsRail(g,s) {
    const n=g.milestones.length;
    const step=100/n,gap=Math.min(2.2,step*.20);
    const segments=g.milestones.map((m,i)=>`<circle data-step-id="${E(m.id)}" class="${s.checks[g.id]?.[m.id]?'on':''}" cx="16" cy="16" r="12" pathLength="100" stroke-dasharray="${step-gap} ${100-step+gap}" stroke-dashoffset="${-i*step-gap/2}"/>`).join('');
    const complete=n>0&&M.doneSteps(s,g)===n;
    return `<svg class="milestone-ring" viewBox="0 0 32 32" role="img" aria-label="${M.doneSteps(s,g)} ${I18n.t('msg_milestones_out_of')} ${n}"><g transform="rotate(-90 16 16)">${segments}</g>${complete?'<path d="m11 16 3.5 3.5 6.5-7"/>':''}</svg>`;

}
const sections=active=>topics().map(([id,label])=>`<button ${attr('go',id)} ${active===id?'aria-current="page"':''}>${label}</button>`).join('');
const nav=active=>[['home',I18n.t('msg_home'),'home'],['goals',I18n.t('msg_goals'),'goals'],['weight',I18n.t('msg_tracking'),'chart'],['nutrition',I18n.t('msg_nutrition'),'food'],...(window.AndroidBridge?.openStrength?[['lift',I18n.t('msg_workout_muscu'),'dumb']]:[])].map(([id,label,ic])=>`<button ${attr(id==='lift'?'open-strength':'go',id)} ${active===id?'aria-current="page"':''}><span class="nav-mark">${icon(ic)}</span>${label}</button>`).join('');
function segment(items,selected,act,label) {
    return `<div class="segments" role="group" aria-label="${E(label)}">${items.map(([id,t])=>`<button ${attr(act,id)} aria-pressed="${String(id)===String(selected)}">${E(t)}</button>`).join('')}</div>`;
}
const sectionHead=(title,action='')=>`<div class="section-head"><h2>${E(title)}</h2>${action}</div>`;
const empty=(title,copy,action='')=>`<div class="empty"><h2>${E(title)}</h2><p>${E(copy)}</p>${action}</div>`;
const dateLong=d=>new Date(d+'T12:00:00').toLocaleDateString(I18n.locale,{day:'numeric',month:'long'});
const habitCount=(h,n)=>I18n.count(h.id==='gym'?'workouts':'days',n);
const weekday=d=>new Date(d+'T12:00:00').toLocaleDateString(I18n.locale,{weekday:'long',day:'numeric',month:'long'});
const cap=t=>t?t[0].toLocaleUpperCase(I18n.locale)+t.slice(1):'';
const weightText=v=>v==null?'—':Number(v).toLocaleString(I18n.locale,{minimumFractionDigits:1,maximumFractionDigits:1});
const goal=(s,id)=>s.goals.find(g=>g.id===id);
function goalIcon(g) {
    const def=M.defaults.find(x=>x.id===g.id);
    if(g.icon && g.icon!=='🎯' && g.icon!==def?.icon) return `<span class="custom-icon" aria-hidden="true">${E(g.icon)}</span>`;
    return icon(icons[g.id]||({weight:'scale',screen:'phone',count:'calbars',steps:'goals'}[g.kind]));
}
function home(s) {
    const now=M.today(),week=M.weekFor(now),weight=M.latest(s.weight),days=M.screenDays(s);
    const scores=s.goals.map(g=>M.progress(s,g)),pct=scores.length?Math.round(scores.reduce((a,b)=>a+b,0)/scores.length):0,done=s.goals.filter(g=>M.reached(s,g)).length;
    const rows=M.habitDefs.map(h=>`<div class="activity-row ${M.weekly(s,h.id,now)>=(s.habitTargets[h.id]||h.target)?'is-complete':''}">
        <button class="activity-name" ${attr(h.id==='gym'&&window.AndroidBridge?.openStrength?'open-strength':'habit-view',h.id)}>${icon(icons[h.id])}${E(h.title)}<span class="habit-check">${icon('check')}</span></button>
        <span class="count" data-count-for="${h.id}">${M.weekly(s,h.id,now)} / ${s.habitTargets[h.id]||h.target}</span>
        ${round('minus',`${I18n.t('msg_remove_activity_from')} `+h.title,'habit-minus',h.id)}${round('plus',`${I18n.t('msg_add_activity_to')} `+h.title,'habit-plus',h.id)}
    </div>`).join('');
    return `<div class="intro"><p class="kicker">${weekday(now)}</p><h1>${I18n.t('msg_today')}</h1></div>
    <button class="hero" data-annual="${pct}" aria-label="${I18n.t('msg_annual_progress')} ${pct} %" ${attr('go','goals')}><span class="hero-main"><span><span class="hero-caption">${I18n.t('msg_annual_progress_progression_annu')}</span><strong class="hero-value"><span data-number>0</span><small>%</small></strong></span>${C.gauge()}</span>
    <span class="hero-foot">${I18n.count('goals_reached',done,scores.length)} ${icon('right')}</span></button>
    <div class="pair home-metrics">
    <button class="metric" ${attr('weigh')} aria-label="${I18n.t('msg_log_weight')}"><span class="row">${icon('scale')}${I18n.t('msg_latest_weight')}</span><strong>${weightText(weight)}${weight==null?'':' <small>kg</small>'}</strong><span class="link" aria-hidden="true">${icon('plus')}</span></button>
    <button class="metric" ${attr('go','screen')}><span class="row">${icon('phone')}${I18n.t('msg_screen_time')}</span><strong>${M.fmtH(M.mean(days))}</strong><span class="small">${I18n.count('full_days',days.length)} ›</span></button></div>
    ${sectionHead(I18n.t('msg_this_week'),link(M.dateLabel(week)+' – '+M.dateLabel(M.plusDays(week,6)),'go','habits'))}${rows}
    `;
}
function summary(s,g){
    if(g.kind==='savings')return M.euros(M.savingsNet(s))+` ${I18n.t('msg_of')} `+M.euros(g.target);
    if(g.kind==='weight'){const v=M.latest(s.weight);return v==null?I18n.t('msg_no_weigh_ins'):weightText(v)+` ${I18n.t('msg_kg_of')} `+M.fmt(g.target)+' kg';}
    if(g.kind==='screen'){
        const v=M.mean(M.screenDays(s));if(v==null)return I18n.t('msg_no_full_days_recorded');
        const n=Math.round((v-g.target)*60);return M.fmtH(v)+` ${I18n.t('msg_day_jour')}`+(n>0?' · '+n+` ${I18n.t('msg_min_over')}`:'');
    }
    if(g.kind==='count')return (M.progress(s,g)===100?`${I18n.t('msg_reached_atteint')} `:'')+M.amount(s,g)+` ${I18n.t('msg_of')} `+g.target;
    if(M.status(s,g)===I18n.base('msg_upcoming_a_venir'))return `${I18n.t('msg_upcoming_first_milestone_on')} `+M.dateLabel(g.milestones[0].due);
    return M.doneSteps(s,g)+' / '+g.milestones.length+` ${I18n.t('msg_milestones_completed')}`;
}
function goalRow(s,g) {
    const p=g.kind==='savings'?M.savingsPercent(s,g):M.progress(s,g),metric=g.kind==='savings'||g.kind==='weight'||g.kind==='screen',over=g.kind==='screen'&&M.mean(M.screenDays(s))>g.target;
    return `<button class="goal-line ${M.reached(s,g)?'is-complete':''}" ${attr('goal',g.id)}>${goalIcon(g)}<span class="flex1"><span class="row"><strong>${E(I18n.goal(g).title)}</strong>${metric?`<b class="${over?'warn':'accent'}">${g.kind==='savings'?M.fmt(p):p} %</b>`:''}</span>
    <span class="meta">${E(summary(s,g))}</span>${metric?rail(p,over?'var(--coral)':'var(--accent)','goal-'+g.id):''}</span>
    ${g.kind==='steps'?`<span class="mini-steps">${stepsRail(g,s)}</span>`:M.reached(s,g)?icon('check'):g.kind==='count'?icon('right'):''}</button>`;
}
function goals(s,filter){
    const items=s.goals.filter(g=>filter===I18n.base('msg_all')||M.status(s,g)===filter);
    const groups=[[I18n.t('msg_measurements'),['weight','screen','savings']],[I18n.t('msg_milestones_jalons'),['steps']],[I18n.t('msg_counters'),['count']]];
    return `<div class="intro"><div class="title-row"><h1>${I18n.t('msg_goals')}</h1>${button(I18n.t('msg_add'),'new-goal','','secondary','plus')}</div></div>
    ${segment([I18n.base('msg_all'),I18n.base('msg_in_progress'),I18n.base('msg_upcoming_a_venir'),I18n.base('msg_completed_atteints')].map(x=>[x,I18n.label(x)]),filter,'filter',I18n.t('msg_goal_status'))}
    ${groups.map(([name,kinds])=>{const rows=items.filter(g=>kinds.includes(g.kind));return rows.length?`<p class="kicker group-title">${name}</p>${rows.map(g=>goalRow(s,g)).join('')}`:'';}).join('')}
    ${items.length?'':empty(I18n.t('msg_no_goals_here'),filter===I18n.base('msg_all')?I18n.t('msg_create_your_first_goal_to_get_started'):I18n.t('msg_no_goals_with_this_status'),filter===I18n.base('msg_all')?button(I18n.t('msg_create_goal'),'new-goal'):link(I18n.t('msg_show_all_goals'),'filter',I18n.base('msg_all')))}`;
}
function weightPanel(graph,reveal=false){
    const weeks=graph.project&&graph.deadline?(C.dayNumber(graph.deadline)-C.dayNumber(M.today()))/7:0;
    const pace=graph.points.length&&weeks>0?(graph.target-graph.points.at(-1).value)/weeks:null;
    let drawing=empty(I18n.t('msg_no_weigh_ins_in_this_period'),I18n.t('msg_choose_another_period_or_log_your_weight'),link(I18n.t('msg_log_weight'),'weigh'));
    if(graph.points.length)drawing=`${C.weightSVG(graph,reveal)}<div class="chart-key"><span><i class="dot"></i>${I18n.t('msg_weigh_in_pesee')}</span><span><i class="sampleline"></i>${I18n.t('msg_7_day_average_moyenne_sur_7_jo')}</span></div>
       ${graph.project?'<p class="chart-caption">'+(pace==null?I18n.t('msg_no_pace_available_for_this_deadline'):`${I18n.t('msg_projected_trend')} `+M.fmt(pace)+` ${I18n.t('msg_kg_week')}`)+'</p>':''}
       <div class="inspect"><div class="flex1"><strong id="point-date"></strong><span class="meta" id="point-avg"></span></div><strong id="point-value"></strong>${round('left',I18n.t('msg_previous_weigh_in'),'point','-1',true)}${round('right',I18n.t('msg_next_weigh_in'),'point','1',true)}</div>`;
    return drawing;
}
function weight(s,u,graph,reveal){
    const g=goal(s,'weight'),target=Number(g?.target||65),current=M.sorted(s.weight).at(-1),now=M.today();
    const avg=M.weightAvg(s,now),growth=M.trend(s,now);
    const periods=[['7',I18n.t('msg_7d')],['30',I18n.t('msg_30d')],['90',I18n.t('msg_90d')],['goal',I18n.t('msg_deadline')]];
    const intro=`<div class="title-row"><h1>${I18n.t('msg_weight')}</h1>${button(I18n.t('msg_weigh_in_pesee'),'weigh','','secondary','plus')}</div>`;
    if(!current)return intro+empty(I18n.t('msg_your_first_weigh_in'),I18n.t('msg_log_your_weight_to_start_tracking'),button(I18n.t('msg_log_first_weigh_in'),'weigh'));
    const list=`<div class="between weight-actions">${link(I18n.t('msg_history_short'),'weight-log','','clock')}${g?link(I18n.t('msg_analysis_short'),'goal-analysis',g.id,'chart'):''}</div>`;
    const delta=target-Number(current.value);
    return `${intro}<div class="between reading-head"><div><div class="big">${weightText(current.value)}<span class="unit">kg</span></div><span class="meta">${I18n.t('msg_latest_weight_derniere_pesee')} ${dateLong(current.date)}</span></div><div class="target"><b>${weightText(Math.abs(delta))} kg</b><span class="meta">${delta<0?I18n.t('msg_above_target'):I18n.t('msg_to_target')}</span></div></div>
       ${segment(periods,u.period,'period',I18n.t('msg_weight_range'))}<div class="weight-panel"><div data-weight-chart>${weightPanel(graph,reveal)}</div></div>
       <div class="pair values"><div><span class="meta">${I18n.t('msg_7_day_average_moyenne_7_jours')}</span><strong>${avg==null?'—':weightText(avg)+' kg'}</strong></div><div><span class="meta">${I18n.t('msg_weekly_change')}</span><strong>${growth==null?'—':(growth>=.05?'+':'')+weightText(Math.abs(growth)<.05?0:growth)+' kg'}</strong></div></div>${list}`;
}
function calendar(s,u){
    const h=M.habitDefs.find(x=>x.id===u.habit),mo=u.habitMonth,first=mo+'-01',selected=u.habitDay,cal=new Date(first+'T12:00:00');
    const count=new Date(cal.getFullYear(),cal.getMonth()+1,0).getDate(),offset=(cal.getDay()+6)%7;
    const cells=(I18n.en?['M','T','W','T','F','S','S']:['L','M','M','J','V','S','D']).map(t=>`<span class="day-name" aria-hidden="true">${t}</span>`).join('')+'<span></span>'.repeat(offset)+Array.from({length:count},(_,i)=>{
        const d=mo+'-'+String(i+1).padStart(2,'0'),n=M.daily(s,h.id,d);
        return `<button class="day ${n?'logged':''}" aria-label="${dateLong(d)}, ${habitCount(h,n)}" aria-pressed="${d===selected}" ${d===M.today()?'aria-current="date"':''} ${attr('cal-day',d)}><span>${i+1}</span></button>`;
    }).join('')+'<span aria-hidden="true"></span>'.repeat(42-offset-count);
    const target=s.habitTargets[h.id]||h.target,val=M.daily(s,h.id,selected),monthly=M.monthHabits(s,mo)[h.id];
    return {cells,month:cap(M.monthName(mo)),info:`<div class="between cal-info"><button class="flex1" style="text-align:left" ${attr('edit-activity')}><strong>${cap(weekday(selected))}</strong><span class="meta">${habitCount(h,val)} ${icon('pen')}</span></button>
       ${round('minus',I18n.t('msg_remove_activity'),'cal-delta','-1')}${round('plus',I18n.t('msg_add_activity'),'cal-delta','1')}</div>
       <div class="cal-summary pair"><div class="${M.weekly(s,h.id,selected)>=target?'is-complete':''}"><span class="meta">${I18n.t('msg_selected_week')} <span class="habit-check">${icon('check')}</span></span><strong class="accent">${M.weekly(s,h.id,selected)} / ${target}</strong></div><div><span class="meta">${I18n.t('msg_monthly_total')}</span><strong>${habitCount(h,monthly)}</strong></div></div>`};
}
function habits(s,u){
    const h=M.habitDefs.find(x=>x.id===u.habit),cal=calendar(s,u);
    return `<div class="title-row"><h1>${I18n.t('msg_habits')}</h1></div><button class="pick full" ${attr('pick-habit')}><span class="row">${icon(icons[h.id])}${h.title}</span>${icon('down')}</button>
       ${sectionHead(cal.month,`<span class="row">${round('calendar',I18n.t('msg_choose_a_month'),'cal-date','',true)}${round('left',I18n.t('msg_previous_month'),'cal-month','-1',true)}${round('right',I18n.t('msg_next_month'),'cal-month','1',true)}</span>`)}
       <div class="calendar" aria-label="${I18n.t('msg_calendar_for')} ${h.title}">${cal.cells}</div>
       <div data-cal-detail>${cal.info}</div>`;
}
function usageIcon(pkg){
    return `<img class="app-icon" alt="" decoding="async" loading="lazy" src="file:///cap2027-icons/${encodeURIComponent(pkg)}">`;
}
function screenPeriod(s,u){
    const {day,apps,value,period,count,under,change,partial}=ScreenInsights.range(s,u);
    const legend=day?cap(weekday(day))+(partial?' · '+I18n.t('msg_partial_day'):''):I18n.t('msg_average')+' '+I18n.count('days',count);
    const percent=change==null?null:Math.round(Math.abs(change));
    const delta=percent==null?'—':(percent===0?'':change<0?'−':'+')+M.fmt(percent)+' %';
    const stats=`<div><span class="meta">${I18n.t('msg_weekly_under')}</span><strong class="${!count?'':under===count?'accent':under===0?'warn':''}">${count?under+'/'+I18n.count('days',count):'—'}</strong></div>
        <div><span class="meta">${I18n.t('msg_weekly_change_screen')}</span><strong class="${!percent?'':change<0?'accent':'warn'}">${delta}</strong></div>`;
    const ranking=apps.length?apps.slice(0,3).map(a=>`<button ${attr("sm-app",a.pkg)} class="app-row${M.isExcluded(s,a.pkg)?" usage-excluded":""}">${usageIcon(a.pkg)}<div class="flex1"><div class="between"><span>${E(M.appLabel(a.pkg,s))}</span><b>${M.fmtH(a.hours)}</b></div>${rail(100*a.hours/(apps[0].hours||1),'var(--sage)','app-'+a.pkg)}</div></button>`).join(''):
       (u.access?`<p class="small">${I18n.t('msg_no_duration_available')}</p>`:link(I18n.t('msg_allow_android_usage_access'),'source'));
    const tools=round('info',I18n.t('msg_data_sources'),'source','',true)+round('filter',I18n.t('msg_excluded_apps_applications_exc'),'exclusions','',true)+
        (day?round('pen',I18n.t('msg_correct_this_day'),'manual',day,true):'');
    return {value:M.fmtH(value),legend,date:period,stats,
        tools,ranking:ranking+(apps.length?link(I18n.t('msg_all_apps'),'all-apps'):'')};
}
function screen(s,u){
    const tabs=Smart.nav(u);
    if(u.smTab&&u.smTab!=='overview')return tabs+'<div data-smart>'+Smart.content(s,u)+'</div>';
    const period=screenPeriod(s,u),target=goal(s,'screen')?.target||4;
    return `${tabs}<div class="reading-head"><div class="big" data-screen-value>${period.value}</div><span class="meta screen-context" data-screen-context>${period.legend}</span></div>
        <div class="week-toolbar">${round('left',I18n.t('msg_previous_week'),'week-step','-1',true)}<button class="link" ${attr('screen-date')}><span data-screen-label>${period.date}</span> ${icon('calendar')}</button>${round('right',I18n.t('msg_next_week'),'week-step','1',true)}${link(I18n.t('msg_today'),'screen-today',M.today(),'')}</div>
        <div data-screen-chart>${ScreenInsights.chart(s,u)}</div>
        <div class="screen-tools"><span class="small goal-key">${I18n.t('msg_target')} ${M.fmt(target)} h</span><span class="row" data-screen-tools>${period.tools}</span></div>
        <div data-smart>${Smart.content(s,u)}</div>
        ${sectionHead(I18n.t('msg_by_app'))}<div data-screen-ranking>${period.ranking}</div><div class="week-stats" data-screen-stats data-week="${u.screenWeek}">${period.stats}</div>`;
}
function gymReport(month){
    const row=JSON.parse(window.AndroidBridge?.strengthMonths?.()||'{}')[month];
    if(!row)return '';
    return `<div class="list-row"><span>${icon('dumb')} ${row.sessions} ${I18n.t('msg_workouts')}</span><b>${row.minutes} ${I18n.t('msg_min_min')} ${M.fmt(row.kg)} kg</b></div>`;
}
function month(s,u){
    const m=u.report,pm=M.shiftMonth(m,-1),r=M.monthStats(s,m),p=M.monthStats(s,pm),name=x=>new Date(x+'-15T12:00:00').toLocaleDateString(I18n.locale,{month:'long'});
    const delta=r.weights.length?Number(r.weights.at(-1).value)-Number(r.weights[0].value):null;
    const scale=Math.max(1,...Object.values(r.habits),...Object.values(p.habits));
    return `<div class="paper"><div class="between"><span class="kicker">${I18n.t('msg_monthly_review_bilan_mensuel')}</span><span>${round('info',I18n.t('msg_how_the_review_works'),'review-info','',true)}${round('left',I18n.t('msg_previous_month'),'report-month','-1',true)}${round('right',I18n.t('msg_next_month'),'report-month','1',true)}</span></div>
       <h1>${E(name(m))}</h1><p>${m.slice(0,4)} ${I18n.t('msg_vs')} ${M.monthName(pm)} ${round('calendar',I18n.t('msg_choose_review_month'),'report-date','',true)}</p></div>
       <div class="pair values"><div><span class="meta">${I18n.t('msg_weight_change')}</span><strong>${delta==null?'—':(delta>0?'+':'')+weightText(delta)+' kg'}</strong></div><div><span class="meta">${I18n.t('msg_screen_day')}</span><strong>${M.fmtH(r.screenAvg)}</strong><span class="meta">${I18n.count('tracked',r.screenDays)}</span></div></div>
       ${sectionHead(I18n.t('msg_habits'))}<div class="chart-key"><span><i class="dot" style="background:var(--accent)"></i>${cap(name(m))}</span><span><i class="dot" style="background:var(--sage)"></i>${cap(name(pm))}</span></div>
       ${M.habitDefs.map(h=>`<div class="paired-row"><span>${h.title}</span><div class="pairs">${rail(100*r.habits[h.id]/scale,'var(--accent)','current-'+h.id)}<div class="prior">${rail(100*p.habits[h.id]/scale,'var(--sage)','prior-'+h.id)}</div></div><b>${r.habits[h.id]} / ${p.habits[h.id]}</b></div>`).join('')}
       <div class="list-row"><span>${icon('goals')} ${I18n.t('msg_completed_milestones_with_dates')}</span><b class="accent">${r.milestones}</b></div>
       ${m.startsWith('2027-')&&s.savings.some(r=>r.date.startsWith(m))?`<div class="list-row"><span>${I18n.t('msg_net_savings')}</span><b>`+M.euros(r.savings)+'</b></div>':''}
       <div data-smart>${Smart.content(s,u)}</div>
       ${gymReport(m)}
       ${link(I18n.t('msg_weekly_note'),'note','','pen')}`;
}
function settings(s,archives){
    return `<div class="title-row"><h1>${I18n.t('msg_settings')}</h1>${round('back',I18n.t('msg_back_to_home'),'go','home')}</div>${sectionHead(I18n.t('msg_appearance'))}${segment([['light',I18n.t('msg_light_theme')],['dark',I18n.t('msg_dark')],['system',I18n.t('msg_system')]],s.theme,'theme',I18n.t('msg_app_theme'))}
      ${sectionHead(I18n.t('msg_language'))}${segment([['fr','Français'],['en','English'],['system',I18n.t('msg_system')]],I18n.mode,'language',I18n.t('msg_app_language'))}${sectionHead(I18n.t('msg_notifications'))}${button(I18n.t('msg_manage_reminders'),'reminders','','secondary','clock')}${sectionHead(I18n.t('msg_weekly_targets'))}${M.habitDefs.map(h=>`<button class="list-row" ${attr('habit-target',h.id)}><span>${h.title}</span><b>${habitCount(h,s.habitTargets[h.id]||h.target)} ›</b></button>`).join('')}
      ${sectionHead(I18n.t('msg_screen_time'))}${button(I18n.t('msg_access_and_manual_entry'),'source','','secondary','phone')} ${button(I18n.t('msg_excluded_apps'),'exclusions')}
      ${sectionHead(I18n.t('msg_backups'))}<p class="small">${I18n.t('msg_protection_backup')}</p><div class="stack">${button(I18n.t('msg_export_my_data'),'export','','secondary','page')}${button(I18n.t('msg_import_backup'),'import','','secondary','page')}${archives.length?button(I18n.t('msg_recovery_copies_copies_de_recupe')+archives.length+')','recoveries'):''}${s.archivedScreen?.length?button(I18n.t('msg_earlier_screen_time_data_anciennes_mesure')+s.archivedScreen.length+')','archive-screen'):''}</div>
      ${sectionHead(I18n.t('msg_local_data'))}
      <div class="form-actions">${button(I18n.t('msg_reset_data_reinitialiser_le'),'reset','','danger')}</div>`;
}
return {calendar,E,icon,icons,goal,goalIcon,attr,button,link,round,rail,stepsRail,sections,nav,sectionHead,summary,empty,cap,dateLong,weekday,weightText,weightPanel,usageIcon,screenPeriod,home,goals,weight,habits,screen,month,settings};
})();
