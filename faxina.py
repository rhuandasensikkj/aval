# -*- coding: utf-8 -*-
# faxina.py - remove abas, botoes e camadas mortas do painel
import pathlib, re, sys

P = pathlib.Path(__file__).with_name("painel.html")
s = P.read_text(encoding="utf-8")
if "data-v=perfil" not in s:
    sys.exit("faxina ja aplicada")

padrao = re.compile(
    r"<script>\n\(function\(\)\{\n  (?:"
    r"if\(1\) return; /\* V\d+ desativado \*/ window\.painelV\d+=1;"
    r"|if\(window\.painelV(?:3|7)\) return; window\.painelV(?:3|7)=1;"
    r")[\s\S]*?\n\}\)\(\);\n</script>\n")
s, n = padrao.subn("", s)
print("camadas removidas:", n)

E = []
def ed(a, b, nome): E.append((a, b, nome))

ed("<b data-v=perfil>perfis</b><b data-v=recon>recon</b><b data-v=banco>banco</b>",
   "<b data-v=banco>banco</b>", "nav: tira perfis e recon")

ed("'tecla','perfil','recon','banco'", "'tecla','banco'", "go: tira perfis e recon")

ed("""<div id=v-perfil style=display:none>
<div class=ln><select id=pf2></select><button onclick="carregaP()">Carregar</button></div>
<textarea id=pjson2></textarea>
<div class=ln><button onclick="salvaP()">Salvar perfil</button></div>
</div>
""", "", "remove aba perfis")

ed("""<div id=v-recon style=display:none>
<div class=ln><button onclick="recon('finger')">Impressão do aparelho</button><button onclick="recon('contas')">Contas Google</button><button onclick="recon('clip')">Área de transferência</button></div>
<pre id=out4></pre>
</div>
""", "", "remove aba recon")

ed('<button onclick="limpaJ()">Limpar</button></div></div>',
   '<button onclick="limpaJ()">Limpar</button></div>\n<pre id=out4></pre></div>',
   "out4 passa para a aba pix")

ed('<button title="Recentes" onclick="k(187)">Recentes</button>', "", "mais: Recentes")
ed('<button title="Apagar caractere" onclick="k(67)">Apagar</button>', "", "mais: Apagar")
ed('<button title="Dados do aparelho" onclick="c(\'info\')">Info</button><button title="Lista de apps instalados" onclick="c(\'apps\')">Apps</button>\n', "", "mais: Info/Apps")
ed('<button title="SMS" onclick="c(\'sms\')">SMS</button><button title="Localização" onclick="c(\'loc\')">Localização</button>\n', "", "mais: SMS/Localizacao")
ed('<button onclick="full()">Tela cheia</button>', "", "mais: Tela cheia")
ed('<button title="Abre a aba de evasão para login bancário" onclick="go(\'banco\')">Modo banco</button>\n', "", "mais: Modo banco")
ed('<button title="Lê a área de transferência do aparelho" onclick="c(\'clip\')">Área de transferência</button>\n', "", "mais: Area de transferencia")
ed('<button title="Reconecta a sessão com o aparelho" onclick="c(\'recon\')">Reconectar</button>\n', "", "mais: Reconectar")
ed('<button title="Abre a tela de setup no aparelho" onclick="c(\'setup\')">Setup no aparelho</button>\n', "", "mais: Setup")

ed("<div class=aj><b>Voltar / Home / Recentes</b>", "<div class=aj><b>Voltar / Home</b>", "ajuda: Voltar/Home")
ed('<div class=aj><b>Info / Apps</b><span>dados do aparelho e lista de aplicativos instalados</span></div>\n', "", "ajuda: Info/Apps")
ed('<div class=aj><b>SMS / Localização</b><span>mensagens e posição atual</span></div>\n', "", "ajuda: SMS/Localizacao")
ed('<div class=aj><b>Ocultar ícone</b><span>tira o app da gaveta; para reabrir, use a tela de setup</span></div>',
   '<div class=aj><b>Ícone</b><span>mostra e oculta o app da gaveta</span></div>', "ajuda: icone")
ed('<div class=aj><b>recon</b><span>impressão do aparelho, contas e área de transferência</span></div>\n', "", "ajuda: recon")

ed("body.semTela #wrap{display:none}\nbody.semTela aside{flex:1 1 auto;width:auto;max-width:none}\nbody.semTela nav{width:100px}\n", "", "css sem tela")

falhas = 0
for a, b, nome in E:
    if a not in s:
        print("AVISO:", nome)
        falhas += 1
        continue
    s = s.replace(a, b, 1)

P.write_text(s, encoding="utf-8")
print("linhas agora:", s.count("\n") + 1, "| avisos:", falhas)