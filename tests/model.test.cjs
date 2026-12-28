const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const sources = path.join(__dirname, '../app/src/main/assets');
const ctx = vm.createContext({Intl, Date});
for (const file of ['i18n-fr.js','i18n-en.js','i18n.js','nutrition.js','model.js','charts.js','analysis.js','analysis-ui.js','views.js','forms.js','food-tools.js','nutrition-ui.js','reminders.js','screen-insights.js','smart.js']) vm.runInContext(fs.readFileSync(path.join(sources,file),'utf8'),ctx);
const M = vm.runInContext('CapModel',ctx);
const C = vm.runInContext('CapCharts',ctx);
const plain = x=>JSON.parse(JSON.stringify(x));
test('current JSON preserves extensions, existing dated checks, notes, books and all histories',()=>{
    const original=plain(M.fresh()); original.serialTag={future:42}; original.notes['2026-11-16']='à garder';
    original.weight=[];original.books=[{title:'Test',date:'2026-05-11'}];original.habits={'2026-11-16':{gym:4}};
    original.checks.projectc={projectc_step_0:false,projectc_step_2:true};original.milestoneDone.projectc={projectc_step_2:'2026-11-17'};
    assert.deepEqual(plain(M.upgrade(original)),original);
    assert.throws(()=>M.upgrade({version:99}));assert.throws(()=>M.upgrade({version:2,weight:'invalid'}));
});
test('v1 migrates indexed milestones to stable ids and keeps dated records',()=>{
    const v={version:1,weight:[{date:'2026-11-17',value:55}],screen:[],checks:{projectc:{0:true,2:true}},
        books:[{title:'A'}],trips:[{title:'B'}],habits:{'2026-11-16':{gym:4}},notes:{'2026-11-16':'note'}};
    const s=M.upgrade(v);assert(s.checks.projectc.projectc_step_2);assert.equal(s.books[0].title,'A');
    const g=s.goals.find(g=>g.id==='projectc');g.milestones.reverse();const again=M.upgrade(s);
    assert(again.checks.projectc.projectc_step_2);assert.equal(M.doneSteps(again,g),2);assert.equal(M.weekly(s,'gym','2026-11-17'),4);
});
test('old usage algorithm is archived without changing manual records or the active average',()=>{
    const s=plain(M.fresh());s.screenAlgoVersion=2;s.screen=[{date:'2026-11-16',value:10,source:'android'},{date:'2026-11-17',value:4,source:'manual'}];
    const n=M.upgrade(s);assert.deepEqual(plain(n.archivedScreen),[s.screen[0]]);assert.deepEqual(plain(n.screen),[s.screen[1]]);
    assert.deepEqual(plain(M.upgrade(n).archivedScreen),[s.screen[0]]);
});
test('rolling averages use seven calendar days; zero, one, sparse and numerous measurements',()=>{
    const rows=[{date:'2026-11-01',value:90},{date:'2026-11-10',value:70},{date:'2026-11-16',value:74}];
    assert.equal(M.weightAvg({weight:rows},'2026-11-16'),72);assert.equal(M.weightAvg({weight:rows},'2026-11-25'),null);
    const points=C.weightSeries(rows);assert.equal(points[2].avg,72);assert.equal(points[2].count,2);
    for(const mode of ['7','30','90','goal']){
        const g=C.weightWindow(points,mode,'2026-11-17',80,'2027-10-31');assert(C.weightSVG(g,true).includes('Inspecter'));
        assert(!C.weightSVG(g,true).includes('NaN'));
    }
    const one=C.weightWindow(C.weightSeries([rows[1]]),'30','2026-11-17',80,'2027-10-31');
    assert.equal(one.points.length,1);assert(!C.weightSVG(one,false).includes('stroke-dasharray="2 5"'));
    assert.equal(C.weightWindow([], '30','2026-11-17',80,'').points.length,0);
    const dense=Array.from({length:2600},(_,i)=>({date:M.plusDays('2020-01-01',i),value:55+Math.sin(i*.1)}));
    const long=C.weightWindow(C.weightSeries(dense),'goal','2027-03-01',80,'2027-12-31');
    assert(C.weightSVG(long,false).length<100000);assert.equal(long.points.length,2600);
});
test('weekly and monthly recaps preserve legacy totals across a month boundary',()=>{
    const s=M.fresh();s.habits={'2026-11-30':{gym:3}};s.habitDaily={'2026-11-30':{gym:1},'2026-12-01':{gym:1}};
    assert.equal(M.weekly(s,'gym','2026-12-01'),5);assert.equal(M.monthStats(s,'2026-11').habits.gym,4);
    assert.equal(M.monthStats(s,'2026-12').habits.gym,1);
});
test('app activity overlaps count once in the goal, while app details keep each duration',()=>{
    const s=M.fresh(),today=M.today(),d=M.plusDays(today,-1);
    const youtube='org.example.video',whatsapp='com.whatsapp',sampleplayer='example.sampleplayer',maps='com.google.android.apps.maps';
    const h=3600000;
    const payload={labels:{[sampleplayer]:'Sample Media'},days:[
        {date:d,partialStart:false,partialEnd:false,legacyMillis:5*h,buckets:[
            {packages:[youtube],millis:h},
            {packages:[sampleplayer,maps],millis:h},
            {packages:[youtube,whatsapp],millis:h},
            {packages:[sampleplayer,whatsapp],millis:h}
        ]},
        {date:today,legacyMillis:h,buckets:[{packages:[youtube],millis:h}]}
    ]};
    assert(M.mergeNative(s,payload));assert(!M.mergeNative(s,payload));
    assert.equal(M.filteredHours(s,payload.days[0]),3);
    assert.deepEqual(plain(M.appTotals(s,d,d).map(x=>x.hours)),[2,2,2,1]);
    assert.equal(M.appLabel(youtube,s),'Sample Video');
    assert.equal(M.mean(M.screenDays(s)),3);
    s.screenExclusions=s.screenExclusions.filter(id=>id!=='@sampleplayer');
    assert.equal(M.mean(M.screenDays(s)),4);
    assert.equal(M.progress(s,s.goals.find(g=>g.id==='screen')),100);
    assert.equal(M.upgrade(plain(s)).screenExclusions.includes('@sampleplayer'),false);
});
test('timed sync replaces stale app rows and leaves historical manual corrections in control',()=>{
    const s=M.fresh(),today=M.today(),d=M.plusDays(today,-1),older=M.plusDays(today,-2);
    s.screen=[{date:older,value:3.25,source:'manual'},{date:d,value:9,source:'android'}];
    s.appUsage=[{date:d,packageName:'com.whatsapp',hours:2}];
    s.screenOverrides[d]=2.5;
    const payload={labels:{},days:[{date:d,legacyMillis:3600000,buckets:[]}]};
    assert(M.mergeNative(s,payload));assert.equal(M.appTotals(s,d,d).length,0);
    assert.equal(M.screenRows(s).find(day=>day.date===d).value,2.5);
    assert.equal(M.screenRows(s).find(day=>day.date===older).value,3.25);
    delete s.screenOverrides[d];
    assert.equal(M.screenRows(s).find(day=>day.date===d).value,0);
});
test('upcoming requires a future first milestone and an absence of validated steps',()=>{
    const s=M.fresh(),g=s.goals.find(g=>g.id==='projectc');assert.equal(M.status(s,g),'En cours');
    g.milestones[0].due=M.plusDays(M.today(),5);assert.equal(M.status(s,g),'À venir');
    s.checks[g.id]={[g.milestones[1].id]:true};assert.equal(M.status(s,g),'En cours');
});

