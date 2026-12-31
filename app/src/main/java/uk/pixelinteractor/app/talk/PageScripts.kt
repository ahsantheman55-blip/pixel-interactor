package uk.pixelinteractor.app.talk

object PageScripts {
    private const val MATCHER = """
  function vis(el){
    if(!el || el.hidden) return false;
    var s=window.getComputedStyle(el);
    if(!s || s.display==='none' || s.visibility==='hidden') return false;
    var r=el.getBoundingClientRect();
    return r.width>0 && r.height>0;
  }
  function labelNode(el){
    if(!el) return null;
    if(el.labels && el.labels.length) return el.labels[0];
    if(el.id){
      try{
        var sel='label[for="'+(window.CSS&&CSS.escape?CSS.escape(el.id):String(el.id).replace(/"/g,''))+'"]';
        var lab=document.querySelector(sel);
        if(lab) return lab;
      }catch(e){}
    }
    return el.closest('label');
  }
  function shown(el){
    if(vis(el)) return true;
    var t=(el.type||'').toLowerCase();
    var role=(el.getAttribute('role')||'').toLowerCase();
    if(t==='checkbox'||t==='radio'||role==='checkbox'||role==='switch'||role==='radio'){
      var lab=labelNode(el);
      return !!(lab && vis(lab));
    }
    return false;
  }
  function camel(s){ return (s||'').replace(/([a-z])([A-Z])/g,'$1 $2'); }
  function norm(s){ return camel(s).toLowerCase().replace(/[^a-z0-9]+/g,' ').replace(/\s+/g,' ').trim(); }
  function words(s){
    var stop={the:1,a:1,an:1,to:1,on:1,of:1};
    return norm(s).split(/\s+/).filter(function(w){return w && !stop[w];});
  }
  function textOf(n){ return n ? String(n.innerText||n.textContent||'').trim() : ''; }
  function primaryLabel(el){
    if(!el) return '';
    var lab=labelNode(el);
    var labelled='';
    var ids=el.getAttribute && el.getAttribute('aria-labelledby');
    if(ids){ labelled=ids.split(/\s+/).map(function(id){return textOf(document.getElementById(id));}).filter(Boolean).join(' '); }
    var img=el.querySelector && el.querySelector('img[alt]');
    var buttonValue='';
    var tag=(el.tagName||'').toLowerCase();
    var type=(el.type||'').toLowerCase();
    if(tag==='input' && (type==='submit'||type==='button'||type==='reset')) buttonValue=el.value||'';
    var candidates=[
      textOf(lab),
      (el.getAttribute && el.getAttribute('aria-label'))||'',
      labelled,
      (el.innerText||'').trim(),
      buttonValue,
      el.title||'',
      el.placeholder||'',
      img ? (img.getAttribute('alt')||'') : '',
      el.name||'',
      el.id||''
    ];
    for(var i=0;i<candidates.length;i++){ if(candidates[i]) return String(candidates[i]).replace(/\s+/g,' ').trim().slice(0,80); }
    return '';
  }
  function haystack(el){
    if(!el) return '';
    var bits=[];
    if(el.labels){ for(var i=0;i<el.labels.length;i++) bits.push(textOf(el.labels[i])); }
    var lab=labelNode(el); if(lab) bits.push(textOf(lab));
    var ids=el.getAttribute && el.getAttribute('aria-labelledby');
    if(ids){ ids.split(/\s+/).forEach(function(id){ bits.push(textOf(document.getElementById(id))); }); }
    bits.push((el.getAttribute && el.getAttribute('aria-label'))||'');
    var tag=(el.tagName||'').toLowerCase();
    var type=(el.type||'').toLowerCase();
    var skipValue = tag==='textarea' || tag==='select' || (tag==='input' && type!=='submit' && type!=='button' && type!=='reset' && type!=='image');
    bits.push(el.innerText||'', skipValue ? '' : (el.value||''), el.title||'', el.placeholder||'', el.name||'', el.id||'');
    var img=el.querySelector && el.querySelector('img[alt]');
    if(img) bits.push(img.getAttribute('alt')||'');
    return norm(bits.join(' '));
  }
  function labelOf(el){ return primaryLabel(el); }
  function score(el, q){
    var qw=words(q);
    if(!qw.length) return 0;
    var hay=haystack(el);
    var hit=qw.filter(function(w){return hay.indexOf(w)>=0;}).length;
    if(hit===0) return 0;
    if(hit*2 < qw.length) return 0;
    var primary=norm(primaryLabel(el));
    var qn=norm(q);
    var exact=primary===qn ? 50 : 0;
    var starts=primary.indexOf(qn)===0 ? 10 : 0;
    return hit*10 + exact + starts + (shown(el)?5:0);
  }
  function dedupe(ranked){
    var out=[];
    ranked.forEach(function(x){
      var href=x.el.href||'';
      var dup=out.some(function(y){
        if(href && y.el.href && href===y.el.href) return true;
        return !!(x.el.contains && y.el.contains && (x.el.contains(y.el) || y.el.contains(x.el)));
      });
      if(!dup) out.push(x);
    });
    return out;
  }
  function best(nodes, q, allowHidden){
    var ranked=nodes.filter(allowHidden?shown:vis).map(function(el){
      return {el:el, score:score(el,q), label:primaryLabel(el)};
    }).filter(function(x){return x.score>0;})
      .sort(function(a,b){
        if(b.score!==a.score) return b.score-a.score;
        return (a.label||'').length-(b.label||'').length;
      });
    ranked=dedupe(ranked);
    if(!ranked.length) return {ok:false, reason:'not found'};
    if(ranked.length>1 && ranked[0].score===ranked[1].score && Math.abs((ranked[0].label||'').length-(ranked[1].label||'').length)<=3 && norm(ranked[0].label)!==norm(ranked[1].label)){
      window.__watsonChoices=ranked.slice(0,5).map(function(x){return x.el;});
      return {ok:false, reason:'ambiguous', choices:ranked.slice(0,5).map(function(x){return x.label;})};
    }
    return {ok:true, el:ranked[0].el, label:ranked[0].label};
  }
  function setValue(el, value){
    if(el.isContentEditable){
      el.focus();
      el.textContent=value;
      el.dispatchEvent(new Event('input',{bubbles:true}));
      el.dispatchEvent(new Event('change',{bubbles:true}));
      window.__watsonLast=el;
      return;
    }
    var proto = el.tagName==='TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
    var desc = Object.getOwnPropertyDescriptor(proto, 'value');
    if(desc && desc.set) desc.set.call(el, value); else el.value=value;
    el.dispatchEvent(new Event('input',{bubbles:true}));
    el.dispatchEvent(new Event('change',{bubbles:true}));
    window.__watsonLast = el;
  }
  function boxes(){
    return [].slice.call(document.querySelectorAll('input,textarea,[contenteditable=true],[role=textbox]')).filter(function(el){
      var t=(el.type||'text').toLowerCase();
      var tag=(el.tagName||'').toLowerCase();
      if(!vis(el)) return false;
      if(t==='hidden'||t==='submit'||t==='button'||t==='checkbox'||t==='radio'||t==='range'||t==='file'||t==='image'||t==='reset'||t==='color') return false;
      if(el.getAttribute && el.getAttribute('role')==='textbox' && tag!=='input' && tag!=='textarea' && !el.isContentEditable) return false;
      return true;
    });
  }
  function tickBoxes(){
    return [].slice.call(document.querySelectorAll('input[type=checkbox],input[type=radio],[role=checkbox],[role=switch],[role=radio]'));
  }
  function sliderNodes(){
    return [].slice.call(document.querySelectorAll('input[type=range],[role=slider]'));
  }
  function chooseMain(){
    var bodyText=(document.body && document.body.innerText)||'';
    var main=document.querySelector('main,[role=main]');
    if(!main){
      var arts=[].slice.call(document.querySelectorAll('article'));
      var best=null, bestLen=0;
      arts.forEach(function(a){
        var len=(a.innerText||'').length;
        if(len>bestLen){ best=a; bestLen=len; }
      });
      if(best && bestLen >= bodyText.length*0.4) main=best;
    }
    if(!main) main=document.body;
    var text=(main && main.innerText ? main.innerText : '').replace(/\s+\n/g,'\n').trim();
    if(text.length<200 && bodyText.length>text.length+80) {
      main=document.body;
      text=bodyText.replace(/\s+\n/g,'\n').trim();
    }
    return {main:main, text:text, bodyText:bodyText};
  }
  function inChrome(el){
    return !!(el.closest && el.closest('nav,header,footer,aside,[role=navigation],[role=banner],[role=contentinfo]'));
  }
  function applyPending(el){
    var pending=window.__watsonPending||{action:'click'};
    if(pending.action==='click'){ el.click(); return {ok:true, label:primaryLabel(el)}; }
    if(pending.action==='type'){ el.focus(); setValue(el, pending.value||''); return {ok:true, value:el.value||el.textContent||'', label:primaryLabel(el)}; }
    if(pending.action==='tick'){
      var want=!!pending.on;
      var checked=el.checked===true || el.getAttribute('aria-checked')==='true';
      if(checked!==want) el.click();
      window.__watsonLast=el;
      var now=el.checked===true || el.getAttribute('aria-checked')==='true';
      return {ok:true, value:now?'ticked':'unticked', label:primaryLabel(el)};
    }
    if(pending.action==='select'){
      var match=[].slice.call(el.options||[]).filter(function(o){
        var text=norm((o.text||'')+' '+(o.value||''));
        var q=norm(pending.value||'');
        return text===q || text.indexOf(q)>=0;
      })[0];
      if(!match) return {ok:false, reason:'option not found'};
      el.value=match.value;
      el.dispatchEvent(new Event('input',{bubbles:true}));
      el.dispatchEvent(new Event('change',{bubbles:true}));
      window.__watsonLast=el;
      return {ok:true, value:match.text||match.value, label:primaryLabel(el)};
    }
    if(pending.action==='slider'){
      return setSlider(el, pending.percent, pending.delta||0);
    }
    el.click();
    return {ok:true, label:primaryLabel(el)};
  }
  function setSlider(el, percent, delta){
    if(el.getAttribute('role')==='slider' && el.tagName!=='INPUT'){
      var key=delta<0 ? 'ArrowLeft' : 'ArrowRight';
      var steps=percent!=null ? 5 : 1;
      for(var i=0;i<steps;i++) el.dispatchEvent(new KeyboardEvent('keydown',{key:key,bubbles:true}));
      return {ok:true, value:el.getAttribute('aria-valuenow')||'', label:primaryLabel(el)};
    }
    var min=parseFloat(el.min||el.getAttribute('aria-valuemin')||0);
    var max=parseFloat(el.max||el.getAttribute('aria-valuemax')||100);
    var cur=parseFloat(el.value||el.getAttribute('aria-valuenow')||min);
    var next=cur;
    if(percent!=null) next=min+(max-min)*(percent/100);
    else next=cur+(delta)*((max-min)/10);
    if(next<min) next=min; if(next>max) next=max;
    var proto=HTMLInputElement.prototype;
    var desc=Object.getOwnPropertyDescriptor(proto,'value');
    if(desc && desc.set) desc.set.call(el, String(next)); else el.value=next;
    el.dispatchEvent(new Event('input',{bubbles:true}));
    el.dispatchEvent(new Event('change',{bubbles:true}));
    window.__watsonLast=el;
    return {ok:true, value:String(el.value), label:primaryLabel(el)};
  }
"""

