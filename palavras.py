# -*- coding: utf-8 -*-
# palavras.py - camada de palavras clicaveis (funciona com FLAG_SECURE / tela preta)
import pathlib, sys

MOD = r"""
<script>
/* ---- parsing: modo palavras (acessibilidade, tela preta) ---- */
(function(){
  if(window.painelPAL) return; window.painelPAL=1;
  var v=document.getElementById('v-ocr'); if(!v) return;

  var css=document.createElement('style');
  css.textContent='#wrap .pw{position:absolute;border:1px solid #2ea043;background:#0d1f14cc;color:#b9f2cd;'
   +'font:11px/1.2 monospace;padding:1px 4px;border-radius:3px;cursor:pointer;white-space:nowrap;'
   +'max-width:64%;overflow:hidden;text-overflow:ellipsis;transform:translate(-50%,-50%)}'
   +'#wrap .pw:hover{background:#2ea043;color:#04140a;border-color:#3fb950}'
   +'#wrap .pw.bt{border-color:#3d8bfd;background:#0d1a2bcc;color:#bcd8ff}'
   +'#wrap .pw.bt:hover{background:#3d8bfd;color:#04101f}';
  document.head.appendChild(css);

  var bar=document.createElement('div'); bar.className='ln';
  var bPal=document.createElement('button'); bPal.textContent='palavras'; bPal.className='pri';
  bPal.title='usa a arvore de acessibilidade: funciona com a tela preta';
  var bOcr=document.createElement('button'); bOcr.textContent='ocr';
  bOcr.title='le a imagem: so serve quando a tela aparece';
  var filtro=document.createElement('input'); filtro.placeholder='filtrar';
  bar.append(bPal,bOcr,filtro);
  var st2=document.createElement('div'); st2.className='ln sm'; st2.textContent='palavras: parado';
  v.insertBefore(st2, v.firstChild);
  v.insertBefore(bar, st2);

  var modo='palavras', tmr=null, ligado=false;

  function limpaP(){ document.querySelectorAll('#wrap .pw').forEach(function(e){e.remove()}); }

  function posicionaP(){
    var g=(typeof rectImg==='function')?rectImg():null;
    if(!g||!geo.w||!geo.h) return;
    var wr=wrap.getBoundingClientRect();
    document.querySelectorAll('#wrap .pw').forEach(function(d){
      var n=nos[+d.dataset.i]; if(!n) return;
      d.style.left=(wrap.scrollLeft+g.l-wr.left + n.x/geo.w*g.w)+'px';
      d.style.top =(wrap.scrollTop +g.t-wr.top  + n.y/geo.h*g.h)+'px';
    });
  }

  function desenhaP(){
    limpaP();
    if(modo!=='palavras') return;
    var q=(filtro.value||'').toLowerCase();
    var ach=nos.filter(function(n){ return n.t && (!q || n.t.toLowerCase().indexOf(q)>=0); }).slice(0,300);
    ach.forEach(function(n){
      var d=document.createElement('div');
      d.className='pw'+(n.e?' bt':'');
      d.textContent=n.t;
      d.dataset.i=nos.indexOf(n);
      d.title=(n.cls||'')+(n.e?' [campo]':'');
      d.onclick=function(ev){ ev.stopPropagation(); c('node',{x:n.x,y:n.y}); toq('toque: '+n.t) };
      d.oncontextmenu=function(ev){ ev.preventDefault(); c('long',{x:n.x,y:n.y}); toq('segure: '+n.t) };
      wrap.appendChild(d);
    });
    st2.textContent='palavras: '+ach.length+' na tela';
    posicionaP();
  }

  function clica(txt){
    var b=Array.prototype.filter.call(document.querySelectorAll('#v-ocr button'),
      function(x){return x.textContent===txt})[0];
    if(b) b.click();
  }

  function liga(){
    ligado=true;
    if(!tmr) tmr=setInterval(function(){ if(modo==='palavras') c('tree') },1300);
    setTimeout(desenhaP,400);
    st2.textContent='palavras: lendo a arvore';
  }
  function desliga(){ ligado=false; if(tmr){clearInterval(tmr);tmr=null} limpaP(); }

  bPal.onclick=function(){
    modo='palavras'; bPal.classList.add('pri'); bOcr.classList.remove('pri');
    liga();
  };
  bOcr.onclick=function(){
    modo='ocr'; bOcr.classList.add('pri'); bPal.classList.remove('pri');
    desliga(); clica('ler tela');
    st2.textContent='ocr: use "ler tela"';
  };
  filtro.oninput=function(){ if(modo==='palavras') desenhaP(); };

  setInterval(function(){ if(modo==='palavras'&&ligado) desenhaP(); },1300);
  setInterval(posicionaP,400);

  var goOld2=go;
  window.go=function(k){
    goOld2(k);
    if(k==='ocr'){ bPal.click(); } else desliga();
  };
})();
</script>
"""

P = pathlib.Path(__file__).with_name("painel.html")
s = P.read_text(encoding="utf-8")
if "painelPAL" in s:
    sys.exit("ja aplicado")
P.write_text(s.rstrip() + "\n" + MOD, encoding="utf-8")
print("painel.html: modo palavras adicionado")