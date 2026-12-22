const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const os=require('node:os');
const {spawnSync}=require('node:child_process');

test('strength domain conversions, eligibility and record formulae',()=>{
    const build=fs.mkdtempSync(path.join(os.tmpdir(),'cap2027-strength-'));
    const root=path.join(__dirname,'..');
    const domain=path.join(root,'app','src','main','java','org','example','cap','strength','domain');
    try {
        const javac=spawnSync('javac',['--release','17','-encoding','UTF-8','-d',build,
            path.join(domain,'Measures.java'),path.join(domain,'TrainingMetrics.java'),path.join(domain,'RestTiming.java'),
            path.join(__dirname,'strength','DomainProbe.java')],{encoding:'utf8'});
        assert.equal(javac.status,0,javac.stderr||String(javac.error||''));
        const java=spawnSync('java',['-cp',build,'DomainProbe'],{encoding:'utf8'});
        assert.equal(java.status,0,java.stderr||String(java.error||''));
    } finally {fs.rmSync(build,{recursive:true,force:true});}
});
