'use strict';
// Optional build-time adapter interface. Public distributions contain no adapters.
const TsumugiNative=Object.freeze({
 list:()=>[],
 match:()=>[],
 create(){
  const unavailable=async()=>{throw Error('Adaptador ausente nesta edição.')};
  return {search:unavailable,units:unavailable,media:unavailable};
 }
});
if(typeof module!=='undefined')module.exports=TsumugiNative;