    const val SNAPSHOT = """
(function(){
  try {
$MATCHER
  var chosen=chooseMain();
  var headingsEls=[].slice.call(document.querySelectorAll('h1,h2,h3')).filter(vis).filter(function(h){return (h.innerText||'').trim();});
  window.__watsonHeads=headingsEls;
  var headings=headingsEls.map(function(h,i){ return {n:i+1, text:(h.innerText||'').trim()}; });
  var seen={};
  function collect(root){
    return [].slice.call((root||document.body).querySelectorAll('a[href],button,[role=button],[role=tab],[role=menuitem],input[type=submit],input[type=button]')).filter(vis);
  }
  var nodes=collect(chosen.main).concat(collect(document.body));
  var links=[];
  var seenEl=[];
  nodes.forEach(function(el){
    if(seenEl.indexOf(el)>=0) return;
    seenEl.push(el);
    var href=el.getAttribute('href')||el.href||'';
    var tag=(el.tagName||'').toLowerCase();
    var role=(el.getAttribute('role')||'').toLowerCase();
    var isButton=tag==='button'||tag==='input'||role==='button'||role==='tab'||role==='menuitem';
    if(!isButton){
      if(!href || href==='#' || href.indexOf('javascript:')===0) return;
      if(href.charAt(0)==='#') return;
    }
    var abs=el.href||href;
    var key=(!isButton && abs) ? abs : ('btn:'+primaryLabel(el)+':'+links.length);
    if(!isButton && seen[abs]) return;
    if(!isButton && abs) seen[abs]=true;
    var title=primaryLabel(el);
    if(title.length>1) links.push({el:el, title:title.slice(0,80), href:isButton?'':abs, button:isButton, chrome:inChrome(el)});
  });
  links.sort(function(a,b){
    if(a.chrome!==b.chrome) return a.chrome?1:-1;
    if(a.button!==b.button) return a.button?1:-1;
    return 0;
  });
  window.__watsonLinks=links.map(function(x){return x.el;});
  var packed=links.map(function(x,i){ return {title:x.title, href:x.href, index:i, tag:(x.el.tagName||'').toLowerCase()}; });
  var controls=[].slice.call(document.querySelectorAll('input,select,textarea,button,[role=slider],[role=textbox],[role=checkbox],[role=switch],[contenteditable=true]')).filter(shown).map(function(el,i){
    var type=(el.type||el.getAttribute('role')||el.tagName).toLowerCase();
    var value=(el.type==='checkbox'||el.type=='radio'||el.getAttribute('role')==='checkbox'||el.getAttribute('role')==='switch') ? ((el.checked||el.getAttribute('aria-checked')==='true')?'ticked':'unticked') : (el.value||el.textContent||'');
    return {n:i+1, label:primaryLabel(el).slice(0,80), type:type, value:String(value).slice(0,80)};
  });
  var nextEl=document.querySelector('link[rel=next], a[rel=next]');
  var nextHref=nextEl ? (nextEl.href||nextEl.getAttribute('href')||'') : '';
  if(!nextHref){
    var nextLink=[].slice.call(document.querySelectorAll('a[href]')).filter(vis).find(function(a){
      var label=((a.innerText||a.getAttribute('aria-label')||'')+'').toLowerCase().trim();
      return label==='next' || label==='next page' || label==='next chapter' || label.indexOf('next page')===0;
    });
    if(nextLink) nextHref=nextLink.href||'';
  }
  return JSON.stringify({title:document.title||'', url:location.href||'', text:chosen.text||'', headings:headings, links:packed.slice(0,60), controls:controls.slice(0,40), next:nextHref});
  } catch(e) { return JSON.stringify({ok:false, reason:String(e)}); }
})()
"""

