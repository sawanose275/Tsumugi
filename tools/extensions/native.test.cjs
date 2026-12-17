const assert=require('node:assert/strict');
const T=require('../../web/native-sources.js');
assert.deepEqual(T.list(),[]);
assert.deepEqual(T.match('org.example.source'),[]);
const engine=T.create(()=>assert.fail('Unexpected network request'));
(async()=>{
 for(const method of ['search','units','media'])await assert.rejects(engine[method]('unknown'),/ausente/);
 console.log('PASS empty public registry, no network fallback');
})().catch(e=>{console.error(e);process.exitCode=1});
