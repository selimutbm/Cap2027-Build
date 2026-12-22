const Reminders=(()=>{
'use strict';
const M=CapModel,V=CapViews,F=CapForms;
const names=()=>[I18n.t('msg_mon'),I18n.t('msg_tue'),I18n.t('msg_wed'),I18n.t('msg_thu'),I18n.t('msg_fri'),I18n.t('msg_sat'),I18n.t('msg_sun')];
function activities(s,canonical=false){
 return [...M.habitDefs.map(h=>['habit/'+h.id,canonical?I18n.canonical(h.title):h.title]),...s.goals.map(g=>['goal/'+g.id,canonical?g.title:I18n.goal(g).title])];
}
function content(s,sh,bridge){
 if(sh.type==='reminder-log'||sh.type==='reminder-info')return diagnostic(bridge,sh.type);
 if(sh.type==='reminders'){
 if(sh.diagnostic)return diagnostic(bridge);
 const allowed=bridge?.notificationsEnabled?.();
 return F.head(I18n.t('msg_reminders'))+(allowed?'':V.button(bridge?I18n.t('msg_allow_notifications'):I18n.t('msg_notifications_available_on_android'),'reminder-permission'))+
 s.reminders.map(r=>`<div class="list-row"><button class="flex1 align-start" ${V.attr('reminder-edit',r.id)}><strong>${V.E(I18n.reminder(s,r))}</strong><span class="meta">${r.time} · ${r.days.map(d=>names()[d-1]).join(' ')}${r.weeks===2?` ${I18n.t('msg_every_other_week')}`:''}</span></button><button class="toggle" role="switch" aria-checked="${r.enabled}" aria-label="${V.E(I18n.reminder(s,r))}" ${V.attr('reminder-toggle',r.id)}>${r.enabled?I18n.t('msg_on_active'):I18n.t('msg_off')}</button></div>`).join('')+
 V.button(I18n.t('msg_create_reminder'),'reminder-edit','','secondary','plus')+(bridge?V.button(I18n.t('msg_notification_diagnostics'),'reminder-diagnostic','','secondary','info'):'');
 }
 const r=s.reminders.find(r=>r.id===sh.id)||{days:[1,2,3,4,5],time:'18:00',weeks:1};
 return F.head(I18n.t('msg_edit_reminder'))+F.form('reminder-edit',
 (
 `<label class="field">${I18n.t('msg_activity')}<select name="target">${activities(s).map(([key,title])=>`<option value="${V.E(key)}" ${key===r.target?'selected':''}>${V.E(title)}</option>`).join('')}</select></label>`+
 F.field(I18n.t('msg_local_time'),'time','time',r.time,'required')+
 `<fieldset><legend>${I18n.t('msg_days_jours')}</legend><div class="weekday-options">`+names().map((d,i)=>`<label><input type="checkbox" name="weekday" value="${i+1}" ${r.days.includes(i+1)?'checked':''}>${d}</label>`).join('')+'</div></fieldset>'+
 `<label class="field">${I18n.t('msg_frequency')}<select name="weeks"><option value="1">${I18n.t('msg_weekly')}</option><option value="2" ${r.weeks===2?'selected':''}>${I18n.t('msg_every_other_week_une_semaine_sur_')}</option></select></label>`),I18n.t('msg_save'))+(sh.id?V.button(I18n.t('msg_delete_reminder_supprimer_le_rap'),'reminder-delete',sh.id,'danger'):'');
}
function diagnostic(bridge,type){
 const d=JSON.parse(bridge?.reminderDiagnostics?.()||'{}');
 const date=t=>t?new Intl.DateTimeFormat(I18n.locale,{day:'numeric',month:'short',hourCycle:'h23',hour:'2-digit',minute:'2-digit'}).format(t):'—';
 const row=(name,value)=>`<div class="list-row"><span>${V.E(name)}</span><strong>${V.E(value)}</strong></div>`;
 if(type==='reminder-log')return F.head(I18n.t('msg_local_history'))+(d.events||[]).slice().reverse().map(e=>row(date(e.time),e.label)).join('');
 if(type==='reminder-info')return F.head(I18n.t('msg_battery_optimization'))+`<p>${I18n.t('msg_check_samsung_s_sleeping_apps_list_on_your_p')}</p>`;
 const levels=[I18n.t('msg_blocked'),I18n.t('msg_minimum'),I18n.t('msg_low'),I18n.t('msg_default'),I18n.t('msg_high_haute'),I18n.t('msg_maximum')];
 const settings=(label,page)=>V.link(label,'reminder-settings',page);
 return F.head(I18n.t('msg_notification_diagnostics'))+
 row(I18n.t('msg_notifications'),d.permission&&d.appEnabled?I18n.t('msg_allowed'):I18n.t('msg_blocked_bloquees'))+
 row(I18n.t('msg_exact_alarms'),d.exact?I18n.t('msg_allowed'):I18n.t('msg_access_off'))+
 row(I18n.t('msg_channel'),levels[d.importance]||I18n.t('msg_unavailable'))+
 row(I18n.t('msg_battery'),d.exempt?I18n.t('msg_unrestricted'):I18n.t('msg_optimized'))+
 (d.powerSave?row(I18n.t('msg_battery_saver'),I18n.t('msg_on_activee')):'')+
 row(I18n.t('msg_next_reminder'),d.next?d.nextTitle+' · '+date(d.next):I18n.t('msg_none'))+
 (d.next?row(I18n.t('msg_schedule'),d.mode):'')+row(I18n.t('msg_last_triggered'),date(d.trigger))+
 row(I18n.t('msg_last_sent'),date(d.sent))+row(I18n.t('msg_last_error'),d.error?date(d.errorTime)+' · '+d.error:I18n.t('msg_none_aucune'))+
 V.button(I18n.t('msg_test_notification'),'reminder-test','now')+V.button(I18n.t('msg_test_in_60s'),'reminder-test','later')+
 V.sectionHead(I18n.t('msg_android_settings'),V.round('info',I18n.t('msg_battery_optimization'),'reminder-info','',true))+
 '<div class="stack">'+settings(I18n.t('msg_notifications'),'notifications')+settings(I18n.t('msg_reminder_channel'),'channel')+
 settings(I18n.t('msg_battery_optimization'),'battery')+'</div>'+
 (d.events?.length?V.link(I18n.t('msg_local_history'),'reminder-log','','clock'):'')+
 (!d.exact?settings(I18n.t('msg_allow_exact_alarms'),'exact'):'')+
 V.button(I18n.t('msg_refresh'),'reminder-diagnostic')+V.button(I18n.t('msg_back_to_reminders'),'reminders');
}
function valid(rows){
 return Array.isArray(rows)&&new Set(rows.map(r=>r?.id)).size===rows.length&&rows.every(r=>r&&typeof r.id==='string'&&typeof r.title==='string'&&typeof r.target==='string'&&/^(habit|goal)\/.+/.test(r.target)&&typeof r.enabled==='boolean'&&/^(?:[01]\d|2[0-3]):[0-5]\d$/.test(r.time)&&[1,2].includes(r.weeks)&&M.validDay(r.anchor)&&Array.isArray(r.days)&&r.days.length&&r.days.every(d=>Number.isInteger(d)&&d>=1&&d<=7));
}
return {content,activities,valid};
})();