    const val SERP = """
(function(){
  try {
  function decode(href){
    try{
      var u=new URL(href, location.href);
      if(u.searchParams.get('uddg')) return decodeURIComponent(u.searchParams.get('uddg'));
      if(u.pathname==='/url' && u.searchParams.get('q')) return u.searchParams.get('q');
      if(u.pathname==='/url' && u.searchParams.get('url')) return u.searchParams.get('url');
      if(u.pathname==='/goto' || (u.pathname||'').indexOf('/goto')===0){
        if(u.searchParams.get('url')) return u.searchParams.get('url');
        if(u.searchParams.get('q')) return u.searchParams.get('q');
        return href;
      }
      var bing=u.searchParams.get('u');
      if(bing && bing.indexOf('a1')===0){
        var b=bing.substring(2).replace(/-/g,'+').replace(/_/g,'/');
        while(b.length%4) b+='=';
        return atob(b);
      }
    }catch(e){}
    return href;
  }
  function consentPage(){
    var href=(location.href||'').toLowerCase();
    var text=((document.body && document.body.innerText)||'').toLowerCase();
    return href.indexOf('consent')>=0 || text.indexOf('before you continue')>=0 || text.indexOf('accept all')>=0;
  }
  function pageAddress(){
    return ((location.hostname||'')+(location.pathname||'')).toLowerCase();
  }
  function captchaUrl(){
    var address=pageAddress();
    return address.indexOf('sorry')>=0 || address.indexOf('captcha')>=0 || address.indexOf('recaptcha')>=0;
  }
  function blockedSignals(){
    var text=((document.body && document.body.innerText)||'').toLowerCase();
    return text.indexOf('recaptcha')>=0 || text.indexOf('unusual traffic')>=0 || text.indexOf('are you a robot')>=0 || !!document.querySelector('.g-recaptcha, #captcha, iframe[src*="recaptcha"]');
  }
  function blockedPage(){
    return captchaUrl() || (hits.length===0 && blockedSignals());
  }
  var hits=[];
  var seen={};
  function add(title, href){
    href=decode(href||'');
    title=(title||'').trim();
    if(title.length<4 || !/^https?:/.test(href)) return;
    if(href.indexOf('/goto')<0 && /google\.|bing\.|duckduckgo\.|brave\.com|mojeek\.com|webcache|accounts\.google|consent\./.test(href)) return;
    if(seen[href]) return;
    seen[href]=true;
    hits.push({title:title.slice(0,120), url:href});
  }
  [].slice.call(document.querySelectorAll('a h3, a [role=heading], div[role=heading], [role=heading]')).forEach(function(h){
    var a=h.closest('a') || (h.parentElement && h.parentElement.closest('a'));
    if(a) add(h.innerText||a.innerText, a.href);
  });
  [].slice.call(document.querySelectorAll('div.g, div[data-sokoban-container], div.MjjYud, div.Gx5Zad')).forEach(function(box){
    var a=box.querySelector('a[href]');
    var h=box.querySelector('h3, [role=heading]');
    if(a) add((h && h.innerText) || a.innerText, a.href);
  });
  [].slice.call(document.querySelectorAll('li.b_algo')).forEach(function(li){
    var a=li.querySelector('h2 a, a.tilk, h2');
    var link=li.querySelector('h2 a') || li.querySelector('a.tilk') || li.querySelector('a[href]');
    var title=(li.querySelector('h2, [role=heading]')||{}).innerText || (link && link.innerText) || '';
    if(link) add(title, link.href);
  });
  [].slice.call(document.querySelectorAll('a.result__a')).forEach(function(a){ add(a.innerText, a.href); });
  [].slice.call(document.querySelectorAll('.snippet a, [data-type=web] a')).forEach(function(a){
    var title=(a.innerText||'').trim();
    if(title.length>=4) add(title, a.href);
  });
  [].slice.call(document.querySelectorAll('ul.results-standard h2 a, a.title')).forEach(function(a){ add(a.innerText, a.href); });
  [].slice.call(document.querySelectorAll('a.WlydOe, div.SoaBEf a, article a')).forEach(function(a){
    var title=(a.innerText||'').trim().split('\n')[0];
    if(title.length>=4) add(title, a.href);
  });
  if(blockedPage()){
    return JSON.stringify({consent:false, blocked:true, hits:[]});
  }
  var allowConsent = consentPage() || hits.length===0;
  var clicks = window.__watsonConsentClicks||0;
  if(allowConsent && clicks<1){
    var consent=[].slice.call(document.querySelectorAll('button,input[type=submit],div[role=button],form button')).filter(function(el){
      var t=((el.innerText||el.value||'')+'').toLowerCase().trim();
      return t==='accept all' || t==='reject all' || t==='i agree' || t==='accept' || t==='accept all cookies' || t.indexOf('accept all')===0 || t.indexOf('reject all')===0;
    })[0];
    if(consent){
      window.__watsonConsentClicks=clicks+1;
      consent.click();
      return JSON.stringify({consent:true, hits:[]});
    }
  }
  var shown=((document.body && document.body.innerText)||'').replace(/\s+/g,' ').trim().slice(0,240);
  var box='';
  var field=document.querySelector('input[name=q], textarea[name=q], input[type=search], input[aria-label*=Search], input[title*=Search]');
  if(field) box=(field.value||field.getAttribute('value')||'');
  return JSON.stringify({consent:false, hits:hits.slice(0,8), shown:shown, title:document.title||'', searchBox:box});
  } catch(e) { return JSON.stringify({ok:false, consent:false, hits:[], reason:String(e)}); }
})()
"""

