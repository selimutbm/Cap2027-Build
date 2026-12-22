const NutritionUI = (() => {
'use strict';
const N=Nutrition,M=CapModel,V=CapViews,F=CapForms,{E,link,button,round,sectionHead}=V;
const units=['kcal','g','g','g'];
function recentEntries(entries){
 const seen=new Set(),recent=[];
 for(let i=entries.length-1;i>=0&&recent.length<6;i--){
   const row=entries[i];
   if(!seen.has(row.name)){seen.add(row.name);recent.push(row);}
 }
 return recent;
}
const mealTypes=[I18n.base('msg_breakfast'),I18n.base('msg_lunch'),I18n.base('msg_dinner'),I18n.base('msg_snack')];
const display=n=>Math.round(n).toLocaleString(I18n.locale);
const option=(value,text,selected)=>`<option value="${E(value)}" ${String(value)===String(selected)?'selected':''}>${E(text)}</option>`;
const select=(label,name,choices,value)=>`<label class="field">${E(label)}<select name="${name}">${choices.map(([k,v])=>option(k,v,value)).join('')}</select></label>`;
const num=(label,name,value,min,max,required=true)=>F.field(label,name,'number',value,`min="${min}" max="${max}" step="any" ${required?'required':''}`);
const foods=n=>[...N.catalog,...n.foods];
function choices(n){
 return [...foods(n).map(f=>({...f,unit:f.unit||'g'})),...n.recipes,...N.suggestions(n)];
}
function page(s,u){
 return `<div class="title-row"><h1>${I18n.t('msg_nutrition')}</h1>${round('gear',I18n.t('msg_nutrition_profile_and_targets'),'food-profile')}</div>
 <div class="date-pager nutrition-pager" aria-label="${I18n.t('msg_nutrition_log')}"></div>`;
}
function dayPage(s,date){
 const n=s.nutrition,rows=n.entries.filter(e=>e.date===date),v=N.sum(rows.map(N.totals)),t=N.targets(n.profile);
 const target=i=>(t?' / '+display(t[i]):'')+' '+units[i];
 const progress=i=>t?V.rail(100*v[i]/t[i],'var(--nutrient)','food-'+date+'-'+i):'';
 const day=V.cap(V.weekday(date));
 return `<div class="between">${round('left',I18n.t('msg_previous_day'),'food-day','-1',true)}<label class="food-date">${E(day)}<input type="date" aria-label="${I18n.t('msg_log_date')}" value="${date}" max="${M.today()}" data-food-date></label>${round('right',I18n.t('msg_next_day'),'food-day','1',true,date>=M.today())}</div>
 <div class="reading-head" data-nutrient="0"><span class="meta">${I18n.t('msg_energy')}</span><div class="big">${display(v[0])}<span class="unit">${target(0)}</span></div>${t?progress(0):link(I18n.t('msg_set_my_targets'),'food-profile')}</div>
 <div class="macros">${[1,2,3].map(i=>`<div data-nutrient="${i}"><span class="meta">${N.labels[i]}</span><b>${display(v[i])}<span>${target(i)}</span></b>${progress(i)}</div>`).join('')}</div>
 ${sectionHead(I18n.t('msg_log'),'<div class="row">'+round('barcode',I18n.t('msg_scan_a_product'),'food-scan-direct')+button(I18n.t('msg_add'),'food-entry','','secondary','plus')+'</div>')}
 ${rows.length?mealTypes.map(m=>{const group=rows.filter(r=>(r.meal||I18n.base('msg_snack'))===m);return group.length?`<div class="between"><p class="kicker group-title">${I18n.label(m)}</p>${round('star',I18n.t('msg_save_meal_to_favorites'),'food-fav-create',m,true)}</div>`+group.map(r=>`<button class="list-row" ${V.attr('food-edit',r.id)}><span>${E(I18n.food(r))}<small class="meta">${M.fmt(r.quantity)} ${r.unit==='portion'?(r.quantity>1?'portions':'portion'):r.unit}</small></span><b>${display(N.totals(r)[0])} kcal</b></button>`).join(''):'';}).join(''):`<p class="small">${I18n.t('msg_no_meals_logged_today')}</p>`}
 ${n.favorites.length?'<div class="quick-favorites">'+n.favorites.slice(0,3).map(f=>button(f.name,'food-fav-add',f.id,'secondary','plus')).join('')+'</div>':''}
 <div class="section-head">${link(I18n.t('msg_favorites'),'food-favorites','','star')}${link(I18n.t('msg_my_recipes'),'food-library')}${link(I18n.t('msg_suggestions'),'food-ideas')}</div>`;
}
function ingredient(n,item){
 return `<div class="ingredient">${select(I18n.t('msg_ingredient'),'ingredient',foods(n).map(f=>[f.id,I18n.food(f)]),item?.id)}${num(I18n.t('msg_amount_quantite')+(item?.unit||'g')+')','grams',item?.quantity??100,.01,100000)}${round('minus',I18n.t('msg_remove_ingredient'),'food-ingredient-remove')}</div>`;
}
function content(s,u,sh){
 const n=s.nutrition;
 if(sh.type==='food-find'||sh.type.startsWith('food-fav'))return FoodTools.content(s,u,sh);
 switch(sh.type){
 case 'food-profile':{
 const p=n.profile||{},man=p.manual||[];
 return F.head(I18n.t('msg_nutrition_profile'))+F.form('food-profile',
 '<div class="field-grid">'+num(I18n.t('msg_age_years'),'age',p.age??'',19,78)+num(I18n.t('msg_height_cm'),'height',p.height??'',100,250)+num(I18n.t('msg_weight_kg'),'weight',p.weight??M.latest(s.weight)??'',30,300)+select(I18n.t('msg_sex_for_calculation'),'sex',[['',I18n.t('msg_select')],['f',I18n.t('msg_female')],['m',I18n.t('msg_male')]],p.sex)+'</div>'+
 select(I18n.t('msg_activity_level'),'activity',[[1.2,I18n.t('msg_sedentary')],[1.375,I18n.t('msg_light')],[1.55,I18n.t('msg_moderate')],[1.725,I18n.t('msg_high')],[1.9,I18n.t('msg_very_high')]],p.activity??1.2)+
 select(I18n.t('msg_goal'),'goal',[['maintain',I18n.t('msg_maintain_weight')],['gain',I18n.t('msg_gain_weight')],['loss',I18n.t('msg_lose_weight')]],p.goal)+
 num(I18n.t('msg_adjustment_kcal_day'),'adjust',p.adjust??250,0,500)+select(I18n.t('msg_suggested_meals'),'diet',[['all',I18n.t('msg_all_suggestions')],['plant',I18n.t('msg_vegan')]],p.diet)+
 sectionHead(I18n.t('msg_custom_targets'),round('info',I18n.t('msg_method_and_sources'),'nutrition-info','',true))+
 '<div class="field-grid">'+N.labels.map((label,i)=>F.field(label+' ('+units[i]+')','manual'+i,'number',man[i]??'',
     'min="1" max="10000" step="any" placeholder="'+I18n.t('msg_auto_target')+'"')).join('')+'</div>',I18n.t('msg_save'));
 }
 case 'nutrition-info':return F.head(I18n.t('msg_method_and_sources'))+`<p>${I18n.t('msg_for_adults_aged_1978_resting_energy_10_kg_6')}</p><p>${I18n.t('msg_default_split_is_20_protein_50_carbs_and_30')}</p><a href="https://pubmed.ncbi.nlm.nih.gov/2305711/">Mifflin et al., 1990</a> · <a href="https://www.ncbi.nlm.nih.gov/books/NBK610329/">National Academies, AMDR</a>`;
 case 'food-library':return F.head(I18n.t('msg_my_recipes'))+button(I18n.t('msg_create_recipe'),'food-recipe','','secondary','plus')+n.recipes.map(r=>`<div class="list-row"><span>${E(I18n.food(r))}<small class="meta">${display(r.values[0])} ${I18n.t('msg_kcal_serving')}</small></span>${round('star',`${I18n.t('msg_add_mettre')} `+r.name+` ${I18n.t('msg_to_favorites')}`,'food-fav-recipe',r.id)}${round('pen',`${I18n.t('msg_edit')} `+r.name,'food-recipe',r.id)}${round('plus',`${I18n.t('msg_add')} `+I18n.food(r),'food-use',r.id)}</div>`).join('')+sectionHead(I18n.t('msg_my_foods'),link(I18n.t('msg_create'),'food-custom'))+n.foods.map(r=>button(r.name,'food-custom',r.id)).join('');
 case 'food-ideas':return F.head(I18n.t('msg_meal_ideas'))+`<p class="small">${I18n.t('msg_suggestions_exclude_fish_check_labels_for_po')}</p>`+N.suggestions(n).map(r=>`<div class="list-row"><div><strong>${E(I18n.food(r))}</strong><span class="meta">${r.ingredients.map(i=>E(I18n.food(i))+' '+i.quantity+' g').join(' · ')}</span><small>≈ ${display(r.values[0])} kcal · ${display(r.values[1])} ${I18n.t('msg_g_protein')}</small></div>${round('plus',`${I18n.t('msg_save')} `+I18n.food(r),'food-use',r.id)}</div>`).join('');
 case 'food-custom':{
 const f=n.foods.find(x=>x.id===sh.id)||sh.product;
 return F.head(sh.product?I18n.t('msg_check_label'):f?I18n.t('msg_edit_food'):I18n.t('msg_custom_food'))+F.form(sh.type,F.field(I18n.t('msg_product_name'),'name','text',f?.name,'required maxlength="100"')+select(I18n.t('msg_label_values_per'),'basis',[['g','100 g'],['ml','100 ml']],f?.unit||'g')+(f?.barcode?'<p class="small">'+E(f.barcode)+' '+E(f.brand||'')+' '+FoodTools.source(f)+'</p>':'')+`<p class="small">${I18n.t('msg_check_the_values_and_fill_in_missing_fields')}</p><div class="field-grid">`+N.labels.map((l,i)=>num(l+' ('+units[i]+')','v'+i,f?.values?.[i]??'',0,i?100:1000)).join('')+'</div>',I18n.t('msg_save'));}
 case 'food-recipe':{
 const r=n.recipes.find(x=>x.id===sh.id);
 return F.head(r?I18n.t('msg_edit_recipe'):I18n.t('msg_new_recipe'))+F.form(sh.type,F.field(I18n.t('msg_name'),'name','text',r?.name,'required maxlength="100"')+
 num(I18n.t('msg_servings'),'portions',r?.portions??1,.01,1000)+'<div data-ingredients>'+ (r?.ingredients||[null]).map(i=>ingredient(n,i)).join('')+'</div>'+link(I18n.t('msg_add_ingredient'),'food-ingredient','','plus'),I18n.t('msg_save'))+(r?button(I18n.t('msg_delete_recipe'),'food-delete',r.id,'danger'):'');}
 case 'food-entry':{
 const entry=n.entries.find(x=>x.id===sh.edit),recent=recentEntries(n.entries);
 const opts=choices(n),selected=entry||sh.recent||opts.find(i=>i.id===sh.id)||opts[0];
 const custom=!!(entry||sh.recent);
 return F.head(entry?I18n.t('msg_edit_entry'):I18n.t('msg_add_to_log'),V.dateLong(u.foodDay))+(entry?'':button(I18n.t('msg_search_or_scan'),'food-find','','secondary','plus'))+F.form(sh.type,
 select(I18n.t('msg_food_or_recipe'),'item',[...(custom?[['snapshot',I18n.food(selected)]]:[]),...opts.map(x=>[x.id,I18n.food(x)])],custom?'snapshot':selected.id)+
 num(selected.unit==='portion'?I18n.t('msg_servings_nombre_de_portio'):I18n.t('msg_amount_quantite')+selected.unit+')','quantity',selected.quantity??(selected.unit==='portion'?1:100),.01,100000)+
 select(I18n.t('msg_meal'),'meal',mealTypes.map(m=>[m,I18n.label(m)]),selected.meal||mealTypes[0])+'<div class="small" data-food-info></div>',entry?I18n.t('msg_save'):I18n.t('msg_add'))+
 (entry?button(I18n.t('msg_delete_entry'),'food-delete',entry.id,'danger'):link(I18n.t('msg_add_a_new_food'),'food-custom'))+
 (!entry&&recent.length?sectionHead(I18n.t('msg_recent'))+recent.map(r=>button(I18n.food(r),'food-recent',r.id)).join(''):'');}
 }
 return '';
}
function install(api){
 const {getState,getSheet,ui,openSheet,closeSheet,mutate,draw,notice,error,confirmAction,unique}=api;
 const extra=FoodTools.install(api,choices);
 const selected=(n,sh,form)=>form.elements.namedItem('item').value==='snapshot'?(sh.recent||n.entries.find(x=>x.id===sh.edit)):choices(n).find(x=>x.id===form.elements.namedItem('item').value);
 function refresh(form,reset=false){
 if(form?.dataset.form!=='food-entry')return;
 const item=selected(getState().nutrition,getSheet(),form);if(!item)return;
 const q=form.elements.quantity;
 q.parentNode.firstChild.textContent=item.unit==='portion'?I18n.t('msg_servings_nombre_de_portio'):I18n.t('msg_amount_quantite')+item.unit+')';
 if(reset)q.value=item.unit==='portion'?1:100;
 const source=N.catalog.find(f=>f.id===item.id);
 form.querySelector('[data-food-info]').innerHTML='≈ '+display(N.totals({...item,quantity:Number(q.value)||0})[0])+' kcal'+(source?' · <a href="https://fdc.nal.usda.gov/food-details/'+source.id+'/nutrients">USDA FoodData Central</a>':FoodTools.source(item));
 }
 function handle(act,id,node){
 const n=getState().nutrition,sh=getSheet();
 if(sh?.dirty&&['food-custom','food-recent','food-find'].includes(act)){
   confirmAction(I18n.t('msg_leave_without_saving'),I18n.t('msg_your_draft_will_be_lost_la_saisie_en_cou'),I18n.t('msg_discard'),()=>{
     if(act==='food-find')extra.handle(act,id);
     else if(act==='food-custom')openSheet({type:act,id,fromEntry:true});
     else openSheet({type:'food-entry',recent:n.entries.find(r=>r.id===id)});
   });return;
 }
 if(extra.handle(act,id))return;
 switch(act){
 case 'food-edit':openSheet({type:'food-entry',edit:id});break;
 case 'food-use':openSheet({type:'food-entry',id});break;
 case 'food-recent':openSheet({type:'food-entry',recent:n.entries.find(r=>r.id===id)});break;
 case 'food-ingredient':document.querySelector('[data-ingredients]').insertAdjacentHTML('beforeend',ingredient(n));sh.dirty=true;break;
 case 'food-ingredient-remove':node.closest('.ingredient').remove();sh.dirty=true;break;
 case 'food-delete':{const key=sh.type==='food-entry'?'entries':'recipes';confirmAction(I18n.t('msg_delete_this_item'),'',I18n.t('msg_delete'),()=>{if(mutate(s=>{s.nutrition[key]=s.nutrition[key].filter(r=>r.id!==id);})){closeSheet(true);draw();}});break;}
 case 'food-custom':openSheet({type:act,id,fromEntry:sh?.type==='food-entry'});break;
 default:openSheet({type:act,id});
 }
 }
 function submit(form){
 if(!form.reportValidity())return;
 if(form.dataset.form.startsWith('food-fav')){extra.submit(form);return;}
 const data=new FormData(form),get=k=>data.get(k),num=k=>Number(get(k)),sh=getSheet(),n=getState().nutrition;
 let key,row;
 switch(sh.type){
 case 'food-profile':row={age:num('age'),height:num('height'),weight:num('weight'),sex:get('sex'),activity:num('activity'),goal:get('goal'),adjust:num('adjust'),diet:get('diet'),manual:N.labels.map((_,i)=>get('manual'+i)===''?null:num('manual'+i))};key='profile';break;
 case 'food-custom':row={...(n.foods.find(f=>f.id===sh.id)||sh.product||{}),unit:get('basis'),id:sh.id||unique('food'),name:get('name').trim(),values:N.labels.map((_,i)=>num('v'+i))};key='foods';break;
 case 'food-recipe':{const items=[...form.querySelectorAll('.ingredient')].map(el=>({...foods(n).find(f=>f.id===el.querySelector('select').value),unit:foods(n).find(f=>f.id===el.querySelector('select').value)?.unit||'g',quantity:Number(el.querySelector('input').value)}));row=N.recipe(get('name').trim(),items,num('portions'),sh.id||unique('recipe'));key='recipes';break;}
 case 'food-entry':{const item=selected(n,sh,form);row={id:sh.edit||unique('entry'),name:item.name,foodId:item.foodId??item.id,values:[...item.values],unit:item.unit,date:ui.foodDay,quantity:num('quantity'),meal:get('meal')};key='entries';break;}
 }
 if(mutate(s=>{
 const next=s.nutrition;
 if(key==='profile')next.profile=row;else{const i=next[key].findIndex(x=>x.id===row.id);if(i<0)next[key].push(row);else next[key][i]=row;}
 if(!N.valid(next,M.validDay)){error(I18n.t('msg_check_the_name_ingredients_and_values'));return false;}
 })){if(sh.fromEntry)openSheet({type:'food-entry',id:row.id});else closeSheet(true);draw();notice(I18n.t('msg_saved'));}
 }
 document.addEventListener('change',e=>{
 if(e.target.matches('.ingredient select')){const f=foods(getState().nutrition).find(x=>x.id===e.target.value);e.target.closest('.ingredient').querySelector('input').parentNode.firstChild.textContent=I18n.t('msg_amount_quantite')+(f?.unit||'g')+')';}
 });
 return {handle,submit,refresh};
}
return {page,dayPage,content,install};
})();
