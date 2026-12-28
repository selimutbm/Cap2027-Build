const CapForms = (() => {
'use strict';
const M=CapModel,V=CapViews,{E,icon,button,round,link,attr}=V;
const field=(label,name,type,value='',attrs='')=>`<label class="field">${E(label)}<input name="${E(name)}" type="${type}" value="${E(value??'')}" ${attrs}></label>`;
const submit=text=>`<div class="form-actions"><button type="submit" class="btn full">${E(text)}</button></div>`;
const head=(title,kicker='',ico='')=>`<div class="sheet-head"><div>${kicker?`<span class="kicker sheet-label">${ico?icon(ico):''}${E(kicker)}</span>`:''}<h2 id="sheet-title">${E(title)}</h2></div></div>`;
const form=(name,fields,caption)=>`<form data-form="${name}" novalidate>${fields}<p class="error small" role="alert" data-error></p>${submit(caption)}</form>`;
function ledger(s,g){
    const history=M.sorted(s.savings).reverse().map(r=>`<button class="list-row full" ${attr('movement',r.id)}>
        <span class="flex1">${M.categories[r.category]}<span class="meta" style="overflow-wrap:anywhere">${M.dateLabel(r.date)}${r.note?' · '+E(r.note):''}</span></span>
        <b class="${r.cents<0?'warn':'accent'}">${r.cents>0?'+':''}${M.euros(r.cents/100)}</b>${icon('pen')}</button>`).join('');
    return `<div class="between"><strong>${V.summary(s,g)}</strong>${button(I18n.t('msg_add'),'movement','','secondary','plus')}</div>
        ${history}`;
}
function movementForm(s,id){
    const r=s.savings.find(row=>row.id===id);
    const select=(name,label,options,value)=>`<label class="field">${label}<select name="${name}">${Object.entries(options).map(([v,text])=>
        `<option value="${v}" ${value===v?'selected':''}>${text}</option>`).join('')}</select></label>`;
    const max=M.today()<'2027-12-31'?M.today():'2027-12-31';
    const fields=select('direction',I18n.t('msg_transaction'),{in:I18n.t('msg_deposit'),out:I18n.t('msg_withdrawal')},r?.cents<0?'out':'in')+
        field(I18n.t('msg_amount'),'amount','text',r?(Math.abs(r.cents)/100).toFixed(2).replace('.',I18n.en?'.':','):'','inputmode="decimal" required')+
        field(I18n.t('msg_date'),'date','date',r?.date||M.today(),`min="2027-01-01" max="${max}" required`)+
        select('category',I18n.t('msg_category'),M.categories,r?.category||'savings')+
        field(I18n.t('msg_optional_note'),'note','text',r?.note,'maxlength="240"')+
        `<p class="small">${I18n.t('msg_only_new_savings_in_2027_exclude_transfers_b')}</p>`;
    return head(r?I18n.t('msg_edit_transaction'):I18n.t('msg_new_transaction'),I18n.t('msg_savings'),'wallet')+
        form('movement',fields,I18n.t('msg_save'))+(r?button(I18n.t('msg_delete'),'delete-movement',id,'danger','trash'):'');
}
function detail(s,id) {
    const g=V.goal(s,id);if(!g)return head(I18n.t('msg_goal_not_found'))+button(I18n.t('msg_close'),'close');
    const steps=g.kind==='steps',p=M.progress(s,g);
    const header=head(I18n.goal(g).title)+
        `<p class="meta">${E([I18n.goal(g).sub,g.deadline?`${I18n.t('msg_due')} `+V.dateLong(g.deadline)+' '+g.deadline.slice(0,4):''].filter(Boolean).join(' · '))}</p>`;
    const progress=`<div class="sheet-progress ${M.reached(s,g)?'is-complete':''}"><div class="between"><span class="small">${steps?I18n.t('msg_completed_milestones'):I18n.t('msg_progress_progression')}</span><b class="accent">${steps?M.doneSteps(s,g)+` ${I18n.t('msg_of')} `+g.milestones.length:(g.kind==='savings'?M.fmt(M.savingsPercent(s,g)):p)+' %'}</b>${round('chart',I18n.t('msg_analysis_short'),'goal-analysis',id,true)}</div>${steps?V.stepsRail(g,s):V.rail(p)}</div>`;
    let body='';
    if(g.kind==='savings')return header+progress+ledger(s,g);
    if(steps) body=V.sectionHead(I18n.t('msg_milestones'))+g.milestones.map(m=>{
        const done=!!s.checks[id]?.[m.id],date=s.milestoneDone[id]?.[m.id];
        const sub=done?I18n.t('msg_completed_valide')+(date?` ${I18n.t('msg_on')} `+V.dateLong(date):''):(m.due?`${I18n.t('msg_due_prevu_le')} `+V.dateLong(m.due):I18n.t('msg_pending'));
        return `<button class="step-row" ${attr('step',m.id)} aria-pressed="${done}"><span class="tick">${done?icon('check'):''}</span><span><b>${E(I18n.step(m,g))}</b><span class="meta">${E(sub)}</span></span></button>`;
    }).join('');
    else if(g.kind==='count'){
        const n=M.amount(s,g);body=`<div class="between panel"><p><b>${n} / ${E(g.target)}</b></p><span>${round('minus',I18n.t('msg_remove_one'),'goal-count','-1',false,n===0)}${round('plus',I18n.t('msg_add_one'),'goal-count','1')}</span></div>`;
        if(id==='books'||id==='trips')body+=`${s[id].slice().reverse().map(x=>`<div class="list-row"><strong>${E(x?.title??x)}</strong><span class="small">${x?.date?E(M.dateLabel(x.date)):''}</span></div>`).join('')}`;
    }else body=`<p>${E(V.summary(s,g))}</p>${link(g.kind==='weight'?I18n.t('msg_open_weight_chart'):I18n.t('msg_analyze_screen_time'),'go',g.kind==='weight'?'weight':'screen')}`;
    return header+progress+body+`<p class="inside-status" role="status" data-sheet-status></p><div class="form-actions">${button(I18n.t('msg_edit_goal'),'edit-goal',g.id,'secondary','pen')}</div>`;
}
function editor(d,existing) {
    const steps=d.kind==='steps';
    const editSteps=d.milestones?.map((m,i)=>`<div class="edit-line" data-step-index="${i}">
        ${field(`${I18n.t('msg_milestone')} `+(i+1),'step-text','text',I18n.step(m,d),'required')}${field(I18n.t('msg_milestone_date'),'step-due','date',m.due)}
        <div class="edit-controls">${round('up',`${I18n.t('msg_move_milestone_up')} `+(i+1),'move-up',m.id,false,i===0)}${round('down',`${I18n.t('msg_move_milestone_down')} `+(i+1),'move-down',m.id,false,i===d.milestones.length-1)}${round('trash',`${I18n.t('msg_remove_milestone_retirer_le_jalon')} `+(i+1),'remove-step',m.id)}</div></div>`).join('')||'';
    const fields=field(I18n.t('msg_name'),'title','text',I18n.goal(d).title,'maxlength="100" required')+field(I18n.t('msg_description'),'sub','text',I18n.goal(d).sub,'maxlength="160"')+field(I18n.t('msg_start_optional'),'startDate','date',d.startDate)+field(I18n.t('msg_deadline_optional'),'deadline','date',d.deadline)+
        field(I18n.t('msg_custom_icon_optional'),'icon','text',d.icon,'maxlength="8"')+
        (!existing?`<label class="field">${I18n.t('msg_goal_type')}<select name="kind"><option value="count" ${steps?'':'selected'}>${I18n.t('msg_counter')}</option><option value="steps" ${steps?'selected':''}>${I18n.t('msg_checklist')}</option></select></label>`:'')+
        (steps?V.sectionHead(I18n.t('msg_milestone_order'))+editSteps+button(I18n.t('msg_add_milestone'),'append-step','','secondary','plus'):
        field(I18n.t('msg_target_valeur_cible')+(d.kind==='weight'?' (kg)':d.kind==='screen'?' (heures)':''),'target','number',d.target,'min="0.1" max="100000" step="any" required')+(d.kind==='weight'?field(I18n.t('msg_starting_weight_kg'),'start','number',d.start,'min="0.1" step="any" required'):''));
    return head(existing?I18n.t('msg_edit_goal'):I18n.t('msg_new_goal'),I18n.t('msg_goal_details'))+form('goal',fields,I18n.t('msg_save_goal'))+(existing?`<div class="form-actions">${button(I18n.t('msg_delete_goal'),'delete-goal',d.id,'danger','trash')}</div>`:'');
}
function content(s,u,sh,archives) {
    const h=M.habitDefs.find(x=>x.id===u.habit);
    if(sh.type==='nutrition-info')return NutritionUI.content(s,u,sh);
    if(sh.type.startsWith('food-'))return NutritionUI.content(s,u,sh);
    if(['reminders','reminder-edit','reminder-log','reminder-info'].includes(sh.type))return Reminders.content(s,sh,window.AndroidBridge);
    if(sh.type==='reduction')return head(I18n.t('msg_reduction_target'))+form('reduction',field(I18n.t('msg_reduce_by'),'percent','number',s.screenReduction,'min="1" max="50" required'),I18n.t('msg_save'));
    switch(sh.type){
        case 'review-info':return head(I18n.t('msg_how_the_review_works'))+`<p>${I18n.t('msg_earlier_weeks_count_toward_the_month_of_thei')}</p>`;
        case 'goal-analysis':{
            const g=V.goal(s,sh.id);
            return head(I18n.t('msg_analysis_short'),g?I18n.goal(g).title:'')+`<div data-report>${AnalysisUI.render(s,sh.id)}</div>`;
        }
        case 'weight-log':{
            const rows=M.sorted(s.weight).reverse(),limit=sh.limit||40;
            return head(I18n.t('msg_history_short'),I18n.t('msg_weight'))+rows.slice(0,limit).map(r=>
                `<button class="list-row full" ${attr('weigh',r.date)}><span class="flex1">${V.dateLong(r.date)} ${r.date.slice(0,4)}</span><b>${V.weightText(r.value)} kg</b>${icon('pen')}</button>`).join('')+
                (rows.length>limit?link(I18n.t('msg_show_earlier_measurements'),'more-history',String(limit+40)):'');
        }
        case 'movement':return movementForm(s,sh.id);
        case 'detail':return detail(s,sh.id);
        case 'edit':return editor(sh.draft,sh.existing);
        case 'confirm':return head(sh.title)+`<p>${E(sh.copy)}</p><div class="form-actions decision">${button(sh.cancel||I18n.t('msg_cancel'),'cancel-confirm')}${button(sh.accept||I18n.t('msg_confirm'),'confirm','','danger')}</div>`;
        case 'weigh':{
            const row=s.weight.find(r=>r.date===sh.id),date=row?.date||M.today();
            return head(row?I18n.t('msg_edit_weigh_in'):I18n.t('msg_log_weight'))+form('weigh',field(I18n.t('msg_date'),'date','date',date,'required')+field(I18n.t('msg_weight_in_kilograms'),'value','number',row?.value??'','min="30" max="250" step="0.1" inputmode="decimal" required'),I18n.t('msg_save_weight'))+(row?button(I18n.t('msg_delete_weigh_in'),'delete-weight',row.date,'danger','trash'):'');
        }
        case 'pick-habit':return head(I18n.t('msg_choose_a_habit'))+'<div class="stack">'+M.habitDefs.map(h=>button(h.title,'choose-habit',h.id,'secondary',V.icons[h.id])).join('')+'</div>';
        case 'activity':return head(h.title,V.cap(V.weekday(u.habitDay)),V.icons[h.id])+form('activity',field(I18n.t('msg_activity_count_0_to_remove'),'count','number',M.manualDaily(s,h.id,u.habitDay),'min="0" max="99" step="1" required'),I18n.t('msg_save'));
        case 'habit-target':{
            const def=M.habitDefs.find(x=>x.id===sh.id);return head(def.title,I18n.t('msg_weekly_target'))+form('habit-target',field(I18n.t('msg_target_per_week'),'count','number',s.habitTargets[def.id]||def.target,'min="1" max="99" step="1" required'),I18n.t('msg_save'));
        }
        case 'source':{
            const d=u.weekDay,day=s.usageDays[d],isDay=u.page==='screen'&&!!d;
            const comparison=isDay&&day?`<div class="list-row"><span>${I18n.t('msg_screen_unlocked')}</span><b>${M.fmtH(day.legacyMillis/3600000)}</b></div>
                <div class="list-row"><span>${I18n.t('msg_included_apps')}</span><b>${M.fmtH(M.filteredHours(s,day))}</b></div>`:'';
            return head(I18n.t('msg_data_source'),I18n.t('msg_screen_time'),'phone')+`<div class="stack">
            <strong>${u.access?I18n.t('msg_usage_access_allowed'):I18n.t('msg_usage_access_off')}</strong>
            ${comparison}<p class="small">${I18n.t('msg_only_included_apps_in_the_foreground_count_w')}</p>
            ${u.access?button(u.syncing?I18n.t('msg_refreshing'):I18n.t('msg_refresh_now'),'sync','','secondary','refresh'):''}
            ${button(I18n.t('msg_android_access_settings'),'usage-settings')}${button(I18n.t('msg_correct_a_day'),'manual',isDay?d:M.today())}
            <p class="inside-status" data-sheet-status role="status"></p></div>`;
        }
        case 'exclusions':{
            const options=M.exclusionOptions(s).map(([id,label])=>`<label class="usage-option">
                <input type="checkbox" name="excluded" value="${E(id)}" ${s.screenExclusions.includes(id)?'checked':''}> <span>${E(label)}</span></label>`).join('');
            return head(I18n.t('msg_excluded_apps'),I18n.t('msg_screen_time_goal'),'phone')+form('exclusions',
                `<p class="small">${I18n.t('msg_select_apps_to_exclude_from_included_apps_ov')}</p>
                <div class="stack usage-options">${options}</div>`,I18n.t('msg_save'));
        }
        case 'manual':{
            const date=sh.id||M.today(),prev=M.screenRows(s).find(v=>v.date===date),mins=Math.round(Number(prev?.value||0)*60);
            return head(I18n.t('msg_correct_duration'),I18n.t('msg_screen_time'))+form('manual',
                field(I18n.t('msg_date'),'date','date',date,'max="'+M.today()+'" required')+
                '<div class="field-grid">'+field(I18n.t('msg_hours'),'hours','number',prev?Math.min(25,Math.floor(mins/60)):'','placeholder="—" min="0" max="25" step="1"')+
                field(I18n.t('msg_minutes'),'minutes','number',prev?mins%60:'','placeholder="—" min="0" max="59" step="1"')+'</div>',I18n.t('msg_save_duration'))+
                (prev?.source==='manual'?button(I18n.t('msg_remove_correction'),'manual-remove',date):'');
        }
        case 'screen-date':return head(I18n.t('msg_choose_a_date'),I18n.t('msg_screen_time'))+form('screen-date',field(I18n.t('msg_date_in_week'),'date','date',u.weekDay||u.screenWeek,'max="'+M.today()+'" required'),I18n.t('msg_show'));
        case 'cal-date':return head(I18n.t('msg_choose_a_month'),I18n.t('msg_habits'))+form('cal-date',field(I18n.t('msg_month'),'month','month',u.habitMonth,'required'),I18n.t('msg_show_calendar'));
        case 'report-date':return head(I18n.t('msg_choose_a_month'),I18n.t('msg_monthly_review'))+form('report-date',field(I18n.t('msg_month'),'month','month',u.report,'required'),I18n.t('msg_show_review'));
        case 'sm-insights':{
            const c=Smart.context(s,u),key=sh.id.slice(2);
            const group=sh.id.startsWith('g:')?c.r?.rules.find(x=>x.id===key):null;
            return head('Insights')+(Smart.cards(c,sh.id.startsWith('p:')?key:'',group,true)+(!sh.id?Smart.activity(c):'')||'<p>—</p>');
        }
        case 'sm-info':return head(I18n.t('msg_data_sources'))+'<p>'+E(sh.id)+'</p>';
        case 'sm-log':return head(I18n.en?'Attempts':'Tentatives')+Smart.attempts(Smart.context(s,u),sh.id||'',true);
        case 'sm-app':return head(M.appLabel(sh.id,s))+Smart.detail(s,u,sh);
        case 'sm-group':{
            const r=u.smart?.rules.find(x=>x.id===sh.id);
            return head(r?Smart.title(s,r):'—',I18n.t('msg_screen_time'))+Smart.detail(s,u,sh);
        }
        case 'all-apps':{
            const {day,apps,period}=ScreenInsights.range(s,u);
            return head(I18n.t('msg_tracked_apps'),day?V.dateLong(day):period)+apps.map(a=>`<button ${attr("sm-app",a.pkg)} class="list-row tracked-app${M.isExcluded(s,a.pkg)?" usage-excluded":""}">${V.usageIcon(a.pkg)}<span class="flex1">${E(M.appLabel(a.pkg,s))}<small class="meta">${M.fmtH(a.hours)}</small></span></button>`).join('');
        }
        case 'note':return head(I18n.t('msg_weekly_note'),I18n.t('msg_monthly_review'))+form('note',field(I18n.t('msg_week_of'),'week-date','date',sh.week)+`<label class="field">${I18n.t('msg_your_note')}<textarea name="note">${E(sh.noteDraft??s.notes[sh.week]??'')}</textarea></label>`,I18n.t('msg_save_note'));
        case 'recoveries':return head(I18n.t('msg_recovery_copies'))+`<p class="small">${I18n.t('msg_export_data_saved_before_a_restore')}</p>`+archives.map(a=>`<div class="list-row"><span>${E(new Date(Number(a.time)).toLocaleString(I18n.locale,{dateStyle:'medium',timeStyle:'short',hourCycle:'h23'}))}</span>${link(I18n.t('msg_export'),'export-recovery',a.id,'page')}</div>`).join('');
        case 'archive-screen':return head(I18n.t('msg_earlier_screen_time_data'))+`<p class="small">${I18n.t('msg_these_measurements_stay_in_your_json_export')}</p>`+s.archivedScreen.slice().reverse().map(r=>`<div class="list-row"><span>${E(M.dateLabel(r.date))} · ${r.source==='android'?'Android':'manuel'}</span><b>${M.fmtH(r.value)}</b></div>`).join('');
        default:return '';
    }
}
return {head,content,field,form};
})();
