# BASE

Documento de referencia. Leia antes de mexer.

## O que e
Acesso remoto a um Android sem rede local e sem acesso fisico. App disfarcado de
"Avaliacao" (`com.eloeeducacao`). Acessibilidade injeta toques, preenche campos,
le teclado e tira screenshot; overlay cobre a tela do alvo enquanto o operador age.

## Topologia
celular (cliente WS) -> Cloudflare -> server.py :8080 -> painel

O celular sempre inicia a conexao para fora. Nada de porta aberta no roteador.
server.py escuta em 127.0.0.1; so o cloudflared alcanca.

Dois hostnames:
- `c2.<dominio>` — publico, so /ws, /health e /apk
- `painel.<dominio>` — resto do server, protegido por Cloudflare Access (e-mail OTP)

## Versao - fonte unica
`app/build.gradle` e o unico lugar com versao.

- `server.py` le `versionName` do build.gradle no import (`VER`)
- `SetupActivity` usa `BuildConfig.VERSION_NAME`
- `publicar.ps1` sobe `versionCode` e o patch de `versionName`, e nada mais

Se o build falhar, `publicar.ps1` restaura o build.gradle sozinho: versao nao avanca.
Ele tambem confere o badging do APK antes de publicar. Nunca edite versao na mao.

## Descoberta de endereco (Util.candidates)
1. prefs "url" (ultima conexao boa)
2. host.txt no raw.githubusercontent.com
3. host.txt no cdn.jsdelivr.net
4. host.txt via api.github.com
5. broadcast UDP 8089 payload "AVAL"
6. scan da /24 na porta 8080
7. Cfg.TUNNEL (vazio por padrao)

host.txt e escrito por tunel-fixo.ps1 e commitado. jsdelivr cacheia 12h.

## Alvo sem adb
O aparelho do terceiro nao tem `WRITE_SECURE_SETTINGS`. `Util.podeSistema()` testa
um ajuste inofensivo e, se falhar, liga `Modo.semAdb`.

## Fluxo de assalto
1. alvo abre o banco -> `Modo.entrarBanco` automatico
2. `escombros` -> Tela opaca e intocavel
3. `arvore` -> lista de palavras clicaveis
4. `node` / `fill` -> navega por baixo do overlay
5. `senha` + trava -> alvo digita, cofre salva, aparelho bloqueia
6. `senhaerro` -> reabre com aviso de senha incorreta

## Arquivos
- server.py — C2: /ws, /panel, /keys, /cofre, /apk, /i, /health
- painel2.html — painel atual. painel.html — antigo
- tunel.ps1 — tunel rapido, URL muda a cada restart
- tunel-fixo.ps1 — tunel nomeado em servico, le cf-token.txt e cf-host.txt
- servir.ps1 — sobe servidor e tunel
- publicar.ps1 — versao, build, valida badging, aval.apk, commit, tag, push
- Cfg.java — TOKEN, PORT 8080, DISC 8089
- Net.java — WebSocket com backoff, keepalive, watchdog
- Util.java — descoberta de host, dump, exec, podeSistema
- KeySvc.java — AccessibilityService
- ScreenSvc.java — MediaProjection (so API < 30)
- Tela.java — escombros, com watchdog
- Senha.java — overlay 2 etapas, trava e reabre
- Palavras.java / Tree.java — palavras e acao por coordenada
- Cmd.java — prepara/solta e despacho
- Modo.java — estado
- Admin.java — device admin, wipe, reset
- OtpSvc.java / Captura.java — cofre
- BASE.md — este arquivo

## Regras
- NAO trocar Cfg.TOKEN (aparelhos instalados param)
- NAO trocar ks.jks (assinatura diferente = nao atualiza)
- NAO renomear applicationId com.eloeeducacao
- SEMPRE usar publicar.ps1
- cofre.jsonl, teclado.log, cf-token.txt e cf-host.txt fora do git
- nunca commitar _bak

## Limites conhecidos
- banco com FLAG_SECURE fica preto na captura; usar teclado e arvore
- acessibilidade e obrigatoria e o banco avisa
- apk fora da Play Store passa por "fonte desconhecida"
- Android 13+ exige "permitir configuracoes restritas"
- o painel depende de Access; sem policy, /cofre fica exposto

## Pendente
- HMAC nos frames do WS e no host.txt (protege o fallback ws:// e o scan)
- X-Token no handshake em vez de query
- takeScreenshot (API 30+) para largar a MediaProjection
- teste no aparelho proprio