    fun click(query: String): String = wrap("""
  var q=${js(query)};
  var nodes=[].slice.call(document.querySelectorAll('a,button,[role=button],[role=tab],[role=menuitem],input[type=checkbox],input[type=radio],input[type=submit],input[type=button]'));
  window.__watsonPending={action:'click'};
  var hit=best(nodes, q, true);
  if(!hit.ok) return JSON.stringify(hit);
  hit.el.click();
  return JSON.stringify({ok:true, label:hit.label});
""")

    fun clickIndex(index: Int): String = wrap("""
  var nodes=window.__watsonLinks||[];
  var el=nodes[$index];
  if(!el) return JSON.stringify({ok:false, reason:'not found'});
  el.click();
  return JSON.stringify({ok:true, label:primaryLabel(el)});
""")

    fun pickChoice(index: Int): String = wrap("""
  var nodes=window.__watsonChoices||[];
  var el=nodes[$index];
  if(!el) return JSON.stringify({ok:false, reason:'not found'});
  return JSON.stringify(applyPending(el));
""")

    fun typeInto(text: String, field: String): String = wrap("""
  var value=${js(text)};
  var q=${js(field)};
  var list=boxes();
  var el=null;
  window.__watsonPending={action:'type', value:value};
  if(q){
    var hit=best(list, q, false);
    if(!hit.ok) return JSON.stringify(hit);
    el=hit.el;
  } else if(document.activeElement && list.indexOf(document.activeElement)>=0) {
    el=document.activeElement;
  } else if(list.length===1) {
    el=list[0];
  } else if(list.length>1) {
    window.__watsonChoices=list;
    return JSON.stringify({ok:false, reason:'choose', choices:list.map(function(b,i){return (i+1)+'. '+primaryLabel(b);})});
  }
  if(!el) return JSON.stringify({ok:false, reason:'not found'});
  el.focus();
  setValue(el, value);
  return JSON.stringify({ok:true, value:el.value||el.textContent||'', label:primaryLabel(el)});
""")

