package uk.pixelinteractor.app.talk

object PageScripts {
    const val SNAPSHOT = """
(function(){
  function vis(el){
    if(!el) return false;
    var s=window.getComputedStyle(el);
    return s && s.display!=='none' && s.visibility!=='hidden';
  }
  function labelOf(el){
    if(!el) return '';
    var aria=el.getAttribute('aria-label')||'';
    if(aria) return aria.trim();
    if(el.id){
      var lab=document.querySelector('label[for="'+el.id+'"]');
      if(lab && lab.innerText) return lab.innerText.trim();
    }
    var p=el.closest('label');
    if(p && p.innerText) return p.innerText.trim();
    return (el.innerText||el.value||el.name||el.placeholder||el.title||'').trim();
  }
  var main=document.querySelector('article,main,[role=main]')||document.body;
  var text=(main && main.innerText ? main.innerText : '').replace(/\s+\n/g,'\n').trim();
  var headings=[].slice.call(document.querySelectorAll('h1,h2,h3')).filter(vis).map(function(h,i){
    return {n:i+1, text:(h.innerText||'').trim()};
  }).filter(function(h){return h.text;});
  var links=[].slice.call(document.querySelectorAll('a[href],button,[role=button],[role=tab],[role=menuitem],input[type=submit],input[type=button]')).filter(vis).map(function(el){
    return {title:labelOf(el).slice(0,80), href:el.href||'', tag:el.tagName.toLowerCase()};
  }).filter(function(x){return x.title.length>1;});
  var controls=[].slice.call(document.querySelectorAll('input,select,textarea,button,[role=slider]')).filter(vis).map(function(el,i){
    var type=(el.type||el.getAttribute('role')||el.tagName).toLowerCase();
    var value=el.type==='checkbox'||el.type==='radio' ? (el.checked?'ticked':'unticked') : (el.value||'');
    return {n:i+1, label:labelOf(el).slice(0,80), type:type, value:String(value).slice(0,80)};
  });
  return JSON.stringify({title:document.title||'', url:location.href||'', text:text.slice(0,20000), headings:headings, links:links.slice(0,60), controls:controls.slice(0,40)});
})()
"""

    const val SERP = """
(function(){
  var hits=[];
  var nodes=document.querySelectorAll('a[href]');
  for(var i=0;i<nodes.length && hits.length<8;i++){
    var a=nodes[i];
    var href=a.href||'';
    var title=(a.innerText||'').trim();
    if(title.length<4) continue;
    if(!/^https?:/.test(href)) continue;
    if(/google\.|duckduckgo\.|webcache|accounts\.google/.test(href)) continue;
    hits.push({title:title.slice(0,120), url:href});
  }
  return JSON.stringify(hits);
})()
"""

    fun click(query: String): String = """
(function(){
  var q=${js(query)}.toLowerCase();
  function labelOf(el){
    return ((el.getAttribute('aria-label')||'')+' '+(el.innerText||'')+' '+(el.value||'')+' '+(el.name||'')+' '+(el.placeholder||'')).toLowerCase();
  }
  var nodes=[].slice.call(document.querySelectorAll('a,button,[role=button],[role=tab],[role=menuitem],input[type=checkbox],input[type=radio],input[type=submit],input[type=button]'));
  var hits=nodes.filter(function(el){return labelOf(el).indexOf(q)>=0;});
  if(hits.length===0) return JSON.stringify({ok:false, reason:'not found'});
  if(hits.length>1){
    var exact=hits.filter(function(el){return labelOf(el).trim()===q;});
    if(exact.length===1) hits=exact;
    else return JSON.stringify({ok:false, reason:'ambiguous', choices:hits.slice(0,5).map(labelOf)});
  }
  hits[0].click();
  return JSON.stringify({ok:true, label:labelOf(hits[0]).trim()});
})()
"""

    fun typeInto(text: String, field: String): String = """
(function(){
  var value=${js(text)};
  var q=${js(field)}.toLowerCase();
  function labelOf(el){
    return ((el.getAttribute('aria-label')||'')+' '+(el.name||'')+' '+(el.placeholder||'')+' '+(el.id||'')).toLowerCase();
  }
  var boxes=[].slice.call(document.querySelectorAll('input,textarea')).filter(function(el){
    var t=(el.type||'text').toLowerCase();
    return t!=='hidden' && t!=='submit' && t!=='button' && t!=='checkbox' && t!=='radio';
  });
  var el=null;
  if(q){
    var hits=boxes.filter(function(b){return labelOf(b).indexOf(q)>=0;});
    if(hits.length===1) el=hits[0];
    else if(hits.length>1) return JSON.stringify({ok:false, reason:'ambiguous', choices:hits.slice(0,5).map(labelOf)});
  } else {
    el=document.activeElement && boxes.indexOf(document.activeElement)>=0 ? document.activeElement : (boxes.length===1?boxes[0]:null);
  }
  if(!el) return JSON.stringify({ok:false, reason:'not found'});
  el.focus();
  el.value=value;
  el.dispatchEvent(new Event('input',{bubbles:true}));
  el.dispatchEvent(new Event('change',{bubbles:true}));
  return JSON.stringify({ok:true, value:el.value, label:labelOf(el).trim()});
})()
"""

