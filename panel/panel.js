"use strict";
const $ = id => document.getElementById(id);
const groups = {obra:"Opus Dei", enciclicas:"Encíclicas", meditaciones:"Meditaciones"};
const brage = "https://www.youtube.com/channel/UCgB7ueThbP52dN3gX0Xq8EQ";
const storage = "luz.catalog.v1";
let filter = "", edit = -1, items = initial.items.slice();

function validate(doc) {
  if (doc.version!==1 || !Array.isArray(doc.items) || !doc.items.length || doc.items.length>100)
    throw Error("Se necesitan entre 1 y 100 contenidos en formato Luz v1.");
  const seen = new Set();
  const result = doc.items.map(row => {
    let {group,title,url="",text=""} = row;
    title=title.trim(); url=url.trim(); text=text.trim();
    if (!Object.hasOwn(groups,group) || !title || title.length>250 || !!url===!!text || text.length>450000 || url.length>2048)
      throw Error("Revisa la sección, el título y el contenido. El límite de texto es de 450 000 caracteres.");
    if (/^https:\/\/(www\.)?youtube\.com\/@DonJoseBrageMeditacionDiaria\/?$/i.test(url)) url=brage;
    if (url) {
      const u=new URL(url);
      const ok = {obra:u.hostname==="opusdei.org" && u.pathname.startsWith("/es-do/article/"),
        enciclicas:u.hostname==="www.vatican.va" && /^\/content\/.+\/encyclicals\//.test(u.pathname),
        meditaciones:/^((www\.|m\.)?youtube\.com|youtu\.be)$/.test(u.hostname) && u.pathname.length>1};
      if (u.protocol!=="https:" || u.username || u.password || u.port || !ok[group])
        throw Error("Usa un enlace HTTPS de la fuente indicada para esta sección.");
      url=u.href;
    }
    const id=url || [group,title,text].join("\n");
    if (seen.has(id)) throw Error("Ese contenido ya está en el catálogo.");
    seen.add(id);
    return url ? {group,title,url} : {group,title,text};
  });
  if (new Blob([JSON.stringify({version:1,items:result})]).size>4000000) throw Error("El catálogo supera los 4 MB. Divide las lecturas.");
  return result;
}
function notify(msg,error=false) {
  $("status").className=error?"error":"";
  $("status").textContent=msg;
}
function setItems(next) {
  items=validate({version:1,items:next});
  reset(); render();
  try { localStorage.setItem(storage,JSON.stringify({version:1,items})); notify("Cambios guardados en el navegador."); }
  catch { notify("Sin almacenamiento local. Descarga tu catálogo.",true); }
}
function element(tag,txt,cls="") {
  const el=document.createElement(tag);
  el.className=cls;
  el.textContent=txt;
  return el;
}
function button(txt,label,click) {
  const b=element("button",txt);
  b.title=label; b.setAttribute("aria-label",label); b.onclick=click;
  return b;
}
function render() {
  $("count").textContent=items.length;
  $("items").replaceChildren();
  $("filters").replaceChildren();
  for(const [id,name] of Object.entries({"":"Todo",...groups})) {
    const b=button(name,name,()=>{filter=id;render()});
    b.setAttribute("aria-pressed",String(filter===id));
    $("filters").append(b);
  }
  const visible=items.map((_,i)=>i).filter(i=>!filter||items[i].group===filter);
  if (!visible.length) $("items").append(element("p","Aún no hay lecturas en esta sección.","entry"));
  visible.forEach((i,pos)=>{
    const row=items[i], box=element("article","","entry"), details=element("div","");
    const kind=row.text?"Texto local":row.group==="meditaciones"?"YouTube":"Enlace";
    details.append(element("b",row.title),element("small",groups[row.group]+" · "+kind));
    const tools=element("div","","tools");
    for (const delta of [-1,1]) {
      const j=visible[pos+delta];
      const b=button(delta===1?"↓":"↑",(delta===1?"Bajar ":"Subir ")+row.title,()=>{
        const next=items.slice(); [next[i],next[j]]=[next[j],next[i]]; setItems(next);
      });
      b.disabled=j===undefined; tools.append(b);
    }
    const del=button("Quitar","Quitar "+row.title,()=>{
      if (confirm("¿Quitar «"+row.title+"» de la selección?")) setItems(items.filter((_,n)=>i!==n));
    });
    del.disabled=items.length===1;
    tools.append(button("Editar","Editar "+row.title,()=>startEdit(i)),del);
    box.append(element("span",String(pos+1).padStart(2,"0"),"tag "+row.group),details,tools);
    $("items").append(box);
  });
}
function mode() {
  const online=$("editor").elements.mode.value==="url";
  $("online").hidden=!online; $("offline").hidden=online;
  $("url").disabled=!online; $("text").disabled=online;
  $("url").required=online; $("text").required=!online;
  const group=$("group").value;
  $("urlLabel").textContent=group==="meditaciones"?"Enlace de YouTube":"Enlace de la lectura";
  $("hint").textContent={obra:"Usa opusdei.org/es-do/article/. Si el sitio pide verificación, elige Texto sin conexión.",
    enciclicas:"Usa la página de una encíclica en www.vatican.va.",
    meditaciones:"Pega un vídeo, una lista o un canal. Usa /channel/UC… para recibir vídeos recientes."}[group];
}
function reset() {
  $("editor").reset(); edit=-1;
  $("heading").textContent="Añadir contenido"; $("save").textContent="Añadir a la biblioteca";
  $("cancel").hidden=true; notify(""); mode();
}
function startEdit(i) {
  reset(); edit=i;
  const row=items[i];
  $("heading").textContent="Editar contenido"; $("save").textContent="Guardar cambios";
  $("cancel").hidden=false;
  $("editor").elements.mode.value=row.url?"url":"text";
  for (const key of ["title","group","url","text"]) $(key).value=row[key]||"";
  mode(); $("title").focus();
}
$("editor").onchange=mode;
$("editor").onsubmit=e=>{
  e.preventDefault();
  const key=$("editor").elements.mode.value;
  const row={group:$("group").value,title:$("title").value,[key]:$(key).value};
  const next=items.slice();
  next[edit<0?next.length:edit]=row;
  try {filter="";setItems(next);} catch (err) {notify(err.message,true);}
};
$("cancel").onclick=reset;
$("load").onclick=()=>$("file").click();
$("file").onchange=async()=>{
  const f=$("file").files[0]; if (!f) return;
  try {
    if(f.size>4000000) throw Error("El archivo supera los 4 MB.");
    const rows=validate(JSON.parse(await f.text()));
    if (confirm("¿Sustituir la selección por "+rows.length+" contenidos?")) {filter="";setItems(rows);}
  } catch(err) {notify("No se pudo importar. "+err.message,true);}
  $("file").value="";
};
$("txt").onchange=async()=>{
  const f=$("txt").files[0]; if (!f) return;
  if (f.size>1800000) return notify("El archivo es demasiado grande.",true);
  const text=await f.text();
  if (text.length>450000) return notify("Divide el texto en partes más pequeñas.",true);
  $("text").value=text;
  if (!$("title").value) $("title").value=f.name.replace(/\.txt$/i,"");
};
$("export").onclick=()=>{
  const a=element("a","");
  a.href=URL.createObjectURL(new Blob([JSON.stringify({version:1,items})],{type:"application/json"}));
  a.download="luz-catalogo.json"; a.click(); setTimeout(()=>URL.revokeObjectURL(a.href),10000);
  notify("En la tablet, abre Ajustes → Importar catálogo de Luz.");
};
try { const saved=localStorage.getItem(storage); if (saved) items=validate(JSON.parse(saved)); } catch {}
render(); mode();
