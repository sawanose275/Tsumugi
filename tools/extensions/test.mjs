// node tools/extensions/test.mjs path/to/example.jar path/to/example.apk
// Compile Fixture.java with javac and package Fixture.class in the JAR.
// Pass that JAR to d8 --min-api 24 and package classes.dex in the APK fixture.
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import converter from '../../web/converter.js';
import relay from '../../worker/relay.mjs';

const files=process.argv.slice(2);
assert.equal(files.length,2,'Provide both JVM and DEX fixtures');
for(const file of files){
 const data=await readFile(file);
 const {found,notes}=await converter.inspect(data);
 assert.deepEqual(notes,[]);
 assert.equal(found.length,1);
 assert.equal(found[0].baseUrl,'https://example.org');
 assert.equal(found[0].search.path,'/search?q={query}');
 assert.equal(found[0].chapters.selector,'.chapter');
 assert.equal(found[0].pages.selector,'img@src');
 await assert.rejects(converter.inspect(data.subarray(0,50)));
 const offset=data.lastIndexOf(Buffer.from([80,75,1,2]));
 data[offset+16]^=1;
 await assert.rejects(converter.inspect(data),/CRC/);
}
const env={ALLOWED_ORIGIN:'https://test.example.org',ALLOWED_PREFIXES:'https://example.org/api/'};
let calls=0;
globalThis.fetch=async(url,opts)=>{
 calls++;
 assert.equal(opts.redirect,'manual');
 assert.equal(opts.headers,undefined);
 if(url.pathname.endsWith('redirect'))return Response.redirect('https://elsewhere.org');
 return new Response('OK',{headers:{'Set-Cookie':'example=1'}});
};
const request=(url,origin=env.ALLOWED_ORIGIN,method='GET')=>relay.fetch(
 new Request('https://relay.example.org/?url='+encodeURIComponent(url),{method,headers:{Origin:origin,Authorization:'secret'}}),env);
const api='https://example.org/api/list';
for(const url of ['https://example.org/other','https://example.org/api/../private','https://example.org/api/%252f','http://example.org/api/list','https://example.org.evil.org/api/list','https://127.0.0.1/api/list']){
 assert.equal((await request(url)).status,403);
}
assert.equal((await request(api,'https://other.example.org')).status,403);
assert.equal((await request(api,env.ALLOWED_ORIGIN,'POST')).status,405);
assert.equal(calls,0);
assert.equal((await request(api+'/redirect')).status,502);
const res=await request(api);
assert.equal(res.headers.get('Access-Control-Allow-Origin'),env.ALLOWED_ORIGIN);
assert.equal(res.headers.get('Set-Cookie'),null);
assert.equal(await res.text(),'OK');
// Only the explicitly allowed release path can follow one official asset redirect.
env.ALLOWED_PREFIXES='https://github.com/example/repo/releases/download/';
const release='https://github.com/example/repo/releases/download/v1/test.apk';
const asset='https://release-assets.githubusercontent.com/github-production-release-asset/1/file?signature=test';
globalThis.fetch=async(url,opts)=>{
 assert.equal(opts.redirect,'manual');
 return url.href===release?Response.redirect(asset):new Response('APK');
};
assert.equal(await (await request(release)).text(),'APK');
assert.equal((await request(asset)).status,403);
globalThis.fetch=async()=>Response.redirect('https://other.example.org/test.apk');
assert.equal((await request(release)).status,502);
globalThis.fetch=async()=>Response.redirect(asset);
assert.equal((await request(release)).status,502);
console.log('PASS JVM, DEX, CRC, relay, release redirects');
