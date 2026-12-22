/* Quantities are grams for foods and portions for recipes. Journal entries keep
   their own nutrient snapshot so later edits never rewrite a previous meal. */
const Nutrition = (() => {
'use strict';
const labels=[I18n.base('msg_energy'),I18n.base('msg_protein'),I18n.base('msg_carbs'),I18n.base('msg_fat')];
const catalog=[
 ['173904',I18n.base('msg_rolled_oats_dry'),379,13.15,67.7,6.52],
 ['173944',I18n.base('msg_banana_raw'),89,1.09,22.84,.33],
 ['171284',I18n.base('msg_plain_whole_milk_yogurt'),61,3.47,4.66,3.25],
 ['172421',I18n.base('msg_cooked_lentils'),116,9.02,20.13,.38],
 ['169704',I18n.base('msg_cooked_brown_rice'),123,2.74,25.58,.97],
 ['171413',I18n.base('msg_olive_oil'),884,0,0,100]
].map(([id,name,...values])=>({id,name,values}));
const blank=()=>({profile:null,foods:[],recipes:[],entries:[],favorites:[]});
const scaled=(values,factor)=>values.map(n=>n*factor);
const sum=rows=>rows.reduce((v,row)=>v.map((n,i)=>n+row[i]),[0,0,0,0]);
const totals=row=>scaled(row.values,row.quantity/(row.unit==='portion'?1:100));
function targets(p){
 if(!p)return null;
 const adjustment={gain:1,loss:-1,maintain:0}[p.goal]*p.adjust;
 const energy=Math.round((10*p.weight+6.25*p.height-5*p.age+(p.sex==='m'?5:-161))*p.activity+adjustment);
 const kcal=p.manual[0]??energy;
 return [kcal,...[.20/4,.50/4,.30/9].map((f,i)=>p.manual[i+1]??Math.round(kcal*f))];
}
function recipe(name,ingredients,portions,id){
 return {name,id,ingredients,portions,unit:'portion',values:scaled(sum(ingredients.map(totals)),1/portions)};
}
function suggestions(n){
 const build=(id,name,pairs)=>recipe(name,pairs.map(([index,quantity])=>({...catalog[index],quantity,unit:'g'})),1,id);
 const choices=[build('oats',I18n.base('msg_banana_oat_bowl'),[[0,55],[1,100],[2,150]]),
 build('rice',I18n.base('msg_brown_rice_and_lentils'),[[4,140],[3,150],[5,8]]),
 build('porridge',I18n.base('msg_banana_oatmeal_with_water'),[[0,65],[1,120]])];
 const target=targets(n.profile)?.[0];
 return choices.filter(r=>n.profile?.diet!=='plant'||!r.ingredients.some(i=>i.id==='171284')).map(r=>{
   const multiplier=target?Math.max(.65,Math.min(1.8,target*.24/r.values[0])):1;
   return recipe(r.name,r.ingredients.map(i=>({...i,quantity:Math.round(i.quantity*multiplier)})),1,r.id);
 });
}
const finite=(n,min,max)=>typeof n==='number'&&Number.isFinite(n)&&n>=min&&n<=max;
const nutrients=v=>Array.isArray(v)&&v.length===4&&v.every(n=>finite(n,0,1e9));
const named=r=>r&&typeof r.name==='string'&&r.name.trim()&&typeof r.id==='string'&&r.id.length>0&&nutrients(r.values);
const validLine=r=>named(r)&&['g','ml','portion'].includes(r.unit)&&finite(r.quantity,.001,1e6);
function valid(n,validDay){
 if(!n||!['foods','recipes','entries','favorites'].every(k=>Array.isArray(n[k])&&new Set(n[k].map(r=>r?.id)).size===n[k].length))return false;
 const p=n.profile;
 if(p!==null&&(!p||!finite(p.age,19,78)||!finite(p.height,100,250)||!finite(p.weight,30,300)||!['m','f'].includes(p.sex)||
 !finite(p.activity,1,2.5)||!['gain','loss','maintain'].includes(p.goal)||!finite(p.adjust,0,500)||!['all','plant'].includes(p.diet)||
 !Array.isArray(p.manual)||p.manual.length!==4||!p.manual.every(v=>v===null||finite(v,1,10000))||targets(p)[0]<=0))return false;
 return n.favorites.every(f=>f&&typeof f.id==='string'&&typeof f.name==='string'&&f.name.trim()&&[I18n.base('msg_breakfast'),I18n.base('msg_lunch'),I18n.base('msg_dinner'),I18n.base('msg_snack')].includes(f.meal)&&Array.isArray(f.rows)&&f.rows.length&&f.rows.every(validLine))&&
 n.foods.every(f=>named(f)&&(!f.unit||['g','ml'].includes(f.unit))&&(!f.barcode||typeof f.barcode==='string'&&/^\d{8,14}$/.test(f.barcode)))&&n.entries.every(r=>validLine(r)&&validDay(r.date))&&n.recipes.every(r=>named(r)&&finite(r.portions,.01,1000)&&Array.isArray(r.ingredients)&&r.ingredients.length&&r.ingredients.every(i=>validLine(i)&&i.unit!=='portion'));
}
return {get labels(){return labels.map(I18n.label)},catalog,blank,totals,sum,targets,recipe,suggestions,valid};
})();
