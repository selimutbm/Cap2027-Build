const AnalysisUI=(()=>{
'use strict';
const M=CapModel,E=M.esc,D=CapCharts.dayNumber;
const date=d=>new Date(d+'T12:00:00').toLocaleDateString(I18n.locale,{day:'numeric',month:'short',year:'numeric'});
const fmt=(v,n=1)=>Number(v).toLocaleString(I18n.locale,{maximumFractionDigits:n});
const signed=(v,n=1)=>(v>0?'+':'')+fmt(v,n);
const speed=v=>v==null?null:signed(v,2)+` ${I18n.t('msg_kg_week')}`;
const left=n=>n==null?null:n<0?`${I18n.t('msg_overdue_by')} `+(-n)+` ${I18n.t('msg_d')}`:n+` ${I18n.t('msg_d')}`;
function weightPlot(r){
    if(!r.rows.length)return '';
    const series=CapCharts.weightSeries(r.rows),first=series[0],last=series.at(-1);
    const a=D(r.start||first.date),b=Math.max(a+1,last.day,D(r.today),r.end?D(r.end):0,r.eta?D(r.eta):0);
    const values=[r.base,r.target,...series.map(p=>p.value)].filter(Number.isFinite);
    if(r.fit)values.push(r.fit.level);
    let lo=r.base,hi=r.base;for(const v of values){lo=Math.min(lo,v);hi=Math.max(hi,v);}
    lo-=.4;hi+=.4;
    const x=t=>+(37+285*(t-a)/(b-a)).toFixed(2),y=v=>+(113-96*(v-lo)/(hi-lo)).toFixed(2);
    const line=(a1,v1,a2,v2,cls)=>'<line class="'+cls+'" x1="'+x(a1)+'" y1="'+y(v1)+'" x2="'+x(a2)+'" y2="'+y(v2)+'"/>';
    const theoretical=r.end&&D(r.end)>a,projection=r.eta&&r.fit&&D(r.eta)>D(r.today);
    const path=series.map((p,i)=>(i?'L':'M')+x(p.day)+' '+y(p.avg)).join('');
    return `<svg class="analysis-plot" viewBox="0 0 340 140" role="img" aria-label="${I18n.t('msg_weigh_ins_moving_average_and_progress_toward')}">`+
        line(a,r.target,b,r.target,'goal-reference')+'<text x="2" y="'+(y(r.target)+4)+'">'+fmt(r.target)+'</text>'+
        (theoretical?line(a,r.base,D(r.end),r.target,'theory'):'')+
        (projection?line(D(r.today),r.fit.level,D(r.eta),r.target,'forecast'):'')+
        '<path class="smoothed" d="'+path+'"/>'+series.map(p=>'<circle cx="'+x(p.day)+'" cy="'+y(p.value)+'" r="2" fill="var(--blue)"/>').join('')+
        '<text x="37" y="134">'+E(M.dateLabel(r.start||first.date))+'</text><text x="322" y="134" text-anchor="end">'+E(date(M.plusDays(r.start||first.date,b-a)))+'</text></svg>'+
        `<div class="plot-legend"><span>${I18n.t('msg_weigh_ins')}</span><span>${I18n.t('msg_7_day_average')}</span>`+(theoretical?`<span>${I18n.t('msg_plan')}</span>`:'')+(projection?`<span>${I18n.t('msg_projection')}</span>`:'')+`<span>${I18n.t('msg_target')}</span></div>`;
}
function savingsPlot(r){
    let cents=0,low=0,high=r.target;
    const points=r.rows.map(row=>{
        cents+=row.cents;
        low=Math.min(low,cents/100);high=Math.max(high,cents/100);
        return [row.date,cents/100];
    });
    const x=d=>+(42+286*gapDays(d)/gapDays(r.end)).toFixed(2);
    function gapDays(d){return D(d)-D(r.start);}
    const y=n=>+(111-94*(n-low)/(high-low)).toFixed(2);
    const point=(d,n)=>x(d)+' '+y(n);
    const now=r.today>r.end?r.end:r.today;
    const actual='M'+point(r.start,0)+points.map(([d,v])=>'H'+x(d)+'V'+y(v)).join('')+'H'+x(now);
    let plan='M'+point(r.start,0);
    for(let i=1;i<=12;i++)plan+='L'+point(i===12?r.end:M.shiftMonth('2027-01',i)+'-01',r.target*i/12);
    return `<svg class="analysis-plot" viewBox="0 0 340 140" role="img" aria-label="${I18n.t('msg_net_savings_and_annual_plan_in_euros')}">`+
        '<text x="1" y="'+(y(r.target)+3)+'">1 200 €</text><path class="theory" d="'+plan+'"/>'+
        (now>=r.start?'<path class="smoothed" d="'+actual+'"/><circle fill="var(--sage)" cx="'+x(now)+'" cy="'+y(r.total)+'" r="3"/>':'')+
        (r.eta?'<path class="forecast" d="M'+point(now,r.total)+'L'+point(r.eta,r.target)+'"/>':'')+
        `<text x="42" y="132">${I18n.t('msg_jan_1')}</text><text x="328" y="132" text-anchor="end">${I18n.t('msg_dec_31')}</text></svg>`+
        `<div class="plot-legend"><span style="color:var(--sage)">${I18n.t('msg_net')}</span><span style="color:var(--carbs)">${I18n.t('msg_planned')}</span>`+
        (r.eta?`<span style="color:var(--fat)">${I18n.t('msg_projection')}</span>`:'')+'</div>';
}
function render(s,id,habit=false){
    const r=GoalAnalysis.get(s,id,M.today(),habit);if(!r)return '';
    const rows=[];
    function item(label,value){if(value!=null)rows.push('<div><dt>'+E(label)+'</dt><dd>'+E(value)+'</dd></div>');}
    let status=r.status,summary='',graphic='',note='';
    if(r.status!==I18n.base('msg_goal_reached')&&r.start&&r.start>r.today)summary=`${I18n.t('msg_starts_on')} `+date(r.start)+'.';
    if(r.kind==='savings'){
        item(I18n.t('msg_net_savings'),M.euros(r.total));item(I18n.t('msg_left_to_save'),M.euros(r.remaining));
        item(I18n.t('msg_monthly_average'),r.average==null?'—':M.euros(r.average));
        item(I18n.t('msg_required_per_month'),r.required==null?'—':M.euros(r.required));
        item(I18n.t('msg_planned_total'),M.euros(r.expected));
        item(I18n.t('msg_ahead_or_behind'),(r.deviation>0?'+':'')+M.euros(r.deviation));
        if(r.eta)item(I18n.t('msg_estimated_completion'),date(r.eta));
        graphic=savingsPlot(r);
        if(r.eta)note=I18n.t('msg_based_on_the_last_three_full_months');
    }else if(r.kind==='weight'){
        if(r.expected!=null&&r.target!==r.base)item(I18n.t('msg_planned_progress'),fmt(100*(r.expected-r.base)/(r.target-r.base),0)+' %');
        item(I18n.t('msg_latest_weight'),r.last==null?null:fmt(r.last)+' kg');item(I18n.t('msg_7_day_average_moyenne_sur_7_jo'),r.avg7==null?null:fmt(r.avg7,2)+' kg');
        item(I18n.t('msg_30_day_pace'),speed(r.weekRate));item(I18n.t('msg_required_pace'),speed(r.required));
        item(I18n.t('msg_difference_from_planned_weight'),r.deviation==null?null:signed(r.deviation,2)+' kg');
        item(I18n.t('msg_estimated_completion'),r.eta?date(r.eta):null);
        item(I18n.t('msg_7_day_change_in_pace'),speed(r.rateChange));
        graphic=weightPlot(r);note=I18n.t('msg_based_on_moving_averages_estimates_need_at_l');
        if(!summary)summary=r.status===I18n.base('msg_goal_reached')?I18n.t('msg_your_latest_weight_meets_your_goal'):r.eta&&r.end?(r.eta<=r.end?I18n.t('msg_at_this_pace_you_ll_reach_your_goal_early'):I18n.t('msg_at_this_pace_you_ll_reach_your_goal_after_th')):I18n.t('msg_no_estimate_yet');
    }else if(r.kind==='screen'){
        function windowRows(p,k){
            item(`${I18n.t('msg_average')} `+k+` ${I18n.t('msg_d')}`,p.n?M.fmtH(p.avg)+' ('+p.n+'/'+k+` ${I18n.t('msg_d_j')}`:'—');
            item(`${I18n.t('msg_below_target')} `+k+` ${I18n.t('msg_d')}`,p.n?rational(p.ok,p.n)+' · '+fmt(p.pct,0)+' %':null);
        }
        windowRows(r.seven,7);windowRows(r.month,30);
        item(I18n.t('msg_average_overage_on_days_above_target_30d'),r.month.excess!=null?M.fmtH(r.month.excess):null);
        item(I18n.t('msg_30_day_change'),r.change30==null?null:signed(r.change30*60,0)+` ${I18n.t('msg_min_day')}`);
        if(r.peak)item(I18n.t('msg_highest_day_30d'),[I18n.t('msg_sunday'),I18n.t('msg_monday'),I18n.t('msg_tuesday'),I18n.t('msg_wednesday'),I18n.t('msg_thursday'),I18n.t('msg_friday'),I18n.t('msg_saturday')][r.peak.i]+' · '+M.fmtH(r.peak.avg));
        for(const [pkg,ms] of r.ranked)item(M.appLabel(pkg,s),M.fmtH(ms/3600000)+` ${I18n.t('msg_total_on_days_above_target')}`);
        summary=r.change==null?I18n.t('msg_weekly_comparisons_need_two_full_weeks'):Math.abs(r.change)*60<1?I18n.t('msg_no_change_from_last_week_s_average'):Math.round(Math.abs(r.change)*60)+` ${I18n.t('msg_min')} `+(r.change<0?I18n.t('msg_less'):I18n.t('msg_more'))+` ${I18n.t('msg_per_day_compared_with_last_week')}`;
        note=I18n.t('msg_only_full_days_with_recorded_or_corrected_da');
    }else if(r.kind==='count'){
        item(I18n.t('msg_completed'),rational(r.n,r.target));item(I18n.t('msg_remaining'),r.left);item(I18n.t('msg_time_left'),left(r.remaining));
        item(I18n.t('msg_planned_progress'),r.expected==null?null:fmt(r.expected,1)+' / '+r.target);
        item(I18n.t('msg_schedule_difference'),r.delta==null?null:signed(r.delta,1)+` ${I18n.t('msg_units')}`);
        item(I18n.t('msg_average_pace'),r.rate>0?`${I18n.t('msg_1_every')} `+fmt(1/r.rate)+` ${I18n.t('msg_d')}`:r.rate===0?I18n.t('msg_none_yet'):null);
        item(I18n.t('msg_required_pace'),r.required==null?null:`${I18n.t('msg_1_every')} `+fmt(r.required)+` ${I18n.t('msg_d')}`);
        item(I18n.t('msg_30_day_change_variation_sur_30'),r.change==null?null:signed(r.change,0)+` ${I18n.t('msg_completed_realisation_s')}`);
        item(I18n.t('msg_estimated_completion'),r.eta?date(r.eta):null);
        if(!summary)summary=r.left===0?I18n.t('msg_you_ve_reached_your_goal'):r.remaining!=null&&r.remaining>=0?r.left+` ${I18n.t('msg_to_complete_by')} `+date(r.end)+'.':I18n.t('msg_add_start_and_end_dates_to_compare_your_pace');
    }else if(r.kind==='steps'){
        item(I18n.t('msg_completed_milestones'),rational(r.n,r.total));item(I18n.t('msg_remaining'),r.total-r.n);
        if(r.dated)item(I18n.t('msg_milestone_schedule'),r.datedDone+` ${I18n.t('msg_completed_valide_s')} `+r.required+` ${I18n.t('msg_expected_out_of')} `+r.dated);
        item(I18n.t('msg_completed_in_the_last_30_days'),r.recent);item(I18n.t('msg_time_to_deadline'),left(r.remaining));
        for(const m of r.late)item(`${I18n.t('msg_overdue')} `+date(m.due),I18n.step(m));
        for(const m of r.soon)item(`${I18n.t('msg_upcoming')} `+date(m.due),I18n.step(m));
        if(!summary)summary=r.next?`${I18n.t('msg_next_milestone')} `+I18n.step(r.next)+(r.next.due?' · '+date(r.next.due):''):r.total?I18n.t('msg_all_milestones_complete'):I18n.t('msg_no_milestones_yet');
        if(r.dated&&r.dated<r.total)note=I18n.t('msg_schedule_tracking_uses_dated_milestones');
        if(!r.dated)note=I18n.t('msg_add_dates_to_track_progress_against_your_pla');
        if(id==='projectc')note+=` ${I18n.t('msg_milestones_show_what_you_ve_completed')}`;
    }else{
        status=null;
        for(const [k,p] of [[4,r.four],[12,r.twelve]]){
            item(`${I18n.t('msg_success_rate')} `+k+` ${I18n.t('msg_weeks')}`,p.n?fmt(p.rate,0)+' % · '+p.n+` ${I18n.t('msg_weeks_tracked')}`:'—');
            item(`${I18n.t('msg_workouts_per_week')} `+k+` ${I18n.t('msg_wk')}`,p.n?fmt(p.avg):null);
        }
        item(I18n.t('msg_current_streak'),r.streak+` ${I18n.t('msg_wk')}`);item(I18n.t('msg_best_streak'),r.best+` ${I18n.t('msg_wk')}`);item(I18n.t('msg_this_week'),rational(r.current,r.target));
        summary=r.change==null?I18n.t('msg_comparisons_need_eight_full_weeks'):r.change===0?I18n.t('msg_no_change_between_the_last_two_four_week_per'):(r.change>0?`${I18n.t('msg_up')} `:`${I18n.t('msg_down')} `)+fmt(Math.abs(r.change),0)+` ${I18n.t('msg_points_over_four_weeks')}`;
        note=I18n.t('msg_full_weeks_since_your_first_recorded_activit');
    }
    const tone={'Objectif atteint':'good','En avance':'good','Légèrement en retard':'watch','En retard':'late'}[status]||'';
    return (status?'<strong class="trajectory '+tone+'">'+E(I18n.label(status))+'</strong>':'')+(summary?'<p>'+E(summary)+'</p>':'')+graphic+
        '<dl class="analysis-stats">'+rows.join('')+'</dl>'+(note?'<p class="small">'+E(note.trim())+'</p>':'');
}
function rational(n,d){return n+' / '+d;}
return {render};
})();
