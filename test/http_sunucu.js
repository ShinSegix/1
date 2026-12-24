// Taklit Drive tarafını, Google'ın yaptığı gibi yönlendirmeli HTTP olarak sunar.
const http=require('http'),crypto=require('crypto'),g=require('./sahte_google')();g.ctx.kur();const cevap={};
http.createServer((q,r)=>{let b='';q.on('data',x=>b+=x);q.on('end',()=>{
  if(q.url==='/kod')return r.end(g.ctx.yoneticiKodu());
  if(q.url==='/giris-sayfasi'){r.writeHead(200);return r.end('<html>Google giriş</html>')}
  if(q.method==='GET'&&cevap[q.url]){const c=cevap[q.url];delete cevap[q.url];r.writeHead(200,{'content-type':'application/json'});return r.end(c)}
  if(q.method==='POST'&&q.url==='/exec'){const y='/echo/'+crypto.randomUUID();cevap[y]=g.ctx.doPost({postData:{contents:b}}).t;r.writeHead(302,{location:'http://localhost:8931'+y});return r.end()}
  r.writeHead(404);r.end()})}).listen(8931,()=>console.log('hazir'));
