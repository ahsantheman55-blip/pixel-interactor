package uk.pixelinteractor.app.talk

object PageScripts {
    private const val MATCHER = """
  function vis(el){
    if(!el || el.hidden) return false;
    var s=window.getComputedStyle(el);
    if(!s || s.display==='none' || s.visibility==='hidden' || s.opacity==='0') return false;
    var r=el.getBoundingClientRect();
    return r.width>0 && r.height>0;
  }
  function words(s){
    return (s||'').toLowerCase().replace(/[^a-z0-9]+/g,' ').trim().split(/\s+/).filter(Boolean);
  }
  function labelOf(el){
    if(!el) return '';
    var bits=[];
    if(el.labels){ for(var i=0;i<el.labels.length;i++) bits.push(el.labels[i].innerText||''); }
    var labelled=el.getAttribute('aria-labelledby');
    if(labelled){ labelled.split(/\s+/).forEach(function(id){ var n=document.getElementById(id); if(n) bits.push(n.innerText||''); }); }
    bits.push(el.getAttribute('aria-label')||'');
    if(el.id){ var lab=document.querySelector('label[for="'+el.id+'"]'); if(lab) bits.push(lab.innerText||''); }
    var p=el.closest('label'); if(p) bits.push(p.innerText||'');
    bits.push(el.title||'', el.placeholder||'', el.name||'', el.id||'', el.innerText||'');
    return bits.join(' ').replace(/\s+/g,' ').trim();
  }
  function score(el, q){
    var label=labelOf(el).toLowerCase();
    var qw=words(q);
    if(!qw.length) return 0;
    var lw=words(label);
    var hit=qw.filter(function(w){return lw.indexOf(w)>=0 || label.indexOf(w)>=0;}).length;
    var exact = label===q.toLowerCase() ? 50 : 0;
    var starts = label.indexOf(q.toLowerCase())===0 ? 10 : 0;
    return hit*10 + exact + starts + (vis(el)?5:0);
  }
  function best(nodes, q){
    var ranked=nodes.filter(vis).map(function(el){return {el:el, score:score(el,q), label:labelOf(el)};})
      .filter(function(x){return x.score>0;})
      .sort(function(a,b){return b.score-a.score;});
    if(!ranked.length) return {ok:false, reason:'not found'};
    if(ranked.length>1 && ranked[0].score===ranked[1].score && ranked[0].label.toLowerCase()!==q.toLowerCase()){
      return {ok:false, reason:'ambiguous', choices:ranked.slice(0,5).map(function(x){return x.label;}), indexes:ranked.slice(0,5).map(function(x){return nodes.indexOf(x.el);})};
    }
    return {ok:true, el:ranked[0].el, label:ranked[0].label};
  }
  function setValue(el, value){
    if(el.isContentEditable){ el.focus(); el.textContent=value; el.dispatchEvent(new Event('input',{bubbles:true})); return; }
    var proto = el.tagName==='TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
    var desc = Object.getOwnPropertyDescriptor(proto, 'value');
    if(desc && desc.set) desc.set.call(el, value); else el.value=value;
    el.dispatchEvent(new Event('input',{bubbles:true}));
    el.dispatchEvent(new Event('change',{bubbles:true}));
    window.__watsonLast = el;
  }
"""

    const val SNAPSHOT = """
(function(){
$MATCHER
  var main=document.querySelector('article,main,[role=main]')||document.body;
  var text=(main && main.innerText ? main.innerText : '').replace(/\s+\n/g,'\n').trim();
  var headings=[].slice.call(document.querySelectorAll('h1,h2,h3')).filter(vis).map(function(h,i){
    return {n:i+1, text:(h.innerText||'').trim()};
  }).filter(function(h){return h.text;});
  var seen={};
  function collect(root){
    return [].slice.call(root.querySelectorAll('a[href],button,[role=button],[role=tab],[role=menuitem],input[type=submit],input[type=button]')).filter(vis);
  }
  var nodes=collect(main);
  if(nodes.length<3) nodes=nodes.concat(collect(document.body));
  var links=[];
  nodes.forEach(function(el, idx){
    var href=el.href||'';
    var key=href || ('btn:'+labelOf(el));
    if(seen[key]) return;
    seen[key]=true;
    var title=labelOf(el).slice(0,80);
    if(title.length>1) links.push({title:title, href:href, index:idx, tag:el.tagName.toLowerCase()});
  });
  var controls=[].slice.call(document.querySelectorAll('input,select,textarea,button,[role=slider],[contenteditable=true]')).filter(vis).map(function(el,i){
    var type=(el.type||el.getAttribute('role')||el.tagName).toLowerCase();
    var value=el.type==='checkbox'||el.type==='radio' ? (el.checked?'ticked':'unticked') : (el.value||el.textContent||'');
    return {n:i+1, label:labelOf(el).slice(0,80), type:type, value:String(value).slice(0,80)};
  });
  return JSON.stringify({title:document.title||'', url:location.href||'', text:text.slice(0,20000), headings:headings, links:links.slice(0,60), controls:controls.slice(0,40)});
})()
"""