const N=vm.runInContext('Nutrition',ctx);
test('nutrition estimates, manual overrides and recorded recipe snapshots',()=>{
    const s=M.fresh(),n=s.nutrition;
    n.profile={age:25,weight:55,height:160,sex:'m',activity:1.55,goal:'gain',adjust:250,diet:'plant',manual:[null,null,null,null]};
    const energy=Math.round((550+6.25*160-125+5)*1.55+250);
    assert.equal(N.targets(n.profile)[0],energy);
    n.profile.manual=[2400,125,null,null];assert.deepEqual(plain(N.targets(n.profile)),[2400,125,300,80]);
    const sample=N.recipe('Banane', [{...N.catalog[1],quantity:200,unit:'g'}],2,'recipe1');
    n.recipes.push(sample);n.entries.push({id:'e',name:sample.name,date:'2026-11-25',values:[...sample.values],unit:'portion',quantity:1.5});
    assert.equal(N.totals(n.entries[0])[0],133.5);n.recipes.length=0;
    assert.deepEqual(plain(M.upgrade(plain(s)).nutrition),plain(n));
    assert(N.suggestions(n).every(r=>r.ingredients.every(i=>i.id!=='171284')));
    n.entries[0].quantity=-1;assert.throws(()=>M.upgrade(s));
});
test('fifteen-day recommendations exclude selected packages and deduplicate categories',()=>{
    const s=M.fresh(),insights=vm.runInContext('ScreenInsights',ctx);
    s.usageCategories={a:4,b:4};
    for(const date of ['2026-10-31','2026-11-23','2026-11-25']){
        s.usageDays[date]={date,legacyMillis:120000,buckets:[{packages:['a','b','com.google.android.apps.maps'],millis:120000}]};
    }
    const result=insights.analyze(s,'2026-11-25');assert.equal(result.days,1);
    assert.deepEqual(plain(result.groups),[['Social',120000]]);assert.deepEqual(plain(result.apps),[['a',120000],['b',120000]]);
});
test('legacy exports gain reversible defaults and malformed reminder schedules are rejected',()=>{
    const s=M.fresh();delete s.theme;delete s.nutrition;delete s.reminders;
    const migrated=M.upgrade(s);assert.equal(migrated.theme,'system');assert.deepEqual(plain(migrated.nutrition),plain(N.blank()));
    migrated.reminders=[{id:'a',title:'Lecture',target:'habit/reading',time:'26:05',days:[1],anchor:'2026-11-23',weeks:1,enabled:true}];
    assert.throws(()=>M.upgrade(migrated));
});

