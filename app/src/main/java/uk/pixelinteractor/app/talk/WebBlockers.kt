package uk.pixelinteractor.app.talk

object WebBlockers {
    data class Report(
        val kind: String,
        val spoken: String,
        val price: String = ""
    )

    fun inspect(url: String, title: String, text: String): Report? {
        val hay = "$url $title $text".lowercase()
        if (listOf("captcha", "unusual traffic", "are you a robot", "verify you are human", "recaptcha").any { hay.contains(it) }) {
            return Report("robot", "This page is a robot check. I will not try to defeat it. You can complete it, or say try again.")
        }
        if (listOf("subscribe to continue", "subscription required", "paywall", "already a subscriber", "sign in to read").any { hay.contains(it) }) {
            return Report("paywall", "This page is behind a paywall. I can look for the same story on an open site.")
        }
        val price = Regex("""(?:£|\$|€)\s?\d+(?:\.\d{2})?""").find(text)?.value.orEmpty()
        if (price.isNotBlank() && listOf("buy", "add to basket", "add to cart", "purchase").any { hay.contains(it) }) {
            return Report("paid", "This resource costs $price. Say buy this to open the purchase page. You confirm any payment yourself.", price)
        }
        return null
    }

    fun clearScript(choice: String): String {
        val prefer = if (choice == "accept") "accept" else "reject"
        return """
(function(){
  try {
    var prefer='$prefer';
    var consent=['reject all','accept all','i agree','accept cookies'];
    var dismiss=['no thanks','not now','maybe later','dismiss','continue in browser','stay on web','deny','block','dont allow',"don't allow"];
    var nodes=[].slice.call(document.querySelectorAll('button,[role=button],input[type=button],input[type=submit]'));
    var clicked=[];
    var chose=false;
    nodes.forEach(function(el){
      var t=((el.innerText||el.value||el.getAttribute('aria-label')||'')+'').toLowerCase().trim();
      if(!t || t.length>40) return;
      if(/pay|subscribe|buy|install|create account|sign up/.test(t)) return;
      var consentHit=consent.some(function(l){ return t===l || t.indexOf(l)===0; });
      if(consentHit){
        if(chose) return;
        if(prefer==='reject' && t.indexOf('accept')===0) return;
        if(prefer==='accept' && t.indexOf('reject')===0) return;
        try { el.click(); clicked.push(t); chose=true; } catch(e) {}
        return;
      }
      if(dismiss.some(function(l){ return t===l; })){
        try { el.click(); clicked.push(t); } catch(e) {}
      }
    });
    [].slice.call(document.querySelectorAll('video,audio')).forEach(function(m){ try{ m.pause(); }catch(e){} });
    return JSON.stringify({ok:true, clicked:clicked.slice(0,6)});
  } catch(e) { return JSON.stringify({ok:false, reason:String(e)}); }
})()
"""
    }
}