    fun typeIndex(text: String, index: Int): String = wrap("""
  var list=window.__watsonChoices && window.__watsonPending && window.__watsonPending.action==='type' ? window.__watsonChoices : boxes();
  var el=list[$index];
  if(!el) return JSON.stringify({ok:false, reason:'not found'});
  el.focus();
  setValue(el, ${js(text)});
  return JSON.stringify({ok:true, value:el.value||el.textContent||'', label:primaryLabel(el)});
""")

    fun setChecked(query: String, on: Boolean): String = wrap("""
  window.__watsonPending={action:'tick', on:${if (on) "true" else "false"}};
  var hit=best(tickBoxes(), ${js(query)}, true);
  if(!hit.ok) return JSON.stringify(hit);
  return JSON.stringify(applyPending(hit.el));
""")

    fun selectOption(option: String, field: String): String = wrap("""
  var selects=[].slice.call(document.querySelectorAll('select')).filter(vis);
  window.__watsonPending={action:'select', value:${js(option)}};
  var sel=null;
  if(${js(field)}){
    var hit=best(selects, ${js(field)}, false);
    if(!hit.ok) return JSON.stringify(hit);
    sel=hit.el;
  } else {
    var found=[];
    selects.forEach(function(s){
      var match=[].slice.call(s.options).some(function(o){
        var text=norm((o.text||'')+' '+(o.value||''));
        var q=norm(${js(option)});
        return text===q || text.indexOf(q)>=0;
      });
      if(match) found.push(s);
    });
    if(found.length>1){
      window.__watsonChoices=found;
      return JSON.stringify({ok:false, reason:'ambiguous', choices:found.map(primaryLabel)});
    }
    sel=found[0]||null;
  }
  if(!sel) return JSON.stringify({ok:false, reason:'not found'});
  return JSON.stringify(applyPending(sel));
""")