const Food=vm.runInContext('FoodTools',ctx);
test('EAN/UPC, accent-insensitive search, incomplete labels and liquid quantities',()=>{
    assert(Food.barcode('3017620422003'));assert(!Food.barcode('3017620422004'));
    assert(Food.barcode('036000291452'));assert(Food.barcode('96385074'));assert(!Food.barcode('123'));
    assert.equal(Food.match([{name:'Crème',brand:'Ferme'}],'fer creme').length,1);
    const p=Food.product({code:'3017620422003',quantity:'330 ml',nutriments:{'energy-kj_100g':418.4,proteins_100g:0,carbohydrates_100g:null,fat_100g:''}});
    assert.deepEqual(plain(p.values),[100,0,null,null]);assert.equal(p.unit,'ml');
    assert.equal(N.totals({unit:'ml',quantity:250,values:[40,2,3,1]})[0],100);
});
test('favorites migrate on import and retain independent ingredient snapshots',()=>{
    const old=M.fresh();delete old.nutrition.favorites;
    const s=M.upgrade(old);assert.deepEqual(plain(s.nutrition.favorites),[]);
    s.nutrition.favorites.push({id:'fav',name:'Matin',meal:'Petit-déjeuner',rows:[{id:'a',name:'Lait',values:[60,3,5,3],unit:'ml',quantity:120}]});
    assert.deepEqual(plain(M.upgrade(plain(s)).nutrition),plain(s.nutrition));
    s.nutrition.favorites[0].rows[0].quantity=-1;assert.throws(()=>M.upgrade(s));
});