    fun setChecked(query: String, on: Boolean): String = """
(function(){
  var q=${js(query)}.toLowerCase();
  var nodes=[].slice.call(document.querySelectorAll('input[type=checkbox],input[type=radio]'));
  var hits=nodes.filter(function(el){
    var lab=((el.getAttribute('aria-label')||'')+' '+(el.name||'')+' '+(el.id||'')+' '+(el.parentNode&&el.parentNode.innerText||'')).toLowerCase();
    return lab.indexOf(q)>=0;
  });
  if(!hits.length) return JSON.stringify({ok:false, reason:'not found'});
  hits[0].checked=${if (on) "true" else "false"};
  hits[0].dispatchEvent(new Event('input',{bubbles:true}));
  hits[0].dispatchEvent(new Event('change',{bubbles:true}));
  return JSON.stringify({ok:true, value:hits[0].checked?'ticked':'unticked'});
})()
"""

    fun selectOption(option: String, field: String): String = """
(function(){
  var opt=${js(option)}.toLowerCase();
  var field=${js(field)}.toLowerCase();
  var selects=[].slice.call(document.querySelectorAll('select'));
  if(field) selects=selects.filter(function(s){return ((s.name||'')+' '+(s.id||'')+' '+(s.getAttribute('aria-label')||'')).toLowerCase().indexOf(field)>=0;});
  if(!selects.length) return JSON.stringify({ok:false, reason:'not found'});
  var sel=selects[0];
  var match=[].slice.call(sel.options).filter(function(o){return (o.text||o.value||'').toLowerCase().indexOf(opt)>=0;})[0];
  if(!match) return JSON.stringify({ok:false, reason:'option not found'});
  sel.value=match.value;
  sel.dispatchEvent(new Event('input',{bubbles:true}));
  sel.dispatchEvent(new Event('change',{bubbles:true}));
  return JSON.stringify({ok:true, value:match.text||match.value});
})()
"""

    fun clearField(query: String): String = typeInto("", query)

    fun pageSearch(query: String): String = """
(function(){
  var q=${js(query)};
  var box=document.querySelector('input[type=search],input[name=q],input[name=query],input[name=s],input[aria-label*=Search i],input[placeholder*=Search i]');
  if(!box) return JSON.stringify({ok:false, reason:'no search box'});
  box.focus();
  box.value=q;
  box.dispatchEvent(new Event('input',{bubbles:true}));
  box.dispatchEvent(new Event('change',{bubbles:true}));
  var form=box.form;
  if(form){ form.requestSubmit ? form.requestSubmit() : form.submit(); }
  else {
    box.dispatchEvent(new KeyboardEvent('keydown',{key:'Enter',bubbles:true}));
  }
  return JSON.stringify({ok:true, value:box.value});
})()
"""

    const val SUBMIT = """
(function(){
  var form=document.querySelector('form');
  if(!form) return JSON.stringify({ok:false, reason:'no form'});
  form.requestSubmit ? form.requestSubmit() : form.submit();
  return JSON.stringify({ok:true});
})()
"""

    fun slider(query: String, percent: Int?, delta: Int): String = """
(function(){
  var q=${js(query)}.toLowerCase();
  var nodes=[].slice.call(document.querySelectorAll('input[type=range],[role=slider]'));
  var hits=q?nodes.filter(function(el){return ((el.getAttribute('aria-label')||'')+' '+(el.name||'')+' '+(el.id||'')).toLowerCase().indexOf(q)>=0;}):nodes;
  if(!hits.length) return JSON.stringify({ok:false, reason:'not found'});
  var el=hits[0];
  var min=parseFloat(el.min||el.getAttribute('aria-valuemin')||0);
  var max=parseFloat(el.max||el.getAttribute('aria-valuemax')||100);
  var cur=parseFloat(el.value||el.getAttribute('aria-valuenow')||min);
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
  return JSON.stringify({ok:true, text:(h.innerText||'').trim()});
})()
"""

    private fun js(value: String): String {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""
    }
}
