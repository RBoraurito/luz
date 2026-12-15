"use strict";
const $=id=>document.getElementById(id);
const body=$("body"), synth=window.speechSynthesis;
const menu=[["Evangelio","gospel","GOSPEL"],["Meditaciones","meditate","VIDEOS"],["Opus Dei","obra","OPUS"],["Encíclicas","letters","LETTERS"],["Audiolibros","books","BOOKS"],["Guardados","saved","SAVED"]];
let data, list=[], section="", index=0, parts=[], part=0, rate=.9, playing=false, epoch=0, mic;
const selected=()=>list[index];
const key=i=>i.url||i.title;
const saved=()=>JSON.parse(localStorage.getItem("preview.saved")||"[]");
const reference=i=>saved().find(x=>key(x)===key(i));
const downloadable=i=>isOpus(i)||data.texts[i.url];
const bodyKey=i=>"preview.body:"+key(i);
const cached=i=>reference(i)?.length>0;
const archived=i=>downloadable(i)&&reference(i)?.length===0;
function deadline(used){
  const d=new Date(used);
  const day=d.getDate();
  d.setDate(1);
  d.setMonth(d.getMonth()+1);
  const last=new Date(d.getFullYear(),d.getMonth()+1,0).getDate();
  d.setDate(Math.min(day,last));
  return d.getTime();
}
function writeIndex(rows){
  // Reserve space for other browser data. Never evict local originals.
  let chars=0;
  const remove=[];
  for(const i of rows){
    if(!i.length||!downloadable(i))continue;
    if(Date.now()>deadline(i.used)||chars+i.length>1600000){
      remove.push(bodyKey(i)); i.length=0;
    }else chars+=i.length;
  }
  localStorage.setItem("preview.saved",JSON.stringify(rows));
  for(const k of remove)localStorage.removeItem(k);
}
function maintain(){
  const rows=saved();
  try{
    for(const i of rows){
      if(!i.text)continue;
      localStorage.setItem(bodyKey(i),i.text);
      i.length=i.text.length;
      i.used=i.used||Date.now();
      delete i.text;
    }
    writeIndex(rows);
  }catch{
    // Keep the original index and its texts if migration runs out of space.
    for(const i of saved())if(i.text)localStorage.removeItem(bodyKey(i));
  }
}
function save(){
  const i=selected(); if(!i?.text)return false;
  const rows=saved(),old=rows.find(x=>key(x)===key(i));
  const row={url:i.url,title:i.title,group:i.group,length:i.text.length,used:Date.now()};
  const k=bodyKey(i), previous=localStorage.getItem(k);
  try{
    if(previous!==i.text)localStorage.setItem(k,i.text);
    writeIndex([row,...rows.filter(x=>x!==old)]);
    return true;
  }catch{
    if(previous==null)localStorage.removeItem(k);
    else localStorage.setItem(k,previous);
    return false;
  }
}
function loadSelected(){
  const i=selected();
  if(!i || i.text)return;
  const row=reference(i);
  if(row?.length)i.text=localStorage.getItem(bodyKey(row));
  else if(row?.text)i.text=row.text;
}

const catalog=()=>JSON.parse(localStorage.getItem("luz.catalog.v1")||"null")?.items||initial.items;
function icon(name){
  const svg=document.createElementNS("http://www.w3.org/2000/svg","svg");
  svg.setAttribute("viewBox",name==="sun"?"0 0 96 96":"0 0 24 24");
  svg.setAttribute("aria-hidden","true");
  data.icons[name].forEach(({d,width},i)=>{
    if(name==="sun" && i===0)return;
    const p=document.createElementNS(svg.namespaceURI,"path");
    for(const [k,v] of Object.entries({d,fill:width?"none":"currentColor",stroke:"currentColor","stroke-width":width||1,"stroke-linecap":"round","stroke-linejoin":"round"}))p.setAttribute(k,v);
    svg.append(p);
  });
  return svg;
}
function add(tag,text,parent=body,cls=""){
  const e=document.createElement(tag); e.textContent=text;e.className=cls;parent.append(e);return e;
}
function button(text,fn,parent=body,image,cls){
  const b=add("button",text,parent,cls);
  if(image)b.prepend(icon(image)); b.onclick=fn;return b;
}
function stop(){
  epoch++;playing=false;synth?.cancel();
  if(mic){mic.onend=mic.onerror=mic.onresult=null;mic.abort();mic=null;}
  $("talk").lastChild.textContent="Hablar";
}
function say(text,done){
  $("transcript").textContent=text;
  $("transcript").scrollTop=0;
  if(!$("sound").checked||!synth){playing=false;render();return;}
  const token=epoch, u=new SpeechSynthesisUtterance(text);
  u.lang="es-ES";u.rate=rate;
  const voices=synth.getVoices().filter(v=>v.lang.startsWith("es"));
  u.voice=voices.find(v=>v.localService)||voices[0]||null;
  u.onend=()=>{if(epoch===token && done)done()};
  u.onerror=()=>{if(epoch===token){playing=false;render();$("status").textContent="Revisa la voz en español del navegador."}};
  synth.speak(u);
}
function tell(t){stop();render();say(t)}
function show(title="",rows=[],n=0,announce=true){
  stop();
  if(selected()?.url && downloadable(selected()))delete selected().text;
  list=rows;section=title;index=n;parts=[];part=0;
  if(isOpus(selected()))loadSelected();
  render();
  if(!announce)return;
  if(!title)say("Luz. Di Evangelio, meditaciones, Opus Dei, encíclicas, audiolibros o guardados.");
  else if(selected())say(title+". "+(index+1)+" de "+rows.length+". "+selected().title+(archived(selected())?". Se descargará al escuchar.":".")+" Di escuchar o siguiente.");
  else say("Todavía no hay lecturas guardadas.");
}
const isOpus=i=>i?.url?.startsWith("https://opusdei.org/es-do/article/");
const complete=i=>isOpus(i) && i.text && !i.text.startsWith("Resumen.");

