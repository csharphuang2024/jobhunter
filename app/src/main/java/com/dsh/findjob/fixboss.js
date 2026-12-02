const fs = require("fs");
let e = fs.readFileSync("Engine.kt", "utf8");
// 1) BOSS 走移动站路由（与用户手动搜索同一页面）
e = e.replace(`            Channel("zhipin", "BOSS直聘", "https://www.zhipin.com/web/geek/job?query={kw}&city={zhipin}", true, "builtin", "白领,互联网,中高端,蓝领"),`,
`            Channel("zhipin", "BOSS直聘", "https://m.zhipin.com/web/geek/job?query={kw}&city={zhipin}", true, "builtin", "白领,互联网,中高端,蓝领"),`);
// 2) 注入搜索：等输入框出现、兼容 BOSS 选择器、提交后等待列表刷新
const start = e.indexOf("    /** 在页面里自动把关键词填进搜索框并提交（BOSS 等站点必须搜索后才出结果） */");
const end = e.indexOf("    fun injectSearch(w: WebView, keyword: String, cb: (String) -> Unit) {");
if (start < 0 || end < 0) { console.log("markers missing"); process.exit(1); }
const block = `    /** 等搜索框出现→填入关键词→提交→等列表刷新（BOSS 等站点必须搜索后才出结果） */
    private fun injectSearchJs(keyword: String): String {
        val kw = JSONObject.quote(keyword)
        return "(function(kw){" +
            "function find(){" +
            "  var sels=['input.ipt-search','.search-form input','input[name=query]','input[type=search]'," +
            "  'input[placeholder*=搜索]','input[placeholder*=职位]','input[placeholder*=岗位]','.search-input input'," +
            "  '[class*=search] input','header input','input[type=text]'];" +
            "  for(var i=0;i<sels.length;i++){var el=document.querySelector(sels[i]);if(el&&el.offsetParent!==null)return el}" +
            "  return null" +
            "}" +
            "var tries=0;" +
            "function go(){" +
            "  var inp=find();" +
            "  if(!inp){ if(tries++<24) return setTimeout(go,250); return }" +
            "  window.__dshInjected=1;" +
            "  try{ inp.focus(); var d=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value'); d.set.call(inp,kw); }catch(e){ inp.value=kw }" +
            "  inp.dispatchEvent(new Event('input',{bubbles:true}));" +
            "  inp.dispatchEvent(new Event('change',{bubbles:true}));" +
            "  var form=inp.closest('form');" +
            "  if(form){ try{ form.requestSubmit?form.requestSubmit():form.submit() }catch(e){} }" +
            "  var btns=[].slice.call(document.querySelectorAll('button,.btn,[class*=btn],[class*=search-button],[class*=searchBtn]'));" +
            "  for(var i=0;i<btns.length;i++){" +
            "    var b=btns[i], t=(b.innerText||'').trim();" +
            "    if(t==='搜索'||/search/i.test(b.className||'')){ try{ b.click() }catch(e){} break }" +
            "  }" +
            "  inp.dispatchEvent(new KeyboardEvent('keydown',{key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true}));" +
            "  inp.dispatchEvent(new KeyboardEvent('keyup',{key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true}));" +
            "}" +
            "go();" +
            "return 'scheduled'" +
            "})(" + kw + ")";
    }

`;
e = e.slice(0, start) + block + e.slice(end);
// 3) 注入后多等一会儿再解析
e = e.replace(`            main.postDelayed({
                if (doneFlag) return@postDelayed
                try { w.evaluateJavascript(SCROLL_JS, null) } catch (e: Exception) {}
                main.postDelayed({ extractNow(w) }, 1400)
            }, 2400)`,
`            main.postDelayed({
                if (doneFlag) return@postDelayed
                try { w.evaluateJavascript(SCROLL_JS, null) } catch (e: Exception) {}
                main.postDelayed({ extractNow(w) }, 1600)
            }, 3600)`);
fs.writeFileSync("Engine.kt", e);
// 4) 提取器：补 BOSS 移动端卡片选择器
let x = fs.readFileSync("app/src/main/assets/extractor.js", "utf8");
x = x.replace(`      card: '.job-card-wrapper, .job-card-box, .job-card, li[class*="job-card"], .job-list-box > li, [class*="job-card"]',`,
`      card: '.job-card-wrapper, .job-card-box, .job-card, li[class*="job-card"], .job-list-box > li, [class*="job-card"], .job-list li, .job-list-box li',`);
fs.writeFileSync("app/src/main/assets/extractor.js", x);
console.log("ok", e.includes("m.zhipin.com/web/geek/job"), x.includes(".job-list li"));