    const val SERP = """
(function(){
  function decode(href){
    try{
      var u=new URL(href, location.href);
      if(u.searchParams.get('uddg')) return decodeURIComponent(u.searchParams.get('uddg'));
      if(u.pathname==='/url' && u.searchParams.get('q')) return u.searchParams.get('q');
      var bing=u.searchParams.get('u');
      if(bing && bing.indexOf('a1')===0){
        var b=bing.substring(2).replace(/-/g,'+').replace(/_/g,'/');
        while(b.length%4) b+='=';
        return atob(b);
      }
    }catch(e){}
    return href;
  }
  var consent=[].slice.call(document.querySelectorAll('button,input[type=submit]')).filter(function(el){
    var t=(el.innerText||el.value||'').toLowerCase();
    return t.indexOf('accept all')>=0 || t==='accept' || t.indexOf('i agree')>=0 || t.indexOf('agree')>=0;
  })[0];
  if(consent){ consent.click(); return JSON.stringify({consent:true, hits:[]}); }
  var hits=[];
  var nodes=document.querySelectorAll('a[href]');
  for(var i=0;i<nodes.length && hits.length<8;i++){
    var a=nodes[i];
    var href=decode(a.href||'');
    var title=(a.innerText||'').trim();
    if(title.length<4) continue;
    if(!/^https?:/.test(href)) continue;
    if(/google\.|bing\.|duckduckgo\.|webcache|accounts\.google|consent\./.test(href)) continue;
    hits.push({title:title.slice(0,120), url:href});
  }
  return JSON.stringify({consent:false, hits:hits});
})()
"""

    fun click(query: String): String = """
(function(){
$MATCHER
  var q=${js(query)};
  var nodes=[].slice.call(document.querySelectorAll('a,button,[role=button],[role=tab],[role=menuitem],input[type=checkbox],input[type=radio],input[type=submit],input[type=button]'));
  var hit=best(nodes, q);
  if(!hit.ok) return JSON.stringify(hit);
  hit.el.click();
  return JSON.stringify({ok:true, label:hit.label});
})()
"""

    fun clickIndex(index: Int): String = """
(function(){
$MATCHER
  var main=document.querySelector('article,main,[role=main]')||document.body;
  var nodes=[].slice.call(main.querySelectorAll('a[href],button,[role=button],[role=tab],[role=menuitem],input[type=submit],input[type=button]')).filter(vis);
  if(nodes.length<3) nodes=nodes.concat([].slice.call(document.body.querySelectorAll('a[href],button,[role=button],[role=tab],[role=menuitem],input[type=submit],input[type=button]')).filter(vis));
  var el=nodes[$index];
  if(!el) return JSON.stringify({ok:false, reason:'not found'});
  el.click();
  return JSON.stringify({ok:true, label:labelOf(el)});
})()
"""

    fun typeInto(text: String, field: String): String = """
(function(){
$MATCHER
  var value=${js(text)};
  var q=${js(field)};
  var boxes=[].slice.call(document.querySelectorAll('input,textarea,[contenteditable=true]')).filter(function(el){
    var t=(el.type||'text').toLowerCase();
    return vis(el) && t!=='hidden' && t!=='submit' && t!=='button' && t!=='checkbox' && t!=='radio' && t!=='range';
  });
  var el=null;
  if(q){
    var hit=best(boxes, q);
    if(!hit.ok) return JSON.stringify(hit);
    el=hit.el;
  } else if(document.activeElement && boxes.indexOf(document.activeElement)>=0) {
    el=document.activeElement;
  } else if(boxes.length===1) {
    el=boxes[0];
  } else if(boxes.length>1) {
    return JSON.stringify({ok:false, reason:'choose', choices:boxes.map(function(b,i){return (i+1)+'. '+labelOf(b);})});
  }
  if(!el) return JSON.stringify({ok:false, reason:'not found'});
  el.focus();
  setValue(el, value);
  return JSON.stringify({ok:true, value:el.value||el.textContent||'', label:labelOf(el)});
})()
"""

    fun typeIndex(text: String, index: Int): String = """
(function(){
$MATCHER
  var boxes=[].slice.call(document.querySelectorAll('input,textarea,[contenteditable=true]')).filter(function(el){
    var t=(el.type||'text').toLowerCase();
    return vis(el) && t!=='hidden' && t!=='submit' && t!=='button' && t!=='checkbox' && t!=='radio';
  });
  var el=boxes[$index];
  if(!el) return JSON.stringify({ok:false, reason:'not found'});
  el.focus();
  setValue(el, ${js(text)});
  return JSON.stringify({ok:true, value:el.value||el.textContent||'', label:labelOf(el)});
})()
"""

