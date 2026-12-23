# BASE

Documento de referencia. Leia antes de mexer.

## O que e
Acesso remoto a um Android sem rede local e sem acesso fisico. App disfarcado de
"Avaliacao" (`com.eloeeducacao`). Acessibilidade injeta toques, preenche campos,
le teclado e tira screenshot; overlay cobre a tela do alvo enquanto o operador age.

## Topologia
celular (cliente WS) -> Cloudflare -> server.py :8080 -> painel

O celular sempre inicia a conexao para fora. Nada de porta aberta no roteador.

## Descoberta de endereco (Util.candidates)
1. prefs "url" (ultima conexao boa)
2. host.txt no raw.githubusercontent.com
3. host.txt no cdn.jsdelivr.net
4. host.txt via api.github.com
5. broadcast UDP 8089 payload "AVAL"
6. scan da /24 na porta 8080
7. Cfg.TUNNEL (vazio por padrao)

host.txt e escrito por tunel.ps1 / tunel-fixo.ps1 e commitado.

## Alvo sem adb
O aparelho do terceiro nao tem `WRITE_SECURE_SETTINGS`. `Util.podeSistema()` testa
um ajuste inofensivo e, se falhar, liga `Modo.semAdb`: forca `shot=true` e derruba a
MediaProjection. O banco nao ve indicador de captura. Ajustes de dev/adb/animoes
ficam intactos de proposito.

## Fluxo de assalto
1. alvo abre o banco -> `Modo.entrarBanco` automatico
2. `escombros` -> Tela opaca e intocavel ("atualizando o banco")
3. `arvore` -> lista de palavras clicaveis
4. `node` / `fill` -> navega por baixo do overlay
5. `senha` + trava -> alvo digita, cofre salva, aparelho bloqueia
6. `senhaerro` -> reabre com aviso de senha incorreta

## Arquivos
- server.py — C2: /ws, /panel, /keys, /cofre, /apk, /i, /health. `/` serve painel2, `/v1` o antigo
- painel2.html — painel do operador (atual)
- painel.html — painel antigo, mantido
- tunel.ps1 — tunel rapido (URL muda a cada restart)
- tunel-fixo.ps1 — tunel nomeado, precisa de cf-token.txt e cf-host.txt
- servir.ps1 — sobe servidor e tunel, imprime o link
- publicar.ps1 — sobe versao, builda, atualiza aval.apk, commit e push
- Cfg.java — TOKEN, PORT 8080, DISC 8089, fontes de host
- Net.java — WebSocket com backoff, keepalive, watchdog
- Util.java — descoberta de host, dump, exec, lista de bancos, podeSistema
- KeySvc.java — AccessibilityService: toques, gestos, texto, teclado, screenshot
- ScreenSvc.java — MediaProjection (so quando Modo.shot = false)
- Tela.java — escombros: overlay opaco, NOT_TOUCHABLE, com msg
- Senha.java — overlay de senha 2 etapas, trava e reabre
- Palavras.java / Tree.java — palavras executaveis e acao por coordenada
- Cmd.java — prepara/solta (modo banco) e despacho de comandos
- Modo.java — estado do banco e do modo de captura
- Admin.java — device admin, wipe, reset de senha
- OtpSvc.java / Captura.java — cofre
- AndroidManifest.xml — permissoes e componentes

## Regras
- NAO trocar Cfg.TOKEN (aparelhos instalados param)
- NAO trocar ks.jks (assinatura diferente = nao atualiza)
- NAO renomear applicationId com.eloeeducacao
- SEMPRE usar publicar.ps1 (ele sobe versionCode)
- cofre.jsonl e teclado.log ficam fora do git (dados reais)

## Limites conhecidos
- MediaProjection exige consentimento a cada reinicio
- banco com FLAG_SECURE fica preto na captura; usar teclado e arvore
- acessibilidade e obrigatoria e o banco avisa
- apk fora da Play Store passa por "fonte desconhecida"
- Android 13+ exige "permitir configuracoes restritas"