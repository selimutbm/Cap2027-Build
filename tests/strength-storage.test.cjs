const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const {DatabaseSync}=require('node:sqlite');

const schema=fs.readFileSync(path.join(__dirname,'..','app','src','main','assets','strength_schema_v1.sql'),'utf8');

function fixture(run){
    const db=new DatabaseSync(':memory:');
    db.exec('PRAGMA foreign_keys=ON');
    db.exec(schema);
    db.exec(`
      INSERT INTO exercise(id,own) VALUES ('press',1),('squat',1);
      INSERT INTO exercise_revision VALUES ('press-1','press',1,'Développé','developpe','Barre','Pectoraux','Triceps','LOADED',90);
      INSERT INTO exercise_revision VALUES ('squat-1','squat',1,'Squat','squat','Barre','Quadriceps','','LOADED',120);
      INSERT INTO routine(id) VALUES ('plan');
      INSERT INTO routine_revision(id,routine_id,revision,name) VALUES ('plan-1','plan',1,'Plan initial');
      INSERT INTO session(id,status,started,day,zone,name,origin)
        VALUES ('work','ACTIVE',100,'2026-12-01','Europe/Paris','Séance','plan-1');
      INSERT INTO active_session VALUES (1,'work');
      INSERT INTO session_item(id,parent,position,exercise_id,definition) VALUES ('item','work',0,'press','press-1');
      INSERT INTO session_set(id,parent,position,kind) VALUES ('set','item',0,'WORK');
    `);
    try {run(db);}finally {db.close();}
}

test('SQLite enforces one active session and immutable historical reference chains',()=>fixture(db=>{
    assert.throws(()=>db.exec("INSERT INTO session(id,status,started,day,zone,name) VALUES('other','ACTIVE',100,'2026-12-01','UTC','Autre')"),/UNIQUE/);
    assert.throws(()=>db.exec("INSERT INTO session_item(id,parent,position,exercise_id,definition) VALUES('wrong','work',1,'squat','press-1')"),/FOREIGN KEY/);
    assert.throws(()=>db.exec("DELETE FROM routine_revision WHERE id='plan-1'"),/FOREIGN KEY/);
    assert.throws(()=>db.exec("DELETE FROM exercise WHERE id='press'"),/FOREIGN KEY/);
    db.exec("INSERT INTO exercise_revision VALUES ('press-2','press',2,'Presse','presse','Barre','Pectoraux','','LOADED',90)");
    assert.equal(db.prepare("SELECT r.name FROM session_item i JOIN exercise_revision r ON r.id=i.definition").get().name,'Développé');
    assert.deepEqual(db.prepare('PRAGMA foreign_key_check').all(),[]);
}));

test('a failed transaction rolls back check, recovery effect, command and workout together',()=>fixture(db=>{
    db.exec('BEGIN IMMEDIATE');
    db.exec("INSERT INTO applied_command VALUES ('validation',100)");
    db.exec("UPDATE session_set SET checked=1,grams=50000,reps=5 WHERE id='set'");
    db.exec("INSERT INTO rest VALUES ('work','set',12,'RUNNING',10000,10000,1,10000)");
    db.exec("INSERT INTO pending_effect VALUES ('work',12)");
    assert.throws(()=>db.exec("UPDATE session_set SET grams=-1 WHERE id='set'"),/CHECK/);
    db.exec('ROLLBACK');
    assert.equal(db.prepare("SELECT checked FROM session_set WHERE id='set'").get().checked,0);
    for(const table of ['applied_command','rest','pending_effect'])
        assert.equal(db.prepare(`SELECT count(*) AS n FROM ${table}`).get().n,0);
    assert.equal(db.prepare('SELECT session_id FROM active_session').get().session_id,'work');
}));

test('closing a session clears the singleton, and measurements retain null versus zero',()=>fixture(db=>{
    db.exec(`
      BEGIN IMMEDIATE;
      UPDATE session_set SET grams=0,reps=8,checked=1 WHERE id='set';
      UPDATE session SET status='FINISHED',ended=200 WHERE id='work';
      DELETE FROM active_session WHERE session_id='work';
      COMMIT;
    `);
    const row=db.prepare("SELECT grams,millis FROM session_set WHERE id='set'").get();
    assert.equal(row.grams,0);
    assert.equal(row.millis,null);
    assert.equal(db.prepare("SELECT count(*) AS n FROM active_session").get().n,0);
    assert.throws(()=>db.exec("UPDATE session SET ended=99 WHERE id='work'"),/CHECK/);
    assert.throws(()=>db.exec("UPDATE session_set SET kind='unknown' WHERE id='set'"),/CHECK/);
}));

test('a staged restore keeps ordered payload chunks and rejects ambiguous chunk positions',()=>fixture(db=>{
    db.exec("INSERT INTO restore_stage VALUES ('op')");
    const insert=db.prepare('INSERT INTO restore_chunk VALUES (?,?,?,?)');
    insert.run('op','previous',0,'source');
    insert.run('op','incoming',1,'suite');
    insert.run('op','incoming',0,'début');
    assert.throws(()=>insert.run('op','incoming',1,'duplicate'),/UNIQUE/);
    assert.deepEqual(db.prepare("SELECT payload FROM restore_chunk WHERE operation='op' AND kind='incoming' ORDER BY position")
        .all().map(row=>row.payload),['début','suite']);
}));
