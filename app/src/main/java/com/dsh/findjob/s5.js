const fs = require("fs");
let m = fs.readFileSync("MainActivity.kt", "utf8");
const from = `        val rb = barButton("继续采集") {
            engine.resumeSearch()
            resumeBtn?.visibility = View.GONE
            Toast.makeText(this, "已继续采集后续渠道", Toast.LENGTH_SHORT).show()
        }`;
const to = `        val rb = barButton("继续采集") {
            engine.resumeSearch()
            resumeBtn?.visibility = View.GONE
            hideBrowser()                 // 回到采集首页，方便看进度
            setProgress("正在继续采集，进度见上方提示条")
            Toast.makeText(this, "已继续采集，进度显示在「找活」页", Toast.LENGTH_SHORT).show()
        }`;
if (m.indexOf(from) < 0) { console.log("handler not found"); process.exit(1); }
m = m.replace(from, to);
fs.writeFileSync("MainActivity.kt", m);
console.log("ok");