    fun pageSearch(query: String): String = wrap("""
  var box=[].slice.call(document.querySelectorAll('input,textarea')).filter(vis).filter(function(el){
    var role=(el.getAttribute('role')||'').toLowerCase();
    var blob=((el.name||'')+' '+(el.id||'')+' '+(el.getAttribute('aria-label')||'')+' '+(el.placeholder||'')+' '+(el.type||'')).toLowerCase();
    return role==='searchbox' || el.type==='search' || blob.indexOf('search')>=0 || el.name==='q' || el.name==='query' || el.name==='s';
  })[0];
  if(!box) return JSON.stringify({ok:false, reason:'no search box'});
  box.focus();
  setValue(box, ${js(query)});
  var form=box.form;
  if(form){ form.requestSubmit ? form.requestSubmit() : form.submit(); }
  else box.dispatchEvent(new KeyboardEvent('keydown',{key:'Enter',bubbles:true}));
  return JSON.stringify({ok:true, value:box.value});
""")

    const val SUBMIT = """
(function(){
  try {
    var last=window.__watsonLast;
    var form=(last && last.form) || document.querySelector('form');
    if(!form) return JSON.stringify({ok:false, reason:'no form'});
    form.requestSubmit ? form.requestSubmit() : form.submit();
    return JSON.stringify({ok:true});
  } catch(e) { return JSON.stringify({ok:false, reason:String(e)}); }
})()
"""