    fun setChecked(query: String, on: Boolean): String = """
(function(){
$MATCHER
  var nodes=[].slice.call(document.querySelectorAll('input[type=checkbox],input[type=radio]'));
  var hit=best(nodes, ${js(query)});
  if(!hit.ok) return JSON.stringify(hit);
  hit.el.checked=${if (on) "true" else "false"};
  hit.el.dispatchEvent(new Event('input',{bubbles:true}));
  hit.el.dispatchEvent(new Event('change',{bubbles:true}));
  window.__watsonLast=hit.el;
  return JSON.stringify({ok:true, value:hit.el.checked?'ticked':'unticked'});
})()
"""

    fun selectOption(option: String, field: String): String = """
(function(){
$MATCHER
  var selects=[].slice.call(document.querySelectorAll('select')).filter(vis);
  var sel=selects[0];
  if(${js(field)}){
    var hit=best(selects, ${js(field)});
    if(!hit.ok) return JSON.stringify(hit);
    sel=hit.el;
  }
  if(!sel) return JSON.stringify({ok:false, reason:'not found'});
  var match=[].slice.call(sel.options).filter(function(o){
    var text=((o.text||'')+' '+(o.value||'')).toLowerCase();
    var q=${js(option)}.toLowerCase();
    return text===q || text.indexOf(q)>=0;
  })[0];
  if(!match) return JSON.stringify({ok:false, reason:'option not found'});
  sel.value=match.value;
  sel.dispatchEvent(new Event('input',{bubbles:true}));
  sel.dispatchEvent(new Event('change',{bubbles:true}));
  window.__watsonLast=sel;
  return JSON.stringify({ok:true, value:match.text||match.value});
})()
"""

    fun pageSearch(query: String): String = """
(function(){
$MATCHER
  var box=document.querySelector('input[type=search],input[name=q],input[name=query],input[name=s]');
  if(!box || !vis(box)) return JSON.stringify({ok:false, reason:'no search box'});
  box.focus();
  setValue(box, ${js(query)});
  var form=box.form;
  if(form){ form.requestSubmit ? form.requestSubmit() : form.submit(); }
  else box.dispatchEvent(new KeyboardEvent('keydown',{key:'Enter',bubbles:true}));
  return JSON.stringify({ok:true, value:box.value});
})()
"""

    const val SUBMIT = """
(function(){
  var last=window.__watsonLast;
  var form=(last && last.form) || document.querySelector('form');
  if(!form) return JSON.stringify({ok:false, reason:'no form'});
  form.requestSubmit ? form.requestSubmit() : form.submit();
  return JSON.stringify({ok:true});
})()
"""

    fun slider(query: String, percent: Int?, delta: Int): String = """
(function(){
$MATCHER
  var nodes=[].slice.call(document.querySelectorAll('input[type=range],[role=slider]'));
  var el=nodes.filter(vis)[0];
  if(${js(query)}){
    var hit=best(nodes, ${js(query)});
    if(!hit.ok) return JSON.stringify(hit);
    el=hit.el;
  }
  if(!el) return JSON.stringify({ok:false, reason:'not found'});
  if(el.getAttribute('role')==='slider' && el.tagName!=='INPUT'){
    var key=${if ((delta) < 0) "'ArrowLeft'" else "'ArrowRight'"};
    var steps=${if (percent != null) "5" else "1"};
    for(var i=0;i<steps;i++) el.dispatchEvent(new KeyboardEvent('keydown',{key:key,bubbles:true}));
    return JSON.stringify({ok:true, value:el.getAttribute('aria-valuenow')||''});
  }
  var min=parseFloat(el.min||0), max=parseFloat(el.max||100), cur=parseFloat(el.value||min);
  var next=cur;
  ${if (percent != null) "next=min+(max-min)*($percent/100);" else "next=cur+($delta)*((max-min)/10);"}
  if(next<min) next=min; if(next>max) next=max;
  el.value=next;
  el.dispatchEvent(new Event('input',{bubbles:true}));
  el.dispatchEvent(new Event('change',{bubbles:true}));
  return JSON.stringify({ok:true, value:String(el.value)});
})()
"""

    fun media(action: String): String = """
(function(){
  var m=document.querySelector('video,audio');
  if(!m) return JSON.stringify({ok:false, reason:'no media'});
  if(${js(action)}==='play') m.play();
  if(${js(action)}==='pause') m.pause();
  if(${js(action)}==='up') m.volume=Math.min(1,(m.volume||0)+0.1);
  if(${js(action)}==='down') m.volume=Math.max(0,(m.volume||0)-0.1);
  return JSON.stringify({ok:true, volume:m.volume, paused:m.paused});
})()
"""

    fun jumpHeading(index: Int): String = """
(function(){
  var hs=[].slice.call(document.querySelectorAll('h1,h2,h3'));
  var h=hs[${index - 1}];
  if(!h) return JSON.stringify({ok:false});
  h.scrollIntoView();
  var bits=[];
  var n=h.nextElementSibling;
  while(n && !/^H[1-3]$/.test(n.tagName)){
    if(n.innerText) bits.push(n.innerText.trim());
    n=n.nextElementSibling;
  }
  return JSON.stringify({ok:true, text:(h.innerText||'').trim(), after:bits.join(' ').slice(0,700)});
})()
"""

    fun js(value: String): String {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""
    }
}