async function opus(fixed,announce=true){
  stop();const token=epoch;
  render();$("status").textContent="Consultando opusdei.org…";
  if(announce)say("Buscando publicaciones recientes del Opus Dei.");
  let result;
  try{
    const response=await fetch("/opus");
    if(!response.ok)throw Error();
    result=await response.json();
    if(result.items?.length){try{localStorage.setItem("preview.opus",JSON.stringify(result));}catch{}}
  }catch{
    result={...JSON.parse(localStorage.getItem("preview.opus")||"{}"),cached:true};
  }
  if(token!==epoch)return;
  const news=result.items||[];
  const merged=news.length?news:fixed;
  const rows=merged.map(i=>({...i,consulted:result.time,offline:!!result.cached,ready:result.ready}));
  show(news.length?"Opus Dei":"Mi selección",rows,0,announce);
  if(result.cached && announce)tell("No pude actualizar la lista. Mostrando las lecturas disponibles. "+(selected()?.title||""));
}
async function getArticle(i,saveOnly){
  stop();const token=epoch;
  render();$("status").textContent="Preparando la lectura…";
  say("Buscando el texto completo.");
  try{
    const r=await fetch("/article",{method:"POST",body:i.url});
    if(!r.ok)throw Error();
    const {text}=await r.json();
    if(!text)throw Error();
    if(token!==epoch || selected()!==i)return;
    i.text=text;
    if(saveOnly)tell(save()?"Lectura guardada.":"No hay espacio para guardar la lectura.");
    else play();
  }catch{
    if(token!==epoch || selected()!==i)return;
    if(archived(i))return tell("No pude descargar la lectura. Sigue en guardados. Vuelve a intentarlo.");
    tell(i.summary?"No pude obtener el texto completo. Di resumen para escuchar el resumen o escuchar para reintentar.":"No pude obtener el texto completo. Puedes reintentar o abrir el artículo original.");
  }
}
function summary(){
  const i=selected();
  if(!i?.summary)return tell("No hay un resumen disponible.");
  tell("Resumen. "+i.summary);
}
function play(){
  stop();
  const i=selected();
  if(!i)return tell("Elige primero una lectura.");
  if(!parts.length){
    loadSelected();
    if(downloadable(i)&&(!i.text || (isOpus(i)&&!complete(i))))return getArticle(i,false);
  }
  if(!i.text){
    if(i.url && /^https:\/\/(?:www\.|m\.)?(?:youtube\.com|youtu\.be|opusdei\.org|vatican\.va)\//.test(i.url)){
      window.open(i.url,"_blank","noopener");tell("Abriendo el enlace en otra pestaña.");
    }
    return;
  }
  if(!parts.length){
    parts=i.text.split(/\n+/).flatMap(p=>p.match(/.{1,240}(?:\s|$)|\S+/gu)||[]);
    if(!parts.length)return tell("Esta lectura está vacía.");
    part=Math.min(parts.length-1,Number(localStorage.getItem("pos:"+i.title)||0));
    if(save())localStorage.setItem("preview.last",i.title);
  }
  playing=$("sound").checked;
  if($("status").textContent.startsWith("Fragmento") && body.querySelector(".controls .gold")?.textContent==="Pausa"){
    $("status").textContent="Fragmento "+(part+1)+" de "+parts.length;
  }else render();
  localStorage.setItem("pos:"+i.title,part);
  say(parts[part],()=>{
    if(++part<parts.length)play();
    else{part=0;localStorage.removeItem("pos:"+i.title);tell("Fin de la lectura. Di inicio para volver.");}
  });
}
function render(){
  body.replaceChildren();body.className=section?"view":"";
  $("home").replaceChildren(section?"Inicio":"Luz");
  if(!section)$("home").prepend(icon("sun"));
  $("status").textContent=mic?"Te escucho…":!section?"Mantén pulsada la pantalla para hablar":parts.length?"Fragmento "+(part+1)+" de "+parts.length:"Di siguiente o escuchar";
  if(!section){
    const grid=add("div","",body,"grid");
    menu.forEach(([title,img,action])=>button(title,()=>run(action),grid,img));
    if(localStorage.getItem("preview.last"))button("Seguir leyendo",()=>run("RESUME"));
    return;
  }
  add("strong",section+(list.length?"  ·  "+(index+1)+" / "+list.length:""));
  if(!selected()){
    add("h2",section==="Audiolibros"?"Google Play Libros":"Aún no hay lecturas");
    add("p",section==="Audiolibros"?"El control de la biblioteca requiere la aplicación en Android.":"Elige una lectura y pulsa Descargar.");
    button("Volver al inicio",()=>show());return;
  }
  add("h2",selected().title);
  if(isOpus(selected())){
    const i=selected();
    const source=i.offline?"Última copia":section==="Opus Dei"?"Recientes":"Artículo";
    const stamp=i.consulted && section==="Opus Dei"?" · "+new Date(i.consulted).toLocaleDateString("es-DO",{day:"numeric",month:"short"}):"";
    const link=add("a",source+" de opusdei.org"+stamp+" ↗",body,"source");
    link.href=i.url;link.target="_blank";link.rel="noopener";
    if(section==="Opus Dei"&&!parts.length&&i.ready!=null)
      add("p",i.ready+" de "+list.length+" textos en la Mac · Actualización diaria");
    if(complete(i)){
      const details=add("details","",body,"article");
      add("summary","Texto completo · "+i.text.split(/\s+/).length+" palabras",details);
      add("div",i.text,details);
    }
    if(!parts.length){
      if(cached(i))add("strong","Artículo guardado");
      else button(archived(i)?"Volver a descargar":"Descargar artículo",()=>run("SAVE"));
      if(i.summary)button("Oír resumen",summary);
      if(section==="Opus Dei"&&catalog().some(i=>i.group==="obra"))button("Mi selección",()=>run("SELECTION"));
    }
  }

  if(parts.length){
    add("strong","Velocidad "+rate.toFixed(1).replace(".",",")+"×");
    const speed=add("div","",body,"row");
    button("Más lento",()=>run("SLOWER"),speed);button("Más rápido",()=>run("FASTER"),speed);
    button("Desde el principio",()=>run("RESTART"));
  }else if(!isOpus(selected()) && (selected().text||data.texts[selected().url]||reference(selected()))){
    if(cached(selected()))add("strong","Guardado en este navegador");
    else button(archived(selected())?"Volver a descargar":"Descargar",()=>run("SAVE"));
  }
  const row=add("div","",body,"row controls");
  button("Anterior",()=>run("PREV"),row,"prev");
  button(playing?"Pausa":selected().text||downloadable(selected())||cached(selected())?"Escuchar":"Abrir",()=>run(playing?"PAUSE":"PLAY"),row,playing?"pause":"play","gold");
  button("Siguiente",()=>run("NEXT"),row,"next");
}
function run(a,words=""){
  const group=g=>catalog().filter(i=>i.group===g).map(i=>({...i}));
  switch(a){
    case "HOME":return show();
    case "BACK":return parts.length?show(section,list,index):show();
    case "GOSPEL":show("Evangelio",[{title:"Evangelio del 13 de diciembre de 2026",url:data.gospel}]);return play();
    case "OPUS":return opus(group("obra"));
    case "SELECTION":return show("Mi selección",group("obra"));
    case "LETTERS":return show("Encíclicas",group("enciclicas"));
    case "BOOKS":show("Audiolibros");return tell("Para controlar Play Libros, abre Luz en Android.");
    case "VIDEOS":return show("Meditaciones",[...(group("meditaciones").some(i=>i.url?.includes("UCgB7ueThbP52dN3gX0Xq8EQ"))?data.videos:[]),...group("meditaciones")]);
    case "SAVED":return show("Guardados",saved());
    case "SAVE":
      if(!selected())return tell("Elige primero una lectura.");
      loadSelected();
      if(downloadable(selected())&&!selected().text)return getArticle(selected(),true);
      return tell(save()?"Guardado en este navegador.":"No pude guardar la lectura.");
    case "RESUME":case "PLAY":
      if(!selected()){
        const item=saved().find(i=>i.title===localStorage.getItem("preview.last"));
        if(item)show("Lectura",[item]);
      }
      return play();
    case "PAUSE":return tell("En pausa.");
    case "FASTER":case "SLOWER":
      rate=Math.max(.5,Math.min(1.5,rate+(a==="FASTER"?.1:-.1)));
      return parts.length?play():tell("Velocidad ajustada.");
    case "RESTART":part=0;return play();
    case "REPEAT":return parts.length?play():show(section,list,index);
    case "NEXT":case "PREV":{
      const delta=a==="NEXT"?1:-1;
      if(parts.length){part=Math.max(0,Math.min(parts.length-1,part+delta));return play();}
      if(list.length)return show(section,list,(index+delta+list.length)%list.length);
      return run("HELP");
    }
    case "HELP":return tell(!section?"Di Evangelio, meditaciones, Opus Dei, encíclicas, audiolibros o guardados.":"Di escuchar, pausa, siguiente, anterior, lista o inicio.");
    default:{
      const clean=s=>s.toLowerCase().normalize("NFD").replace(/\p{M}/gu,"");
      const title=words.replace(/^(leer|lee|escucha|escuchar|pon|abre) /,"");
      if(/^(mi )?seleccion$/.test(title))return run("SELECTION");
      if(/^(oir )?(el )?resumen$/.test(title))return summary();
      if(/^(meditacion de hoy|don jose brage)$/.test(title)){run("VIDEOS");return play();}
      const found=[...list,...group("meditaciones"),...group("enciclicas"),...group("obra")].find(i=>title.length>3 && clean(i.title).includes(title));
      if(found){show("Lectura",[found]);return play();}
      tell("No entendí. Di ayuda para escuchar las opciones.");
    }
  }
}
async function command(text){
  stop();const request=epoch;
  try{
    const res=await fetch("/command",{method:"POST",body:text});
    const {action,words}=await res.json();
    if(epoch===request)run(action,words);
  }catch{tell("El servidor local no responde.");}
}
function listen(){
  if(mic){stop();render();return;}
  stop();
  const Recognizer=window.SpeechRecognition||window.webkitSpeechRecognition;
  const fallback=()=>{stop();render();$("status").textContent="Micrófono no disponible. Escribe una orden.";$("words").focus();};
  if(!Recognizer)return fallback();
  mic=new Recognizer();mic.lang="es-DO";mic.onresult=e=>command(e.results[0][0].transcript);
  mic.onerror=fallback;mic.onend=()=>{mic=null;render();$("talk").lastChild.textContent="Hablar"};
  render();$("talk").lastChild.textContent="Cancelar";
  try{mic.start()}catch{fallback()}
}
async function init(){
  data=await (await fetch("/data")).json();
  maintain();setInterval(maintain,86400000);
  $("talk").prepend(icon("mic"));$("talk").onclick=listen;
  $("help").onclick=()=>run("HELP");$("home").onclick=()=>show();
  $("settings").onclick=()=>{stop();render();$("sound").focus();$("transcript").textContent="Ajusta la voz aquí o abre el panel para cambiar el catálogo."};
  $("sound").onchange=()=>{stop();render();if($("sound").checked)say("Voz activada.")};
  $("commands").onsubmit=e=>{e.preventDefault();command($("words").value);$("words").value=""};
  document.querySelectorAll(".examples button").forEach(b=>b.onclick=()=>command(b.textContent));
  let timer,held=false,x,y;
  const cancel=()=>clearTimeout(timer);
  $("tablet").onpointerdown=e=>{cancel();x=e.clientX;y=e.clientY;held=false;timer=setTimeout(()=>{held=true;listen()},800)};
  document.onpointermove=e=>{if(Math.hypot(x-e.clientX,y-e.clientY)>24)cancel()};
  document.onpointerup=document.onpointercancel=cancel;
  $("tablet").addEventListener("click",e=>{if(held&&e.detail){held=false;e.stopPropagation();e.preventDefault()}},true);
  window.onpagehide=stop;render();
  if(new URLSearchParams(location.search).get("seccion")==="opus")
    await opus(catalog().filter(i=>i.group==="obra"),false);
}
init().catch(err=>{console.error(err);$("status").textContent="No se pudo iniciar Luz. Vuelve a abrir la vista local."});