    fun slider(query: String, percent: Int?, delta: Int): String = wrap("""
  window.__watsonPending={action:'slider', percent:${percent ?: "null"}, delta:$delta};
  var nodes=sliderNodes();
  var el=null;
  if(${js(query)}){
    var hit=best(nodes, ${js(query)}, false);
    if(!hit.ok) return JSON.stringify(hit);
    el=hit.el;
  } else el=nodes.filter(vis)[0];
  if(!el) return JSON.stringify({ok:false, reason:'not found'});
  return JSON.stringify(setSlider(el, ${percent ?: "null"}, $delta));
""")

    fun media(action: String): String = """
(function(){
  try {
    var m=document.querySelector('video,audio');
    if(!m) return JSON.stringify({ok:false, reason:'no media'});
    if(${js(action)}==='play') m.play();
    if(${js(action)}==='pause') m.pause();
    if(${js(action)}==='up') m.volume=Math.min(1,(m.volume||0)+0.1);
    if(${js(action)}==='down') m.volume=Math.max(0,(m.volume||0)-0.1);
    if(${js(action)}==='mute') { m.muted=true; m.volume=0; }
    if(${js(action)}.indexOf('set:')===0) m.volume=Math.max(0, Math.min(1, parseFloat(${js(action)}.substring(4))/100));
    return JSON.stringify({ok:true, volume:m.volume, paused:m.paused});
  } catch(e) { return JSON.stringify({ok:false, reason:String(e)}); }
})()
"""

    fun jumpHeading(index: Int): String = wrap("""
  var hs=window.__watsonHeads||[].slice.call(document.querySelectorAll('h1,h2,h3')).filter(vis).filter(function(h){return (h.innerText||'').trim();});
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
""")

    fun js(value: String): String {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""
    }

    private fun wrap(body: String): String = """
(function(){
  try {
$MATCHER
$body
  } catch(e) { return JSON.stringify({ok:false, reason:String(e)}); }
})()
"""
}
