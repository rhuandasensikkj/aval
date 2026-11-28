# -*- coding: utf-8 -*-
# parsing.py - aplica na 1.3.8: painel enxuto + aba Screen Parsing (OCR)
import pathlib, sys

MODULO = r"""
<script>
/* ---- Screen Parsing: OCR-based UI Automation ---- */
(function(){
  if(window.painelOCR) return; window.painelOCR=1;

  var css=document.createElement('style');
  css.textContent='#wrap .ow{position:absolute;border:1px solid #3d8bfd;background:#3d8bfd22;border-radius:3px;cursor:pointer}'
   +'#wrap .ow b{position:absolute;left:0;top:-15px;font:9px monospace;background:#0b1420;color:#9fd0ff;border:1px solid #1f5c9c;border-radius:3px;padding:0 3px;white-space:nowrap;display:none}'
   +'#wrap .ow:hover{border-color:#7fb6ff;background:#3d8bfd44}#wrap .ow:hover b{display:block}';
  document.head.appendChild(css);

  function el(t,c,x){var e=document.createElement(t);if(c)e.className=c;if(x!=null)e.textContent=x;return e;}

  var achados=[],cw=0,chh=0,auto=false,tmr=null,wkr=null,ocupado=false,ultRecon=0;

  var nb=el('b'); nb.dataset.v='ocr'; nb.textContent='parsing';
  nb.title='Screen Parsing / OCR-based UI Automation';
  var ref=document.querySelector('nav b[data-v="arvore"]');
  if(ref) ref.after(nb); else document.querySelector('nav').appendChild(nb);

  var v=el('div'); v.id='v-ocr'; v.style.display='none';
  var l1=el('div','ln');
  var bLer=el('button','pri','ler tela'); bLer.title='reconhece o texto do quadro atual';
  var bAuto=el('button',null,'auto'); bAuto.title='repete a leitura a cada 2s';
  var bCop=el('button',null,'copiar'); bCop.title='copia todo o texto reconhecido';
  var bLim=el('button',null,'limpar');
  l1.append(bLer,bAuto,bCop,bLim);
  var l2=el('div','ln');
  var busca=el('input'); busca.placeholder='procurar texto na tela';
  var bIr=el('button',null,'tocar');
  var bSeg=el('button',null,'segurar');
  l2.append(busca,bIr,bSeg);
  var leg=el('div','ln leg','caixa azul = toque, botao direito = toque longo. a leitura roda no seu navegador.');
  var stt=el('div','ln sm','parado');
  var lista=el('div'); lista.id='ocrlista';
  v.append(l1,l2,leg,stt,lista);
  document.querySelector('#body').appendChild(v);

  function carregaLib(){
    if(window.Tesseract) return Promise.resolve();
    return new Promise(function(ok,no){
      var s=document.createElement('script');
      s.src='https://cdn.jsdelivr.net/npm/tesseract.js@5.1.1/dist/tesseract.min.js';
      s.onload=ok;
      s.onerror=function(){ no(new Error('nao consegui baixar o OCR (precisa de internet)')); };
      document.head.appendChild(s);
    });
  }

  async function motor(){
    if(wkr) return wkr;
    stt.textContent='preparando o OCR...';
    await carregaLib();
    wkr=await Tesseract.createWorker('por+eng',1,{logger:function(m){
      if(m.status) stt.textContent=m.status+' '+Math.round((m.progress||0)*100)+'%'; }});
    return wkr;
  }

  function quadro(){
    var img=document.querySelector('#scr'); if(!img) return null;
    var nw=img.naturalWidth,nh=img.naturalHeight; if(!nw||!nh) return null;
    var e=Math.min(1,1080/nw);
    var cv=document.createElement('canvas');
    cv.width=Math.max(1,Math.round(nw*e)); cv.height=Math.max(1,Math.round(nh*e));
    cv.getContext('2d').drawImage(img,0,0,cv.width,cv.height);
    return cv;
  }

  function limpa(){
    achados=[]; lista.innerHTML='';
    document.querySelectorAll('#wrap .ow').forEach(function(e){e.remove()});
  }

  function posiciona(){
    if(!cw||typeof rectImg!=='function') return;
    var g=rectImg(); if(!g) return;
    var wr=wrap.getBoundingClientRect();
    document.querySelectorAll('#wrap .ow').forEach(function(d){
      var a=achados[+d.dataset.i]; if(!a) return;
      d.style.left=(wrap.scrollLeft+g.l-wr.left+a.x0/cw*g.w)+'px';
      d.style.top=(wrap.scrollTop+g.t-wr.top+a.y0/chh*g.h)+'px';
      d.style.width=((a.x1-a.x0)/cw*g.w)+'px';
      d.style.height=((a.y1-a.y0)/chh*g.h)+'px';
    });
  }

  function coord(a){
    var d=(geo&&geo.w&&geo.h)?geo:{w:cw,h:chh};
    return {x:Math.round((a.x0+a.x1)/2/cw*d.w), y:Math.round((a.y0+a.y1)/2/chh*d.h)};
  }
  function toca(a){ var p=coord(a); c('touch',{x:p.x,y:p.y}); mark(p); toq('toque: '+a.t); }
  function segura(a){ var p=coord(a); c('long',{x:p.x,y:p.y}); mark(p); toq('segure: '+a.t); }

  function desenha(){
    document.querySelectorAll('#wrap .ow').forEach(function(e){e.remove()});
    achados.forEach(function(a,idx){
      var d=el('div','ow'); d.dataset.i=idx;
      d.appendChild(el('b',null,a.t));
      d.onclick=function(ev){ev.stopPropagation();toca(a)};
      d.oncontextmenu=function(ev){ev.preventDefault();segura(a)};
      wrap.appendChild(d);
    });
    posiciona();
  }

  function lista_(){
    lista.innerHTML='';
    if(!achados.length){ lista.textContent='nada reconhecido ainda'; return; }
    achados.forEach(function(a){
      var d=el('div','no');
      var tx=el('span','tx',a.t), cl=el('span','cl',a.c+'%');
      d.append(tx,cl);
      tx.onclick=function(){toca(a)};
      d.oncontextmenu=function(ev){ev.preventDefault();segura(a)};
      lista.appendChild(d);
    });
  }

  async function ler(){
    if(ocupado) return;
    var cv=quadro();
    if(!cv){ stt.textContent='sem imagem: ligue o "Ver tela" primeiro'; return; }
    ocupado=true; bLer.disabled=true;
    var t0=performance.now();
    try{
      var m=await motor();
      var r=await m.recognize(cv,{}, {blocks:true});
      limpa(); cw=cv.width; chh=cv.height;
      (r.data.words||[]).forEach(function(o){
        if(!o.text||!o.text.trim()||o.confidence<35) return;
        achados.push({t:o.text.trim(),c:Math.round(o.confidence),x0:o.bbox.x0,y0:o.bbox.y0,x1:o.bbox.x1,y1:o.bbox.y1});
      });
      stt.textContent=achados.length+' trechos em '+Math.round(performance.now()-t0)+'ms';
      desenha(); lista_();
    }catch(e){ stt.textContent='erro: '+(e.message||e); }
    finally{ ocupado=false; bLer.disabled=false; }
  }

  function acha(q){
    q=(q||'').toLowerCase().trim(); if(!q) return null;
    return achados.filter(function(a){return a.t.toLowerCase()===q})[0]
        || achados.filter(function(a){return a.t.toLowerCase().indexOf(q)>=0})[0] || null;
  }

  bLer.onclick=ler;
  bLim.onclick=function(){ limpa(); stt.textContent='limpo'; };
  bCop.onclick=function(){
    var t=achados.map(function(a){return a.t}).join(' ');
    if(!t){ toq('nada para copiar'); return; }
    navigator.clipboard.writeText(t).then(function(){toq('texto copiado')},function(){log('ocr: '+t)});
  };
  bIr.onclick=async function(){
    var a=acha(busca.value);
    if(!a&&!achados.length){ await ler(); a=acha(busca.value); }
    if(!a){ toq('texto nao encontrado'); return; }
    toca(a);
  };
  bSeg.onclick=async function(){
    var a=acha(busca.value);
    if(!a&&!achados.length){ await ler(); a=acha(busca.value); }
    if(!a){ toq('texto nao encontrado'); return; }
    segura(a);
  };
  busca.onkeydown=function(e){ if(e.key==='Enter') bIr.onclick(); };

  function autoOn(){ auto=true; bAuto.classList.add('on');
    if(!tmr) tmr=setInterval(function(){ if(auto&&vNow==='ocr') ler(); },2200); }
  function autoOff(){ auto=false; bAuto.classList.remove('on'); if(tmr){clearInterval(tmr);tmr=null} }
  bAuto.onclick=function(){ auto?autoOff():autoOn(); };

  var goOld=go;
  window.go=function(k){
    goOld(k);
    v.style.display = k==='ocr' ? 'block' : 'none';
    if(k==='ocr'){ stt.textContent = achados.length ? achados.length+' trechos' : 'pronto'; if(!achados.length) ler(); }
    else limpa();
  };
  nb.onclick=function(){ go('ocr') };

  window.torchTog=function(){ var b=document.getElementById('lt'),on=b.dataset.on!=='1';
    b.dataset.on=on?'1':'0'; b.classList.toggle('on',on); c('torch',{on:on}); };
  window.hideTog=function(){ var b=document.getElementById('hi'),on=b.dataset.on!=='1';
    b.dataset.on=on?'1':'0'; b.classList.toggle('on',on); c('hide',{on:on}); };

  setInterval(posiciona,400);
  setInterval(function(){
    if(!w||w.readyState!==1) return;
    if(dev.options.length<=1&&Date.now()-ultRecon>7000){ ultRecon=Date.now(); c('recon'); }
  },1500);
})();
</script>
"""

