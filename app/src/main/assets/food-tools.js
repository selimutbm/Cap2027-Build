const FoodTools=(()=>{
'use strict';
const M=CapModel,N=Nutrition,V=CapViews,F=CapForms;
const {E,button,link,round}=V;
const norm=s=>String(s??'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase().trim();
const normalizeCode=s=>String(s??'').replace(/[\s-]/g,'');
function barcode(s){
 const code=normalizeCode(s);
 if(!/^(?:\d{8}|\d{12,14})$/.test(code))return false;
 let sum=0;
 for(let i=code.length-2,weight=3;i>=0;i--,weight=4-weight)sum+=Number(code[i])*weight;
 return (10-sum%10)%10===Number(code.at(-1));
}
function match(items,query){
 const words=norm(query).split(/\s+/).filter(Boolean);
 return items.filter(x=>words.every(w=>norm([I18n.food(x),x.name,x.brand,x.barcode].join(' ')).includes(w))).slice(0,16);
}
function product(p){
 if(!p||typeof p!=='object'||!barcode(p.code))return null;
 const n=p.nutriments||{};
 function value(key,max){
   if(n[key]==null||String(n[key]).trim()==='')return null;
   const v=Number(n[key]);return Number.isFinite(v)&&v>=0&&v<=max?v:null;
 }
 let kcal=value('energy-kcal_100g',1000);
 if(kcal===null){const kj=value('energy-kj_100g',4184);if(kj!==null)kcal=Math.round(kj/4.184);}
 const code=normalizeCode(p.code);
 return {barcode:code,name:String(p.product_name_fr||p.product_name||'').slice(0,100),brand:String(p.brands||'').slice(0,80),
    unit:/^(ml|cl|dl|l)$/i.test(p.product_quantity_unit)||/\d\s*(?:ml|cl|dl|l)\b/i.test(p.quantity||'')?'ml':'g',
    values:[kcal,...['proteins','carbohydrates','fat'].map(k=>value(k+'_100g',100))],source:'off'};
}
const measure=r=>r.unit==='portion'?'portion(s)':r.unit||'g';
const source=r=>r?.source==='off'&&barcode(r.barcode)?`<a href="https://world.openfoodfacts.org/product/${r.barcode}">Open Food Facts</a> · <a href="https://opendatacommons.org/licenses/odbl/1-0/">ODbL</a>`:'';
const lines=(n,date,meal)=>n.entries.filter(r=>r.date===date&&r.meal===meal);
function rowCopy(r,quantity){return {id:r.id,foodId:r.foodId??r.id,name:r.name,values:[...r.values],unit:r.unit,quantity};}
function favoriteDraft(n,u,sh){
 const existing=n.favorites.find(x=>x.id===sh.id);
 if(existing)return existing;
 if(sh.type==='food-fav-recipe'){
    const recipe=n.recipes.find(x=>x.id===sh.id);
    return {name:recipe.name,meal:I18n.base('msg_lunch'),rows:recipe.ingredients.map(i=>rowCopy(i,Math.max(.01,Math.round(i.quantity/recipe.portions*100)/100)))};
 }
 return {name:I18n.label(sh.id),meal:sh.id,rows:lines(n,u.foodDay,sh.id)};
}
function favoriteRows(n){
 return n.favorites.map(f=>`<div class="list-row"><span class="flex1"><strong>${E(f.name)}</strong><small class="meta">${f.rows.length} ${I18n.t('msg_items')} ${Math.round(N.sum(f.rows.map(N.totals))[0])} kcal</small></span>${round('pen',`${I18n.t('msg_adjust')} `+f.name,'food-fav-edit',f.id)}${round('plus',`${I18n.t('msg_add')} `+f.name+` ${I18n.t('msg_to_this_day')}`,'food-fav-add',f.id)}</div>`).join('');
}
function content(s,u,sh){
 const n=s.nutrition;
 if(sh.type==='food-find')return F.head(I18n.t('msg_find_food'))+
 `<label class="field">${I18n.t('msg_name_brand_or_barcode')}<input type="search" data-lookup maxlength="100" autocomplete="off" enterkeyhint="search"></label>`+
 '<div class="row">'+button(I18n.t('msg_search_online'),'food-online')+button(I18n.t('msg_scan'),'food-scan')+'</div><div data-matches></div><p class="small" role="status" data-lookup-status></p><div data-products></div>'+link(I18n.t('msg_enter_label_details'),'food-label');
 if(sh.type==='food-favorites')return F.head(I18n.t('msg_favorite_meals'))+(favoriteRows(n)||`<p class="small">${I18n.t('msg_tap_the_star_next_to_a_meal_in_your_log_to_s')}</p>`);
 if(sh.type.startsWith('food-fav-')){
    const draft=favoriteDraft(n,u,sh),f=sh.type==='food-fav-edit',rows=draft.rows;
    return F.head(f?I18n.t('msg_edit_favorite'):I18n.t('msg_save_meal'))+F.form(sh.type,
        F.field(I18n.t('msg_favorite_name'),'name','text',draft.name,'maxlength="100" required')+
        `<label class="field">${I18n.t('msg_meal')}<select name="meal">`+[I18n.base('msg_breakfast'),I18n.base('msg_lunch'),I18n.base('msg_dinner'),I18n.base('msg_snack')].map(m=>`<option value="${m}" ${m===draft.meal?'selected':''}>${I18n.label(m)}</option>`).join('')+'</select></label>'+
        rows.map((r,i)=>F.field(I18n.food(r)+' ('+measure(r)+')','q'+i,'number',r.quantity,'min="0.01" max="100000" step="any" required')).join('')+
        (f?`<label class="field">${I18n.t('msg_apply_amounts')}<select name="mode"><option value="once">${I18n.t('msg_this_day_only')}</option><option value="save">${I18n.t('msg_update_saved_favorite')}</option></select></label>`:''),
        f?I18n.t('msg_apply'):I18n.t('msg_save_favorite'))+(f?button(I18n.t('msg_delete_favorite'),'food-fav-remove',sh.id,'danger'):'');
 }
 return '';
}
function install(api,choices){
 const {getState,getSheet,openSheet,closeSheet,mutate,draw,notice,error,confirmAction,unique,ui}=api;
 const field=()=>document.querySelector('[data-lookup]'),status=t=>{const el=document.querySelector('[data-lookup-status]');if(el)el.textContent=t;};

 let serial=0,items=[];
 function renderMatches(){
   if(!field())return;
   const q=field().value,n=getState().nutrition,hits=match(choices(n),q);
   document.querySelector('[data-matches]').innerHTML=V.sectionHead(I18n.t('msg_on_this_device'))+
      (hits.map(r=>button(I18n.food(r),'food-use',r.id)).join('')||`<p class="small">${I18n.t('msg_no_local_results')}</p>`);
 }
 function search(forceCode=false){
   if(!field())return;
   const q=field().value.trim(),digits=normalizeCode(q),isCode=forceCode||/^\d+$/.test(digits);
   if(isCode&&!barcode(digits)){status(I18n.t('msg_check_the_barcode_digits'));return;}
   if(!isCode&&q.length<2){status(I18n.t('msg_enter_at_least_two_characters'));return;}
   if(isCode){
      const f=getState().nutrition.foods.find(f=>f.barcode&&f.barcode.padStart(14,'0')===digits.padStart(14,'0'));
      if(f){openSheet({type:'food-entry',id:f.id});return;}
   }
   if(!window.AndroidBridge?.lookupFood){status(I18n.t('msg_online_search_is_available_in_the_android_ap'));return;}
   const sh=getSheet();sh.token='food_'+(++serial);sh.barcode=isCode?digits:'';
   status(I18n.t('msg_searching'));document.querySelector('[data-products]').replaceChildren();
   window.AndroidBridge.lookupFood(sh.token,isCode,isCode?digits:q);
 }
 window.capFoodResults=(token,result)=>{
   const sh=getSheet();if(sh?.type!=='food-find'||sh.token!==token)return;
   sh.token=null;
   if(result.error){status(result.error);return;}
   items=(result.items||[]).map(product).filter(Boolean);
   if(sh.barcode)items=items.filter(r=>r.barcode.padStart(14,'0')===sh.barcode.padStart(14,'0'));
   if(sh.barcode&&items.length===1){review(items[0]);return;}
   status(items.length?I18n.t('msg_open_food_facts_results'):I18n.t('msg_no_products_found_enter_the_label_details_in'));
   document.querySelector('[data-products]').innerHTML=items.map((r,i)=>button([r.name||r.barcode,r.brand].filter(Boolean).join(' · '),'food-review',String(i))).join('');
 };
 function review(p){
   const existing=p.barcode&&getState().nutrition.foods.find(x=>x.barcode&&x.barcode.padStart(14,'0')===p.barcode.padStart(14,'0'));
   if(existing){openSheet({type:'food-entry',id:existing.id});return;}
   openSheet({type:'food-custom',product:p,fromEntry:true});
 }
 window.capScanned=(code,reason)=>{
   if(getSheet()?.type!=='food-find'){
     if(!code)return;
     if(getSheet())return;
     api.go('nutrition');openSheet({type:'food-find'});
   }
   if(code){field().value=code;renderMatches();search(true);}
   else if(reason==='permission')status(I18n.t('msg_camera_access_denied_enter_the_code_or_allow'));
   else if(reason==='unavailable')status(I18n.t('msg_camera_unavailable_enter_the_barcode_instead'));
   else status(I18n.t('msg_scanner_closed_you_can_enter_the_barcode_man'));
 };
 function addRows(s,rows,meal){
   s.nutrition.entries.push(...rows.map(r=>({...rowCopy(r,r.quantity),id:unique('entry'),date:ui.foodDay,meal})));
 }
 function finish(message){closeSheet(true);draw();notice(message);}
 function handle(act,id){
   const n=getState().nutrition,sh=getSheet();
   switch(act){
   case 'food-find':openSheet({type:act});renderMatches();return true;
   case 'food-scan-direct':openSheet({type:'food-find'});renderMatches();
   // Direct scan and the search sheet share the same native result handler.
   case 'food-scan':if(window.AndroidBridge?.scanFood)window.AndroidBridge.scanFood();else status(I18n.t('msg_enter_the_digits_below_the_barcode'));return true;
   case 'food-online':search();return true;
   case 'food-review':if(items[Number(id)])review(items[Number(id)]);return true;
   case 'food-label':{const code=normalizeCode(field()?.value);review({barcode:barcode(code)?code:'',values:[]});return true;}
   case 'food-favorites':case 'food-fav-recipe':case 'food-fav-create':case 'food-fav-edit':openSheet({type:act,id});return true;
   case 'food-fav-add':{const f=n.favorites.find(x=>x.id===id);if(f&&mutate(s=>addRows(s,f.rows,f.meal)))finish(I18n.t('msg_meal_logged'));return true;}
   case 'food-fav-remove':confirmAction(I18n.t('msg_delete_favorite_supprimer_ce_fav'),I18n.t('msg_meals_already_logged_will_be_kept'),I18n.t('msg_delete'),()=>{
     if(mutate(s=>{s.nutrition.favorites=s.nutrition.favorites.filter(f=>f.id!==id);}))finish(I18n.t('msg_favorite_deleted'));
   });return true;
   default:return false;
   }
 }
 function submit(form){
   const sh=getSheet(),n=getState().nutrition,f=n.favorites.find(x=>x.id===sh.id),data=new FormData(form);
   const name=data.get('name').trim(),meal=data.get('meal');
   const rows=favoriteDraft(n,ui,sh).rows.map((r,i)=>rowCopy(r,Number(data.get('q'+i))));
   if(!name||!rows.length){error(I18n.t('msg_enter_a_name_and_at_least_one_food'));return;}
   const once=data.get('mode')==='once';
   if(mutate(s=>{
      if(once)addRows(s,rows,meal);
      else {
       const fav={id:f?.id||unique('favorite'),name,meal,rows};
       if(f)s.nutrition.favorites[s.nutrition.favorites.findIndex(x=>x.id===f.id)]=fav;
       else s.nutrition.favorites.push(fav);
      }
   }))finish(once?I18n.t('msg_meal_logged'):I18n.t('msg_favorite_saved'));
 }
 document.addEventListener('input',e=>{if(e.target.matches('[data-lookup]')){
    getSheet().token=null;items=[];document.querySelector('[data-products]').replaceChildren();status('');renderMatches();
 }});
 document.addEventListener('keydown',e=>{if(e.key==='Enter'&&e.target.matches('[data-lookup]')){e.preventDefault();search();}});
 return {handle,submit};
}
return {barcode,match,product,measure,source,content,install};
})();