const A=vm.runInContext('GoalAnalysis',ctx);
const V=vm.runInContext('CapViews',ctx);
const baseDate='2027-05-31';
function report(s,id,day=baseDate){return A.get(M.clone(s),id,day);}
test('milestone ring covers zero, one, many and reordered nonconsecutive checks',()=>{
    const s=M.fresh(),g=s.goals.find(g=>g.kind==='steps');
    g.milestones=Array.from({length:42},(_,i)=>({id:'s'+i,text:'étape '+i}));
    for(const n of [0,1,20,42]){
        s.checks[g.id]=Object.fromEntries(g.milestones.slice(42-n).map(m=>[m.id,true]));
        const svg=V.stepsRail(g,s);
        assert.equal((svg.match(/<circle/g)||[]).length,42);assert.equal((svg.match(/class="on"/g)||[]).length,n);
        assert.equal(svg.includes('<path'),n===42);
    }
    g.milestones=[];assert.equal(M.reached(s,g),false);assert.doesNotMatch(V.stepsRail(g,s),/NaN|Infinity/);
});
test('robust weight estimate, missing weeks, short or noisy series and deadline edits',()=>{
    const s=M.fresh(),g=s.goals.find(g=>g.id==='weight');
    g.startDate='2027-05-01';g.deadline='2027-08-15';s.weight=[];
    assert.equal(report(s,'weight').eta,null);
    s.weight=[{date:'2027-05-30',value:73}];assert.equal(report(s,'weight').fit,null);
    s.weight=Array.from({length:30},(_,i)=>({date:M.plusDays('2027-05-02',i),value:55+.05*i}));
    const r=report(s,'weight');assert.ok(Math.abs(r.weekRate-.35)<.015);assert.ok(r.eta>baseDate);assert.ok(r.required>0);
    const changed=M.clone(s);changed.goals[0].deadline='2027-12-31';
    assert.ok(report(changed,'weight').required<r.required);
    const unrelated=M.clone(s);unrelated.notes.foo='note';assert.equal(A.get(s,'weight',baseDate),A.get(unrelated,'weight',baseDate));
    s.weight.forEach(p=>p.value=55);assert.equal(report(s,'weight').eta,null);
    s.weight.at(-1).value=65;assert.equal(report(s,'weight').status,'Objectif atteint');
    assert.equal(report(s,'weight','2027-09-01').eta,null);
});
test('counter calendar, future starts, incomplete legacy logs and milestone deadlines',()=>{
    const s=M.fresh(),g={id:'custom',kind:'count',title:'Photos',startDate:'2027-06-01',deadline:'2027-12-15',target:10};
    s.goals.push(g);s.counts.custom=2;
    assert.equal(report(s,'custom').status,'Données insuffisantes');
    g.startDate='2027-05-01';assert.equal(report(s,'custom').status,'Dans les temps');assert.equal(report(s,'custom').eta,null);
    s.counts.custom=3;g.countDates=['2027-05-05','2027-05-10','2027-05-30'];assert.ok(report(s,'custom').eta>baseDate);
    s.counts.custom=12;assert.equal(report(s,'custom').left,0);assert.ok(M.reached(s,g));
    const m=s.goals.find(g=>g.id==='projectb');m.milestones[1].due='2027-05-01';m.milestones[0].due='2027-06-10';
    const steps=report(s,'projectb');assert.equal(steps.status,'En retard');assert.equal(steps.next.id,m.milestones[1].id);assert.equal(steps.soon.length,1);assert.equal(steps.eta,undefined);
});
test('screen analysis omits partial, unknown and missing days, attributes overlaps once',()=>{
    const s=M.fresh();s.screenExclusions=['@maps'];
    for(let i=1;i<=31;i++){
        const date=M.plusDays(baseDate,-i);s.usageDays[date]={date,partialStart:false,partialEnd:false,legacyMillis:6*3600000,buckets:[
            {millis:5*3600000,packages:['A','B']},{millis:3600000,packages:['com.google.android.apps.maps']}]};
    }
    let r=report(s,'screen');assert.equal(r.seven.n,7);assert.equal(r.month.n,30);assert.equal(r.seven.avg,5);assert.equal(r.change,0);
    assert.equal(r.month.excess,1);assert.equal(r.ranked.length,2);assert.equal(r.ranked[0][1],30*2.5*3600000);
    const day=i=>s.usageDays[M.plusDays(baseDate,-i)];
    day(1).partialStart=true;day(2).partialEnd=true;delete day(3).partialEnd;delete s.usageDays[M.plusDays(baseDate,-4)];
    r=report(s,'screen');assert.equal(r.seven.n,3);assert.equal(r.change,null);assert.equal(r.seven.avg,5);
    s.screenOverrides[M.plusDays(baseDate,-5)]=0;r=report(s,'screen');assert.equal(r.seven.ok,1);
});
test('habits use complete tracked weeks, dated targets and independent streaks',()=>{
    const s=M.fresh();const get=()=>A.get(M.clone(s),'gym',baseDate,true);
    assert.equal(get().four.n,0);
    s.habits={'2027-05-03':{gym:6},'2027-05-10':{gym:0},'2027-05-17':{gym:2},'2027-05-24':{gym:2},[baseDate]:{gym:10}};
    s.habitTargetHistory={gym:[{week:'2027-05-17',previous:3,target:2}]};s.habitTargets.gym=2;
    let r=get();assert.equal(r.four.rate,75);assert.equal(r.twelve.n,4);assert.equal(r.four.avg,2.5);assert.equal(r.streak,2);assert.equal(r.best,2);assert.equal(r.current,10);
    assert.deepEqual(plain(M.upgrade(s).habitTargetHistory),plain(s.habitTargetHistory));
});

test('calendar week and application ranking share complete dates, individual day keeps live values',()=>{
    const s=M.fresh(),insights=vm.runInContext('ScreenInsights',ctx);
    const monday='2024-12-30',today='2025-01-03';
    for(let i=0;i<7;i++){
        if(i===2)continue;
        const date=M.plusDays(monday,i);
        s.usageDays[date]={date,partialStart:i===1,partialEnd:i===4,legacyMillis:7200000,
            buckets:[{packages:['measured'],millis:3600000},{packages:['com.google.android.apps.maps'],millis:3600000}]};
    }
    const u={screenWeek:M.weekFor(today),weekDay:null};
    assert.equal(u.screenWeek,monday);
    let r=insights.range(s,u,today);
    assert.equal(r.count,2);assert.equal(r.value,1);assert.equal(r.apps.find(a=>a.pkg==='measured').hours,2);
    u.weekDay=today;r=insights.range(s,u,today);assert.equal(r.value,1);assert.equal(r.apps.find(a=>a.pkg==='measured').hours,1);
    u.weekDay='2025-01-01';r=insights.range(s,u,today);assert.equal(r.value,null);assert.equal(r.apps.length,0);
    u.weekDay=null;u.screenWeek=M.plusDays(monday,7);r=insights.range(s,u,today);assert.equal(r.value,null);assert.equal(r.count,0);
});