P = pathlib.Path(__file__).with_name("painel.html")
if not P.exists():
    sys.exit("painel.html nao encontrado nesta pasta")
s = P.read_text(encoding="utf-8")
if "painelOCR" in s:
    sys.exit("ja aplicado neste painel.html")

EDIT = []

EDIT.append(("""  var bs=document.createElement('button'); bs.textContent='sem tela'; bs.title='esconde a imagem e alarga o painel';
  bs.onclick=function(){ var on=!document.body.classList.contains('semTela'); document.body.classList.toggle('semTela',on); bs.classList.toggle('on',on); setTimeout(fit,80); };
  if(hd) hd.appendChild(bs);
""", "  /* botao 'sem tela' removido: use 'painel' */\n"))

EDIT.append(('<button id=mg title="Ímã: encaixa o toque no elemento mais próximo" onclick="mag=!mag;this.classList.toggle(\'on\',mag)">ímã</button>\n', ""))

EDIT.append(("""<button title="Abre a tela de setup no aparelho" onclick="c('setup')">Setup no aparelho</button>
</div>""", """<button title="Abre a tela de setup no aparelho" onclick="c('setup')">Setup no aparelho</button>
<button id=mg title="Ímã: encaixa o toque no elemento mais próximo" onclick="mag=!mag;this.classList.toggle('on',mag)">ímã</button>
</div>"""))

