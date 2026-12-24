// Google servislerinin bellekte çalışan taklidi: Kod.gs burada sınanır.
const fs=require('fs'),vm=require('vm'),crypto=require('crypto'),path=require('path');
module.exports=function(){
  const saat={fark:0};
  class Tarih extends Date{constructor(...a){a.length?super(...a):super(Date.now()+saat.fark)} static now(){return Date.now()+saat.fark}}
  const props={},cache={},dosyalar={},say={yaz:0};
  const sheet=ad=>{const v=[];let max=1000;return{ad,v,getName:()=>ad,getMaxRows:()=>max,insertRowsAfter:(a,n)=>{max+=n},setFrozenRows(){},
    getLastRow:()=>v.length,
    getRange:(r,c,nr=1,nc=1)=>{const g={setNumberFormat:()=>g,
      getValues:()=>Array.from({length:nr},(_,i)=>Array.from({length:nc},(_,j)=>(v[r-1+i]||[])[c-1+j]??'')),
      setValues:x=>{if(r+nr-1>max)throw Error('satır yok');say.yaz++;x.forEach((s,i)=>{while(v.length<r+i)v.push([]);s.forEach((h,j)=>{if(typeof h==='string'&&h.length>50000)throw Error('hücre sınırı');v[r-1+i][c-1+j]=h})});return g}};return g}}};
  const kitap={sheets:[sheet('Sayfa1')],getId:()=>'KITAP',insertSheet(ad){const s=sheet(ad);this.sheets.push(s);return s},getSheets(){return this.sheets},deleteSheet(s){this.sheets=this.sheets.filter(x=>x!==s)},getSheetByName(n){return this.sheets.find(s=>s.ad===n)}};
  let no=0;const klasor=ad=>{const id='K'+(++no);const k={ad,alt:[],getId:()=>id,createFolder(a){const x=klasor(a);k.alt.push(x);return x},
    getFoldersByName:a=>{const l=k.alt.filter(x=>x.ad===a);return{hasNext:()=>l.length>0,next:()=>l.shift()}},
    createFile:b=>{const id='D'+(++no);const f={id,ad:b.ad,getId:()=>id,getBlob:()=>b,setTrashed:x=>{f.cop=x},moveTo(){}};dosyalar[id]=f;return f}};dosyalar[id]=k;return k};
  const imza=b=>Array.from(b).map(x=>x>127?x-256:x);
  const ctx={console,JSON,Math,String,Number,Object,Array,isNaN,Error,Date:Tarih,
    PropertiesService:{getScriptProperties:()=>({getProperty:k=>props[k]??null,setProperty:(k,x)=>{props[k]=String(x)}})},
    CacheService:{getScriptCache:()=>({get:k=>cache[k]??null,put:(k,x)=>{cache[k]=String(x)},remove:k=>{delete cache[k]}})},
    LockService:{getScriptLock:()=>({tryLock:()=>true,releaseLock(){}})},
    SpreadsheetApp:{create:()=>kitap,openById:()=>kitap,flush(){}},
    DriveApp:{createFolder:klasor,getFileById:i=>i==='KITAP'?{moveTo(){}}:dosyalar[i],getFolderById:i=>dosyalar[i]},
    Logger:{log(){}},
    ContentService:{MimeType:{JSON:'json'},createTextOutput:t=>({t,setMimeType(){return this}})},
    Utilities:{getUuid:()=>crypto.randomUUID(),sleep(){},Charset:{UTF_8:1},DigestAlgorithm:{SHA_256:1},
      computeDigest:(a,m)=>imza(crypto.createHash('sha256').update(m,'utf8').digest()),
      base64EncodeWebSafe:b=>Buffer.from(b.map(x=>x&255)).toString('base64url'),base64Encode:b=>Buffer.from(b.map(x=>x&255)).toString('base64'),
      base64Decode:s=>imza(Buffer.from(s,'base64')),newBlob:(b,mime,ad)=>({b,mime,ad,getBytes:()=>b}),
      formatDate:(d,tz)=>new Intl.DateTimeFormat('sv-SE',{timeZone:tz}).format(d)}};
  vm.createContext(ctx);vm.runInContext(fs.readFileSync(path.join(__dirname,'../sunucu/Kod.gs'),'utf8'),ctx);
  return{ctx,kitap,cache,props,dosyalar,saat,say,gonder:o=>JSON.parse(ctx.doPost({postData:{contents:JSON.stringify(o)}}).t)};
};
