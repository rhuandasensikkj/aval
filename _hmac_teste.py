import asyncio, aiohttp, hmac, hashlib, json, sys, time
TOK = sys.argv[1]
def assina(o):
    n = str(time.time_ns()); o["n"] = n
    o["h"] = hmac.new(TOK.encode(), (o["t"] + "|" + n).encode(), hashlib.sha256).hexdigest()[:16]
    return json.dumps(o)
async def main():
    async with aiohttp.ClientSession() as s:
        d = await s.ws_connect("http://127.0.0.1:8080/ws?t=" + TOK)
        await d.send_str(json.dumps({"t":"hello","id":"teste-hmac"}))
        await asyncio.sleep(0.5)
        p = await s.ws_connect("http://127.0.0.1:8080/panel?t=" + TOK)
        await p.send_str(json.dumps({"c":"sel","id":"teste-hmac"}))
        await asyncio.sleep(0.6)
        await d.send_str(json.dumps({"t":"info","o":"FORJADO","n":"aaa","h":"0000000000000000"}))
        await asyncio.sleep(0.4)
        await d.send_str(assina({"t":"info","o":"ASSINADO"}))
        await asyncio.sleep(1.5)
        msgs = []
        try:
            while True:
                m = await asyncio.wait_for(p.receive(), 0.7)
                if m.type == aiohttp.WSMsgType.TEXT: msgs.append(m.data)
        except asyncio.TimeoutError: pass
        print("FORJADO presente :", any("FORJADO" in x for x in msgs), "(esperado False)")
        print("ASSINADO presente:", any("ASSINADO" in x for x in msgs), "(esperado True)")
        await d.close(); await p.close()
asyncio.run(main())