EDIT.append(("""<button title="Lanterna ligada" onclick="c('torch',{on:true})">Lanterna</button><button title="Lanterna desligada" onclick="c('torch',{on:false})">Lanterna off</button>
<button title="Oculta o ícone do app na gaveta" onclick="c('hide',{on:true})">Ocultar ícone</button><button title="Mostra o ícone" onclick="c('hide',{on:false})">Mostrar ícone</button>""",
"""<button id=lt title="Liga e desliga a lanterna" onclick="torchTog()">Lanterna</button>
<button id=hi title="Mostra e oculta o ícone do app" onclick="hideTog()">Ícone</button>"""))

EDIT.append(("""<div class=ln><button onclick="ovTog(1)">Sobreposição on</button><button onclick="ovTog(0)">Sobreposição off</button></div>
""", ""))

EDIT.append(("""<div class=aj><b>árvore</b><span>lê os elementos da tela por texto e permite tocar neles, inclusive em partes invisíveis ao olho. é o caminho quando a imagem não ajuda</span></div>
""", """<div class=aj><b>árvore</b><span>lê os elementos da tela por texto e permite tocar neles, inclusive em partes invisíveis ao olho. é o caminho quando a imagem não ajuda</span></div>
<div class=aj><b>parsing</b><span>Screen Parsing / OCR: lê o texto que aparece na imagem, desenha as caixas e toca no que você clicar. funciona quando a árvore não entrega o texto</span></div>
"""))

for n in (3, 4, 5, 8, 9, 10, 12):
    EDIT.append(("if(window.painelV%d) return; window.painelV%d=1;" % (n, n),
                 "if(1) return; /* V%d desativado */ window.painelV%d=1;" % (n, n)))

for velho, novo in EDIT:
    if velho not in s:
        print("AVISO: trecho nao encontrado ->", velho.strip().splitlines()[0][:70])
        continue
    s = s.replace(velho, novo, 1)

P.write_text(s.rstrip() + "\n" + MODULO, encoding="utf-8")
print("painel.html atualizado: painel enxuto + aba parsing")