test('annual plan keeps stable projectb checks, archives the project and migrates once',()=>{
    const s=plain(M.fresh());delete s.plan2027;delete s.savings;
    s.goals.pop();
    const projectb=s.goals.find(g=>g.id==='projectb');
    projectb.milestones=['First','Legacy','Fifth','Sixth','Old','Seventh'];
    s.checks.projectb={1:true,2:true};
    s.milestoneDone.projectb={projectb_step_1:'2026-11-01',projectb_step_2:'2026-11-03'};
    s.habitDaily['2026-11-03']={gym:2,legacyItem:1};
    s.reminders=[{id:'old',title:'Legacy',target:'habit/legacyItem',enabled:true,time:'12:00',weeks:1,days:[1],anchor:'2026-10-12'}];
    const next=plain(M.upgrade(s)),job=next.goals.find(g=>g.id==='projectb');
    assert.equal(next.goals.length,8);assert.equal(job.milestones.length,7);
    assert.deepEqual(plain(M.habitDefs.map(h=>h.target)),[2,6,2]);
    assert.equal(job.milestones[4].id,'projectb_step_2');assert.equal(M.doneSteps(next,job),1);
    assert.equal(next.planArchive.habitDaily['2026-11-03'],1);assert.equal(next.reminders.length,0);
    assert.deepEqual(next.habitDaily['2026-11-03'],{gym:2});
    assert.equal(M.monthStats(next,'2026-11').milestones,1);
    assert.deepEqual(plain(M.upgrade(next)),next);
    assert.deepEqual(plain(M.upgrade(s)),next);
});
test('net savings, full and partial months, withdrawals and projections',()=>{
    const s=M.fresh();
    const row=(date,cents)=>({id:date,date,cents,note:'',category:'pea'});
    const savings=date=>report(s,'savings',date);
    assert.equal(savings('2026-12-01').eta,null);
    assert.equal(savings('2027-01-01').required,1200/12);
    s.savings=['01','02','03'].map(m=>row('2027-'+m+'-12',20000));
    assert.equal(savings('2027-03-20').eta,null);
    const april=savings('2027-04-01');
    assert.equal(april.average,200);assert.equal(april.expected,300);
    assert.equal(april.required,600/9);assert.equal(april.deviation,300);
    assert.equal(april.eta,'2027-07-01');
    s.savings.push(row('2027-04-02',-1234));
    assert.equal(savings('2027-04-03').total,587.66);
    s.savings.push(row('2027-06-01',150000));
    assert.equal(savings('2027-07-01').remaining,0);
    assert.equal(savings('2027-07-01').status,'Objectif atteint');
    assert.equal(savings('2027-07-01').eta,null);
    assert.deepEqual(plain(M.upgrade(s)),plain(s));
    s.savings.push(s.savings[0]);assert.throws(()=>M.upgrade(s));
    assert(!M.validMovement(row('2026-12-30',100)));assert(!M.validMovement(row('2027-02-29',100)));
});

