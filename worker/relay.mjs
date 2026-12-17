// Public GET endpoints only. Origin restricts browsers, not non-browser clients.
function allowed(url,prefixes){
 if(url.protocol!=='https:'||url.port||url.username||url.password||url.hash)return false;
 if(!/^(?:[a-z0-9-]+\.)+[a-z]{2,}$/.test(url.hostname)||/\.(localhost|internal|local)$/.test(url.hostname))return false;
 if(/%(?:25|2f|5c|00|2e)/i.test(url.pathname))return false;
 return prefixes.split(',').some(value=>{
  const prefix=new URL(value.trim());
  if(prefix.origin!==url.origin||prefix.search||prefix.hash)return false;
  return prefix.pathname.endsWith('/')?url.pathname.startsWith(prefix.pathname):url.pathname===prefix.pathname;
 });
}
export default {
 async fetch(request,env){
  const origin=request.headers.get('Origin');
  if(!origin||origin==='null'||origin!==env.ALLOWED_ORIGIN)return new Response(null,{status:403});
  const headers={'Access-Control-Allow-Origin':origin,'Cache-Control':'no-store','Content-Type':'application/octet-stream','X-Content-Type-Options':'nosniff','Vary':'Origin'};
  const error=status=>new Response(null,{status,headers});
  if(request.method!=='GET')return error(405);
  let url;
  try{
   url=new URL(new URL(request.url).searchParams.get('url'));
   if(!allowed(url,env.ALLOWED_PREFIXES))return error(403);
  }catch{return error(400)}
  try{
   const options={redirect:'manual',signal:AbortSignal.timeout(15000)};
   let res=await fetch(url,options);
   // GitHub package releases move their files to a short-lived, signed asset URL.
   if([301,302,303,307,308].includes(res.status)){
    const location=res.headers.get('location');await res.body?.cancel();
    if(!location||url.origin!=='https://github.com'||!/^\/[^/]+\/[^/]+\/releases\/download\/.+\.apk$/i.test(url.pathname))return error(502);
    const target=new URL(location,url);
    if(target.origin!=='https://release-assets.githubusercontent.com'||!target.pathname.startsWith('/github-production-release-asset/')||target.username||target.password||target.hash)return error(502);
    res=await fetch(target,options);
   }
   if(!res.ok||!res.body)return error(res.status>=400?res.status:502);
   const limit=24*1024*1024;
   if(Number(res.headers.get('content-length'))>limit){await res.body.cancel();return error(413)}
   let size=0;
   const stream=res.body.pipeThrough(new TransformStream({
    transform(chunk,controller){
     size+=chunk.byteLength;
     if(size>limit)controller.error(Error('Too large'));
     else controller.enqueue(chunk);
    }
   }));
   return new Response(stream,{headers});
  }catch{return error(502)}
 }
};