test('nutrition displays compact targets, including overflow and an unset profile',()=>{
    const s=plain(M.fresh()), date='2026-12-13';
    const render=()=>vm.runInContext('NutritionUI',ctx).dayPage(s,date);
    assert.match(render(),/Définir mes objectifs/);
    s.nutrition.profile={manual:[3005,null,null,null]};
    const html=render(), text=html.replace(/<[^>]*>/g,'').replace(/\u202f/g,'');
    for(const pair of ['Énergie0 / 3005 kcal','Protéines0 / 150 g','Glucides0 / 376 g','Lipides0 / 100 g'])assert.ok(text.includes(pair),text);
    assert.doesNotMatch(html,/Reste |Au-dessus de | · cible /);
    assert.equal((html.match(/data-progress-key="food-/g)||[]).length,4);
    s.nutrition.entries.push({date,id:'1',name:'Test',unit:'g',quantity:100,values:[3500,160,389,102]});
    assert.match(render(),/389<span> \/ 376 g/);
    assert.equal((render().match(/data-progress="100"/g)||[]).length,4);
});

test('offline language parity, system fallback, metric formatting and original data',()=>{
 const I=vm.runInContext('I18n',ctx),fr=vm.runInContext('MessagesFR',ctx),en=vm.runInContext('MessagesEN',ctx);
 assert.deepEqual(Object.keys(fr).sort(),Object.keys(en).sort());
 for(const key of Object.keys(fr)){
  assert.ok(en[key]&&fr[key],key);
  assert.deepEqual(en[key].match(/\{\d+\}/g)?.sort(),fr[key].match(/\{\d+\}/g)?.sort(),key);
 }
 for(const file of fs.readdirSync(sources).filter(x=>x.endsWith('.js'))){
  for(const [,key] of fs.readFileSync(path.join(sources,file),'utf8').matchAll(/I18n\.(?:t|base)\(['"]([^'"]+)['"]/g))assert.ok(fr[key],file+' '+key);
 }
 const native=folder=>[...fs.readFileSync(path.join(sources,'../res',folder,'strings.xml'),'utf8').matchAll(/<string name="([^"]+)"/g)].map(m=>m[1]).sort();
 assert.deepEqual(native('values'),native('values-en'));

 const state=M.fresh(),original=JSON.stringify(state);
 try{
  ctx.navigator={language:'en-GB'};I.choose('system');assert.equal(I.en,true);
  ctx.navigator.language='it-IT';I.sync();assert.equal(I.en,false);
  I.choose('en');assert.equal(M.fmtH(4.5),'4h 30m');assert.equal(M.euros(2000),'€2,000');
  assert.equal(I.count('workouts',1),'1 workout');assert.equal(I.count('workouts',3),'3 workouts');
  const g=state.goals.find(x=>x.id==='savings');assert.equal(I.goal(g).title,'Save €1,200');
  assert.equal(I.goal({...g,title:'Mon projet'}).title,'Mon projet');
  assert.equal(I.goal({...g,id:'custom'}).title,g.title);
  assert.equal(JSON.stringify(state),original);
 }finally{I.choose('fr');delete ctx.navigator;}
});

test('predefined labels follow their IDs and preserve personal text across locale changes',()=>{
 const I=vm.runInContext('I18n',ctx),N=vm.runInContext('Nutrition',ctx),s=M.fresh();
 const meal=N.catalog[0],goal=s.goals.find(g=>g.id==='projectb'),step=goal.milestones[0];
 const snapshot=JSON.stringify(s);
 try{
  I.choose('en');
  assert.equal(I.food({...meal,id:'my-own-food'}),meal.name);
  assert.notEqual(I.food(meal),meal.name);
  assert.notEqual(I.step(step,goal),step.text);
  assert.equal(I.step({...step,text:'À moi'},goal),'À moi');
  assert.equal(I.step(step,{id:'my-own-goal'}),step.text);
  assert.equal(I.reminder(s,{target:'habit/gym',title:'Musculation'}),'Workout');
  assert.equal(I.reminder(s,{target:'habit/gym',title:'Entraînement à deux'}),'Entraînement à deux');
  assert.equal(M.fmt(72.5),'72.5');
  assert.equal(M.weekFor('2026-12-13'),'2026-12-07');
  assert.equal(I.count('days',0),'0 days');
  I.choose('fr');assert.equal(M.fmt(72.5),'72,5');assert.equal(I.count('days',1),'1 jour');
  assert.equal(JSON.stringify(s),snapshot);
 }finally{I.choose('fr');}
});

test('week comparisons use paired weekdays, skip today and future, keep zero and ignore missing dates',()=>{
    const s=M.fresh(),insights=vm.runInContext('ScreenInsights',ctx);
    const screenWeek='2026-12-14',d=n=>M.plusDays(screenWeek,n),now=d(4);
    for(const [i,h] of [[-7,4],[-6,22],[-5,6],[-3,7],[0,0],[2,5],[3,4],[4,2],[5,18]])s.screenOverrides[d(i)]=h;
    const week=weekDay=>insights.range(s,{screenWeek,weekDay},now);
    const r=week(null);
    assert.deepEqual([r.under,r.count,r.value,r.pairs,r.change],[1,3,3,2,-50]);
    for(const [i,v] of [[0,0],[1,null],[4,2],[2,5]]){
        const p=week(d(i));assert.deepEqual([p.value,p.under,p.count,p.change],[v,1,3,-50]);
    }
    assert.equal(week(d(5)).day,null);
    assert.equal(week(d(-1)).day,null);
});
test('no trend from one pair, zero baseline or partial observations',()=>{
    const insights=vm.runInContext('ScreenInsights',ctx),screenWeek='2026-12-14',d=n=>M.plusDays(screenWeek,n);
    for(const [base,count,pct] of [[3,1,null],[0,2,null],[2,2,50],[3,2,0],[4,7,-25]]){
        const s=M.fresh();
        for(let i=0;i<7;i++){
            s.screenOverrides[d(i)]=3;
            if(i<count)s.screenOverrides[d(i-7)]=base;
            else s.usageDays[d(i-7)]={date:d(i-7),partialStart:false,partialEnd:true,buckets:[]};
        }
        const r=insights.range(s,{screenWeek},d(7));
        assert.deepEqual([r.count,r.under,r.change],[7,7,pct]);
    }
});
test('no expandable sections or obsolete day pager remain in the interface',()=>{
    for(const f of fs.readdirSync(sources).filter(x=>/\.(js|html|css)$/.test(x))){
        const src=fs.readFileSync(path.join(sources,f),'utf8');
        assert.equal(/<(?:details|summary)\b|chart-scroll|screenMode|screen-mode|chartWeeks/.test(src),false,f);
    }
});

test('screen app lists use an inclusive minute per period and keep excluded apps ranked',()=>{
    const s=M.fresh(),screenWeek='2025-01-06',next=M.plusDays(screenWeek,1);
    const {range}=vm.runInContext('ScreenInsights',ctx);
    const views=vm.runInContext('CapViews',ctx),forms=vm.runInContext('CapForms',ctx);
    s.screenExclusions=['skip'];
    for(const [date,usage] of [[screenWeek,{top:120000,skip:90000,exact:60000,short:59999,split:31000}],[next,{split:29000}]]){
        s.usageDays[date]={date,partialStart:false,partialEnd:false,buckets:Object.entries(usage).map(([pkg,millis])=>({packages:[pkg],millis}))};
    }
    const before=JSON.stringify(s);
    for(const weekDay of [screenWeek,null]){
        const u={screenWeek,weekDay,access:true},r=range(s,u);
        assert.deepEqual(plain(r.apps.map(a=>a.pkg)),weekDay?['top','skip','exact']:['top','skip','exact','split']);
        assert.equal(Math.round(r.value*3600000),weekDay?270999:Math.round(299999/2));
        for(const html of [views.screenPeriod(s,u).ranking,forms.content(s,u,{type:'all-apps'})]){
            assert.match(html,/usage-excluded"[^>]*><img [^>]+icons\/skip"/);
            assert(!html.includes('icons/short') && !html.includes(vm.runInContext("I18n.t('msg_excluded')",ctx)));
            assert(html.includes(M.fmtH(90/3600)));
        }
    }
    assert.equal(JSON.stringify(s),before);
});

const smart=vm.runInContext('Smart',ctx);
function sampleWindow(){
    const s=M.fresh(),week='2025-01-13',r={profiles:{},edits:[],attempts:[],rules:[],cats:[],effective:{}};
    const u={page:'screen',screenWeek:week,smartKey:week+'/7',smart:r};
    for(let i=-14;i<=6;i++){
        const d=M.plusDays(week,i),ms=(i<0?15:30)*60000;
        const h=Array(24).fill(0);h[20]=ms;
        r.profiles[d]={clean:true,apps:{'org.example.demo':[25,90000,h]}};
        s.usageDays[d]={date:d,partialStart:false,partialEnd:false,legacyMillis:ms,buckets:[{millis:ms,packages:['org.example.demo','org.example.two']}]};
    }
    s.usageLabels['org.example.demo']='Example';
    return {s,u,r};
}
test('profile matches a union without multiplying simultaneous use',()=>{
    const {s,u}=sampleWindow(),c=smart.context(s,u);
    assert.equal(smart.union(s.usageDays[u.screenWeek],new Set(['org.example.demo','org.example.two'])),1800000);
    assert.equal(smart.union(null,new Set()),null);
    assert.equal(smart.profile(c,'org.example.demo',c.full).starts,175);
    assert.equal(smart.profile(c,'org.example.demo',c.full).total,12600000);
});
test('attempt rates use only resolved choices and respect unknown coverage',()=>{
    const {r,u}=sampleWindow();
    r.attempts=[[u.screenWeek,'','demo',[15,6,4,3,2]]];
    assert.equal(smart.ratio(smart.totals(r,[u.screenWeek])),'40 %');
    assert.equal(smart.ratio([1,0,0,1,1]),'—');
    r.truncated=true;
    assert.equal(smart.totals(r,[u.screenWeek]),null);
});
test('insights require complete days, consent-independent observations and no projection overlap',()=>{
    const {s,u,r}=sampleWindow();
    assert.ok(smart.insights(smart.context(s,u),'org.example.demo').some(x=>x.key.startsWith('short')));
    s.screenExclusions=['org.example.demo'];
    assert.equal(smart.insights(smart.context(s,u),'org.example.demo').length,0);
    s.screenExclusions=[];
    for(const d of Object.values(r.profiles))d.clean=false;
    assert.equal(smart.insights(smart.context(s,u)).length,0);
});
test('matched restriction analysis drops manual days and concurrent changes',()=>{
    const {s,u,r}=sampleWindow(),rule={id:'a',apps:['org.example.demo']};
    r.edits=[['2025-01-12','a','minutes']];
    const run=()=>smart.comparisons(smart.context(s,u),rule);
    assert.equal(run().length,1);
    s.screenOverrides['2025-01-14']=1;assert.equal(run().length,0);
    delete s.screenOverrides['2025-01-14'];s.usageDays['2025-01-13'].partialEnd=true;
    assert.equal(run().length,0);
    s.usageDays['2025-01-13'].partialEnd=false;
    r.edits.push(['2025-01-11','b','wait']);assert.equal(run().length,0);
});
test('tabs, linked sheets and stored statistics round trip without exposing a write command',()=>{
    const {s,u,r}=sampleWindow(),v=vm.runInContext('CapViews',ctx);
    r.rules=[{id:'sample',name:'A&B',apps:['org.example.demo','org.example.two'],on:true,minutes:60,used:1}];
    const html=v.screen(s,u);
    assert.doesNotMatch(html,/sm-tab|undefined|NaN/);
    for(const dest of ['web','apps','new'])assert.ok(html.includes('data-act="sm-native" data-id="'+dest+':"'));
    assert.match(smart.detail(s,u,{type:'sm-app',id:'org.example.demo'}),/sm-group/);
    assert.match(smart.detail(s,u,{type:'sm-group',id:'sample'}),/sm-app/);
    assert.deepEqual(plain(M.upgrade(plain(s)).usageDays),plain(s.usageDays));
});

// Implicit touch capture is transferred from a child to the dock after crossing the drag threshold.
const gestureCode=fs.readFileSync(path.join(sources,'gestures.js'),'utf8');
function simulate(reduced=false){
 const listeners={},calls=[],style={},classes=()=>({add(){},remove(){}});
 const list=[0,1,2].map(n=>({classList:classes(),isConnected:true,click(){calls.push(n)},hasAttribute(){return n===0},
    getBoundingClientRect:()=>({left:80*n,right:80*(n+1)}),closest(){return this}}));
 const nav={dataset:{},querySelectorAll:s=>s==='button'?list:[],classList:classes(),style:{removeProperty:k=>delete style[k],setProperty:(k,v)=>style[k]=v},setPointerCapture(){},addEventListener:(k,fn)=>listeners[k]=fn};
 vm.runInNewContext(gestureCode+';CapGestures.scrub')(nav,()=>reduced);
 function event(type,x,y=20,target=nav){
    listeners[type]({type,pointerId:1,isPrimary:true,button:0,target,clientX:x,clientY:y});
 }
 event('pointerdown',30,20,list[0]);
 return {calls,event,style,list};
}
test('dock releases once at the final destination after touch capture transfers from a child',()=>{
 const {calls,event,list}=simulate();
 event('pointermove',110);
 event('lostpointercapture',110,20,list[0]);
 event('pointermove',185);
 assert.deepEqual(calls,[]);
 event('pointerup',185);event('lostpointercapture',185);
 assert.deepEqual(calls,[2]);
});
test('vertical cancellation and pointer cancellation never navigate',()=>{
 for(const type of ['pointerup','pointercancel']){
    const {calls,event}=simulate();
    event('pointermove',100);if(type==='pointerup')event('pointermove',170,140);
    event(type,170);assert.deepEqual(calls,[]);
 }
});
test('reduced motion still allows drag selection without translating the marker',()=>{
 const {calls,event,style}=simulate(true);
 event('pointermove',160);assert.equal(style['--dx'],undefined);event('pointerup',160);
 assert.deepEqual(calls,[2]);
});

test('annual count and bar use the same visible timeline, survive refresh and respect reduced motion',()=>{
    let tick,now=0;
    const lab=vm.createContext({window:{},document:{visibilityState:'hidden'},performance:{now:()=>now},cancelAnimationFrame(){tick=null},requestAnimationFrame(fn){tick=fn}});
    vm.runInContext(fs.readFileSync(path.join(sources,'feedback.js'),'utf8'),lab);
    const bind=vm.runInContext('CapFeedback.annual(()=>false)',lab);
    const text={},bar={style:{}},card={dataset:{annual:'9'},querySelector:q=>q==='[data-number]'?text:bar},view={querySelector:()=>card};
    bind(view);tick(now=4000);lab.document.visibilityState='visible';tick(now=5000);
    assert.equal(text.textContent,'0');tick(now=5700);bind(view);
    assert.ok(+text.textContent>0&&+text.textContent<9);
    assert.equal(Math.round(parseFloat(bar.style.transform.slice(7))*100),+text.textContent);
    tick(now=7800);assert.equal(text.textContent,'9');assert.equal(bar.style.transform,'scaleX(0.09)');
    bind(view,true);tick(now=8000);assert.equal(text.textContent,'0');
    vm.runInContext('CapFeedback.annual(()=>true)',lab)(view);assert.equal(text.textContent,'9');
});
